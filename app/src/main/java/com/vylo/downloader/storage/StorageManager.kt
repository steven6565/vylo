package com.vylo.downloader.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.vylo.core.MediaCategory
import com.vylo.core.TextTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

class StorageManager(private val context: Context) {

    companion object {
        const val MIN_FREE_SPACE_BYTES = 50L * 1024L * 1024L // 50 MB safety floor
        const val ROOT_FOLDER = "Download/VYLO"
    }

    fun subfolderForCategory(category: MediaCategory): String = when (category) {
        MediaCategory.VIDEOS -> "Videos"
        MediaCategory.MUSIC -> "Music"
        MediaCategory.IMAGES, MediaCategory.COVERS, MediaCategory.THUMBNAILS -> "Images"
        MediaCategory.ALL -> "Videos"
    }

    fun relativePathForCategory(category: MediaCategory, rootLabel: String = ROOT_FOLDER): String {
        val cleanRoot = rootLabel.trim().trim('/').ifBlank { ROOT_FOLDER }
        return "$cleanRoot/${subfolderForCategory(category)}"
    }

    fun getAvailableBytes(): Long {
        return try {
            val targetDir = context.getExternalFilesDir(null) ?: context.filesDir
            val stat = StatFs(targetDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    fun hasEnoughStorage(expectedBytes: Long): Boolean {
        val required = if (expectedBytes > 0L) expectedBytes + MIN_FREE_SPACE_BYTES else MIN_FREE_SPACE_BYTES
        return getAvailableBytes() >= required
    }

    fun getTempPartFile(downloadId: String): File {
        val dir = File(context.filesDir, "vylo_parts").apply { mkdirs() }
        return File(dir, "$downloadId.part")
    }

    fun deleteTempPart(downloadId: String) {
        runCatching { getTempPartFile(downloadId).delete() }
    }

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /**
     * Atomically publishes a completed local file into Android MediaStore under Download/VYLO/{Category}.
     * Uses scoped storage on Android 10+ and MediaScanner on Android 8–9.
     */
    suspend fun saveFileToMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        category: MediaCategory,
        rootLabel: String = ROOT_FOLDER
    ): Uri = withContext(Dispatchers.IO) {
        val safeName = TextTools.sanitizeFilename(displayName)
        val relPath = relativePathForCategory(category, rootLabel)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "$relPath/")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Unable to create MediaStore entry for $safeName")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        copyStream(input, out)
                    }
                } ?: throw IllegalStateException("Unable to open output stream for $safeName")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val subDir = File(downloadsDir, "VYLO/${subfolderForCategory(category)}").apply { mkdirs() }
            val destFile = resolveUniqueFile(subDir, safeName)
            sourceFile.copyTo(destFile, overwrite = false)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            Uri.fromFile(destFile)
        }
    }

    suspend fun saveBytesToMediaStore(
        bytes: ByteArray,
        displayName: String,
        mimeType: String,
        category: MediaCategory,
        rootLabel: String = ROOT_FOLDER
    ): Uri = withContext(Dispatchers.IO) {
        val temp = File.createTempFile("vylo_save_", ".tmp", context.cacheDir)
        try {
            temp.writeBytes(bytes)
            saveFileToMediaStore(temp, displayName, mimeType, category, rootLabel)
        } finally {
            temp.delete()
        }
    }

    fun renameMediaEntry(uriString: String?, newFileName: String): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, TextTools.sanitizeFilename(newFileName))
                }
                context.contentResolver.update(uri, values, null, null) > 0
            } else if (uri.scheme == "file" && uri.path != null) {
                val f = File(uri.path!!)
                val target = File(f.parentFile, TextTools.sanitizeFilename(newFileName))
                f.renameTo(target)
            } else false
        } catch (_: Exception) {
            false
        }
    }

    fun deleteMediaEntry(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null) > 0
            } else if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).delete()
            } else false
        } catch (_: Exception) {
            false
        }
    }

    fun toShareableUri(uriString: String): Uri {
        val uri = Uri.parse(uriString)
        return if (uri.scheme == "file" && uri.path != null) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(uri.path!!)
            )
        } else uri
    }

    fun createShareIntent(uriString: String, mimeType: String, title: String): Intent {
        val shareUri = toShareableUri(uriString)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createOpenWithIntent(uriString: String, mimeType: String): Intent {
        val viewUri = toShareableUri(uriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(viewUri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getCacheSizeBytes(): Long {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val before = getCacheSizeBytes()
        runCatching { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        runCatching { context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        before
    }

    private fun resolveUniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun copyStream(input: FileInputStream, out: OutputStream) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        out.flush()
    }
}
