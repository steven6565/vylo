package com.vylo.downloader.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.vylo.core.IntegrityReport
import com.vylo.core.MediaIntegrity
import com.vylo.core.VideoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class DetectedStreamProfile(
    val mimeType: String?,
    val width: Int?,
    val height: Int?,
    val qualityLabel: String?,
    val durationMs: Long?,
    val bitrateBps: Long?,
    val frameRate: Int?,
    val sampleRateHz: Int?,
    val channelCount: Int?,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val videoCodecMime: String?,
    val audioCodecMime: String?
)

sealed class MergeResult {
    data class Success(val outputFile: File, val integrity: IntegrityReport) : MergeResult()
    data class Failure(val message: String) : MergeResult()
}

/**
 * VYLO Native Media Processing Engine v1.3.0
 *
 * Inspired by Seal's clean task/post-processing architecture, implemented with
 * policy-compliant, ARM64-native Android media APIs (MediaExtractor, MediaMuxer,
 * MediaCodec, MediaMetadataRetriever, Media3 Transformer) and pure-Java LGPL jump3r.
 */
class NativeMediaEngine(private val context: Context) {

    fun supportedAbis(): List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty()

    fun isArm64Device(): Boolean = supportedAbis().any { it.equals("arm64-v8a", ignoreCase = true) }

    fun listAvailableEncoders(): List<String> {
        return runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { it.isEncoder }
                .flatMap { it.supportedTypes.toList() }
                .distinct()
                .sorted()
        }.getOrDefault(emptyList())
    }

    /**
     * Inspects actual container tracks, codecs, resolutions, frame rate & audio properties.
     */
    suspend fun inspectLocalSource(uri: Uri): DetectedStreamProfile = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        var videoMime: String? = null
        var audioMime: String? = null
        var width: Int? = null
        var height: Int? = null
        var fps: Int? = null
        var sampleRate: Int? = null
        var channels: Int? = null
        var durationMs: Long? = null
        var bitrate: Long? = null
        var containerMime: String? = null

        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoMime == null) {
                    videoMime = mime
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH)) width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) fps = fmt.getInteger(MediaFormat.KEY_FRAME_RATE)
                    if (fmt.containsKey(MediaFormat.KEY_DURATION) && durationMs == null) {
                        durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                } else if (mime.startsWith("audio/") && audioMime == null) {
                    audioMime = mime
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (fmt.containsKey(MediaFormat.KEY_DURATION) && durationMs == null) {
                        durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to MediaMetadataRetriever for fallback fields
        } finally {
            runCatching { extractor.release() }
        }

        try {
            retriever.setDataSource(context, uri)
            containerMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            if (durationMs == null) durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            if (width == null) width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            if (height == null) height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        DetectedStreamProfile(
            mimeType = containerMime,
            width = width,
            height = height,
            qualityLabel = VideoQuality.fromHeight(height)?.label,
            durationMs = durationMs,
            bitrateBps = bitrate,
            frameRate = fps,
            sampleRateHz = sampleRate,
            channelCount = channels,
            hasVideo = videoMime != null || (width != null && width > 0),
            hasAudio = audioMime != null,
            videoCodecMime = videoMime,
            audioCodecMime = audioMime
        )
    }

    /**
     * Merges a separate video file and audio file into a single synchronized MP4 container
     * using Android's native MediaExtractor + MediaMuxer with proper codec flag mapping.
     */
    suspend fun mergeVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit
    ): MergeResult = withContext(Dispatchers.IO) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val vIdx = findTrack(videoExtractor, "video/")
                ?: return@withContext MergeResult.Failure("No video track found in video source.")
            val aIdx = findTrack(audioExtractor, "audio/")
                ?: return@withContext MergeResult.Failure("No audio track found in audio source.")

            videoExtractor.selectTrack(vIdx)
            audioExtractor.selectTrack(aIdx)

            val vFormat = videoExtractor.getTrackFormat(vIdx)
            val aFormat = audioExtractor.getTrackFormat(aIdx)
            val totalDurationUs = maxOf(
                if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 0L,
                if (aFormat.containsKey(MediaFormat.KEY_DURATION)) aFormat.getLong(MediaFormat.KEY_DURATION) else 0L
            )

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(vFormat)
            val muxAudioTrack = muxer.addTrack(aFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = MediaCodec.BufferInfo()

            // Copy video samples
            while (true) {
                currentCoroutineContext().ensureActive()
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = mapSampleFlagsToCodecFlags(videoExtractor.sampleFlags)
                muxer.writeSampleData(muxVideoTrack, buffer, info)
                if (totalDurationUs > 0L) {
                    onProgress((videoExtractor.sampleTime.toFloat() / totalDurationUs * 0.55f).coerceIn(0f, 0.55f))
                }
                videoExtractor.advance()
            }

            // Copy audio samples
            while (true) {
                currentCoroutineContext().ensureActive()
                val sampleSize = audioExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = audioExtractor.sampleTime
                info.flags = mapSampleFlagsToCodecFlags(audioExtractor.sampleFlags)
                muxer.writeSampleData(muxAudioTrack, buffer, info)
                if (totalDurationUs > 0L) {
                    onProgress((0.55f + (audioExtractor.sampleTime.toFloat() / totalDurationUs * 0.44f)).coerceIn(0.55f, 0.99f))
                }
                audioExtractor.advance()
            }

            muxer.stop()
            val report = MediaIntegrity.verifyFile(outputFile, "mp4")
            onProgress(1f)
            if (report.valid) {
                MergeResult.Success(outputFile, report)
            } else {
                MergeResult.Failure("Merged file failed integrity check: ${report.detail}")
            }
        } catch (e: Exception) {
            runCatching { outputFile.delete() }
            MergeResult.Failure(e.localizedMessage ?: "Video/audio merge failed.")
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    fun verifyFile(file: File, expectedExtension: String): IntegrityReport =
        MediaIntegrity.verifyFile(file, expectedExtension)

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(prefix)) return i
        }
        return null
    }

    companion object {
        fun mapSampleFlagsToCodecFlags(sampleFlags: Int): Int {
            var codecFlags = 0
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
            }
            return codecFlags
        }
    }
}
