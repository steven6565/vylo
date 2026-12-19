package com.vylo.downloader.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.vylo.core.TextTools
import com.vylo.downloader.MainActivity
import com.vylo.downloader.R

class DownloadNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_DOWNLOADS = "vylo_downloads"
        const val CHANNEL_CONVERTER = "vylo_converter"
    }

    init {
        ensureChannels()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val dlChannel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                context.getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.download_channel_desc)
                setShowBadge(false)
            }
            val convChannel = NotificationChannel(
                CHANNEL_CONVERTER,
                context.getString(R.string.convert_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.convert_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(dlChannel)
            nm.createNotificationChannel(convChannel)
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifyId(id: String): Int = id.hashCode() and 0x7FFFFFFF

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showProgress(
        downloadId: String,
        title: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        enabled: Boolean
    ) {
        if (!enabled || !canPostNotifications()) return
        val progress = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
        val indeterminate = totalBytes <= 0L
        val subtext = buildString {
            if (totalBytes > 0L) append("$progress% · ")
            append(TextTools.formatBytes(downloadedBytes))
            if (totalBytes > 0L) append(" / ${TextTools.formatBytes(totalBytes)}")
            if (speedBytesPerSec > 0L) append(" · ${TextTools.formatSpeed(speedBytesPerSec)}")
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_vylo)
            .setContentTitle(title)
            .setContentText(subtext)
            .setProgress(100, progress, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(notifyId(downloadId), notification) }
    }

    fun showCompleted(downloadId: String, title: String, fileSizeBytes: Long, enabled: Boolean) {
        if (!enabled || !canPostNotifications()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_vylo)
            .setContentTitle("Saved · $title")
            .setContentText("${TextTools.formatBytes(fileSizeBytes)} · Saved to Download/VYLO")
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(openAppIntent())
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(notifyId(downloadId), notification) }
    }

    fun showFailed(downloadId: String, title: String, reason: String, enabled: Boolean) {
        if (!enabled || !canPostNotifications()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_vylo)
            .setContentTitle("Download failed · $title")
            .setContentText(reason)
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(openAppIntent())
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(notifyId(downloadId), notification) }
    }

    fun cancel(downloadId: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(notifyId(downloadId)) }
    }
}
