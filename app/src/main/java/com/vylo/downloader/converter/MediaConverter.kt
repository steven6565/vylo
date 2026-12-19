package com.vylo.downloader.converter

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import com.vylo.core.AudioQuality
import com.vylo.core.DownloadStatus
import com.vylo.core.MediaCategory
import com.vylo.core.Platform
import com.vylo.core.TextTools
import com.vylo.downloader.data.DownloadDao
import com.vylo.downloader.data.DownloadEntity
import com.vylo.downloader.storage.StorageManager
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.PsyModel
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

enum class AudioExportFormat(val ext: String, val mime: String, val label: String) {
    MP3("mp3", "audio/mpeg", "MP3"),
    M4A("m4a", "audio/mp4", "M4A"),
    AAC("aac", "audio/aac", "AAC")
}

data class MediaTechnicalInfo(
    val title: String?,
    val mimeType: String?,
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val bitrateBps: Long?,
    val hasAudio: Boolean,
    val hasVideo: Boolean,
    val fileSizeBytes: Long?,
    val rotation: Int?
)

sealed class ConversionResult {
    data class Success(val uri: Uri, val fileName: String, val sizeBytes: Long) : ConversionResult()
    data class Failure(val message: String) : ConversionResult()
}

/**
 * Pure Android + LGPL jump3r media converter:
 * - Video -> M4A: lossless AAC track remux when source is already AAC, else MediaCodec AAC-LC encode
 * - Video -> AAC: ADTS-wrapped AAC stream
 * - Video -> MP3: MediaCodec PCM decode -> pure-Java LAME MP3 encoder (128/192/256/320 kbps)
 * - Local Video Frame Extractor via MediaMetadataRetriever
 * - Real technical metadata inspector
 */
class MediaConverter(
    private val context: Context,
    private val storageManager: StorageManager,
    private val downloadDao: DownloadDao
) {

    suspend fun inspectMedia(uri: Uri): MediaTechnicalInfo = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
            val size = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()?.takeIf { it > 0L }

            MediaTechnicalInfo(
                title = title,
                mimeType = mime,
                durationMs = duration,
                width = width,
                height = height,
                bitrateBps = bitrate,
                hasAudio = hasAudio,
                hasVideo = hasVideo,
                fileSizeBytes = size,
                rotation = rotation
            )
        } catch (_: Exception) {
            MediaTechnicalInfo(null, null, null, null, null, null, false, false, null, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractFrame(
        videoUri: Uri,
        timestampMs: Long,
        outputBaseName: String,
        asPng: Boolean = true
    ): ConversionResult = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val tempFile = File.createTempFile("vylo_frame_", if (asPng) ".png" else ".jpg", context.cacheDir)
        try {
            retriever.setDataSource(context, videoUri)
            val frame = retriever.getFrameAtTime(
                timestampMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(timestampMs * 1000L)
                ?: return@withContext ConversionResult.Failure("Unable to decode a frame at that timestamp.")

            FileOutputStream(tempFile).use { out ->
                val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                frame.compress(format, if (asPng) 100 else 95, out)
                out.flush()
            }
            frame.recycle()

            val ext = if (asPng) "png" else "jpg"
            val mime = if (asPng) "image/png" else "image/jpeg"
            val safeName = TextTools.sanitizeFilename("${outputBaseName}_${timestampMs}ms", ext)
            val savedUri = storageManager.saveFileToMediaStore(
                sourceFile = tempFile,
                displayName = safeName,
                mimeType = mime,
                category = MediaCategory.IMAGES
            )
            recordSavedAsset(safeName, videoUri.toString(), mime, ext, MediaCategory.IMAGES, savedUri, tempFile.length())
            ConversionResult.Success(savedUri, safeName, tempFile.length())
        } catch (e: Exception) {
            ConversionResult.Failure(e.localizedMessage ?: "Frame extraction failed.")
        } finally {
            tempFile.delete()
            runCatching { retriever.release() }
        }
    }

    suspend fun convertToAudio(
        sourceUri: Uri,
        outputBaseName: String,
        targetFormat: AudioExportFormat,
        quality: AudioQuality,
        onProgress: (Float) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        val tempOut = File.createTempFile("vylo_conv_", ".${targetFormat.ext}", context.cacheDir)
        try {
            when (targetFormat) {
                AudioExportFormat.M4A -> convertToM4a(sourceUri, tempOut, quality, onProgress)
                AudioExportFormat.AAC -> convertToAacAdts(sourceUri, tempOut, quality, onProgress)
                AudioExportFormat.MP3 -> convertToMp3(sourceUri, tempOut, quality, onProgress)
            }
            if (!tempOut.exists() || tempOut.length() == 0L) {
                return@withContext ConversionResult.Failure("Conversion produced an empty file. The source may not contain an audio track.")
            }
            val safeName = TextTools.sanitizeFilename("${outputBaseName}_${quality.kbps}k", targetFormat.ext)
            val savedUri = storageManager.saveFileToMediaStore(
                sourceFile = tempOut,
                displayName = safeName,
                mimeType = targetFormat.mime,
                category = MediaCategory.MUSIC
            )
            recordSavedAsset(safeName, sourceUri.toString(), targetFormat.mime, targetFormat.ext, MediaCategory.MUSIC, savedUri, tempOut.length())
            onProgress(1f)
            ConversionResult.Success(savedUri, safeName, tempOut.length())
        } catch (e: Exception) {
            ConversionResult.Failure(e.localizedMessage ?: "Audio conversion failed.")
        } finally {
            tempOut.delete()
        }
    }

    private fun convertToM4a(
        sourceUri: Uri,
        outputFile: File,
        quality: AudioQuality,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, sourceUri, null)
        val audioTrackIdx = findTrack(extractor, "audio/")
            ?: error("No audio track found in this file.")
        extractor.selectTrack(audioTrackIdx)
        val inputFormat = extractor.getTrackFormat(audioTrackIdx)
        val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: ""
        val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION))
            inputFormat.getLong(MediaFormat.KEY_DURATION) else 0L

        // Fast lossless remux when source audio is already AAC!
        if (mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)) {
            val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val outTrack = muxer.addTrack(inputFormat)
                muxer.start()
                val buf = ByteBuffer.allocate(512 * 1024)
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val sampleSize = extractor.readSampleData(buf, 0)
                    if (sampleSize < 0) break
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = extractor.sampleTime
                    val sampleFlags = extractor.sampleFlags
                    var codecFlags = 0
                    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }
                    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                    }
                    info.flags = codecFlags
                    muxer.writeSampleData(outTrack, buf, info)
                    if (durationUs > 0L) {
                        onProgress((extractor.sampleTime.toFloat() / durationUs).coerceIn(0f, 0.99f))
                    }
                    extractor.advance()
                }
                muxer.stop()
            } finally {
                runCatching { muxer.release() }
                extractor.release()
            }
            return
        }

        // Otherwise decode PCM and re-encode to AAC-LC inside MP4/M4A container
        val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE))
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        val channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2) else 2

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var outTrack = -1
        val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, quality.kbps * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        val encInfo = MediaCodec.BufferInfo()
        var ptsUs = 0L

        try {
            decodePcmChunks(extractor, inputFormat, durationUs, onProgress) { pcm, _, _ ->
                var offset = 0
                while (offset < pcm.size) {
                    val inIdx = encoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx) ?: break
                        inBuf.clear()
                        val chunk = minOf(inBuf.remaining(), pcm.size - offset)
                        inBuf.put(pcm, offset, chunk)
                        val frameSamples = chunk / (2 * channels)
                        encoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                        ptsUs += (frameSamples * 1_000_000L) / sampleRate
                        offset += chunk
                    }
                    drainEncoder(encoder, encInfo) { buf, info ->
                        if (!muxerStarted) {
                            outTrack = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            muxer.writeSampleData(outTrack, buf, info)
                        }
                    }
                }
            }
            val endIdx = encoder.dequeueInputBuffer(10_000L)
            if (endIdx >= 0) encoder.queueInputBuffer(endIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            var done = false
            while (!done) {
                val outIdx = encoder.dequeueOutputBuffer(encInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            outTrack = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && encInfo.size > 0 && muxerStarted &&
                            (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            muxer.writeSampleData(outTrack, outBuf, encInfo)
                        }
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) done = true
                        encoder.releaseOutputBuffer(outIdx, false)
                    }
                    else -> done = true
                }
            }
            if (muxerStarted) muxer.stop()
        } finally {
            runCatching { encoder.stop(); encoder.release() }
            runCatching { muxer.release() }
            extractor.release()
        }
    }

    private fun convertToAacAdts(
        sourceUri: Uri,
        outputFile: File,
        quality: AudioQuality,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, sourceUri, null)
        val audioTrackIdx = findTrack(extractor, "audio/")
            ?: error("No audio track found in this file.")
        extractor.selectTrack(audioTrackIdx)
        val inputFormat = extractor.getTrackFormat(audioTrackIdx)
        val sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE))
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        val channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2) else 2
        val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION))
            inputFormat.getLong(MediaFormat.KEY_DURATION) else 0L

        val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, quality.kbps * 1000)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()
        val encInfo = MediaCodec.BufferInfo()
        var ptsUs = 0L

        FileOutputStream(outputFile).use { fos ->
            try {
                decodePcmChunks(extractor, inputFormat, durationUs, onProgress) { pcm, sr, ch ->
                    var offset = 0
                    while (offset < pcm.size) {
                        val inIdx = encoder.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = encoder.getInputBuffer(inIdx) ?: break
                            inBuf.clear()
                            val chunk = minOf(inBuf.remaining(), pcm.size - offset)
                            inBuf.put(pcm, offset, chunk)
                            encoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                            ptsUs += ((chunk / (2 * ch)) * 1_000_000L) / sr
                            offset += chunk
                        }
                        drainEncoder(encoder, encInfo) { buf, info ->
                            if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                val data = ByteArray(info.size)
                                buf.position(info.offset)
                                buf.get(data)
                                fos.write(buildAdtsHeader(info.size + 7, sampleRate, channels))
                                fos.write(data)
                            }
                        }
                    }
                }
                val endIdx = encoder.dequeueInputBuffer(10_000L)
                if (endIdx >= 0) encoder.queueInputBuffer(endIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                var tries = 0
                while (tries < 20) {
                    val outIdx = encoder.dequeueOutputBuffer(encInfo, 10_000L)
                    if (outIdx >= 0) {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && encInfo.size > 0 &&
                            (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            val data = ByteArray(encInfo.size)
                            outBuf.position(encInfo.offset)
                            outBuf.get(data)
                            fos.write(buildAdtsHeader(encInfo.size + 7, sampleRate, channels))
                            fos.write(data)
                        }
                        val eos = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        encoder.releaseOutputBuffer(outIdx, false)
                        if (eos) break
                    } else tries++
                }
                fos.flush()
            } finally {
                runCatching { encoder.stop(); encoder.release() }
                extractor.release()
            }
        }
    }

    /**
     * Real pure-Java LAME MP3 encoder via de.sciss:jump3r (zero javax.sound dependency).
     */
    private fun convertToMp3(
        sourceUri: Uri,
        outputFile: File,
        quality: AudioQuality,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, sourceUri, null)
        val audioTrackIdx = findTrack(extractor, "audio/")
            ?: error("No audio track found in this file.")
        extractor.selectTrack(audioTrackIdx)
        val inputFormat = extractor.getTrackFormat(audioTrackIdx)
        val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION))
            inputFormat.getLong(MediaFormat.KEY_DURATION) else 0L

        var lame: Lame? = null
        var gfp: de.sciss.jump3r.mp3.LameGlobalFlags? = null
        var mp3Buffer = ByteArray(16384)

        FileOutputStream(outputFile).use { fos ->
            try {
                decodePcmChunks(extractor, inputFormat, durationUs, onProgress) { pcmBytes, sr, ch ->
                    val channels = ch.coerceIn(1, 2)
                    if (lame == null) {
                        val instance = createLameInstance()
                        val flags = instance.lame_init()
                        flags.in_samplerate = sr
                        flags.out_samplerate = sr
                        flags.num_channels = channels
                        flags.brate = quality.kbps
                        flags.quality = 5 // Good speed/quality balance on mobile CPUs
                        flags.VBR = VbrMode.vbr_off
                        flags.mode = if (channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
                        flags.bWriteVbrTag = false
                        flags.write_id3tag_automatic = false
                        val rc = instance.lame_init_params(flags)
                        check(rc >= 0) { "LAME MP3 encoder failed to initialize ($rc)." }
                        lame = instance
                        gfp = flags
                    }

                    val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val totalShorts = shortBuf.remaining()
                    val numSamples = totalShorts / channels
                    if (numSamples <= 0) return@decodePcmChunks

                    val left = IntArray(numSamples)
                    val right = IntArray(numSamples)
                    for (i in 0 until numSamples) {
                        val l = shortBuf.get().toInt() shl 16
                        val r = if (channels == 2) shortBuf.get().toInt() shl 16 else l
                        left[i] = l
                        right[i] = r
                    }

                    val needed = (1.25 * numSamples + 7200).toInt()
                    if (mp3Buffer.size < needed) mp3Buffer = ByteArray(needed)

                    val encoded = lame!!.lame_encode_buffer_int(gfp!!, left, right, numSamples, mp3Buffer, 0, mp3Buffer.size)
                    if (encoded > 0) {
                        fos.write(mp3Buffer, 0, encoded)
                    }
                }

                if (lame != null && gfp != null) {
                    val flushed = lame!!.lame_encode_flush(gfp!!, mp3Buffer, 0, mp3Buffer.size)
                    if (flushed > 0) fos.write(mp3Buffer, 0, flushed)
                    lame!!.lame_close(gfp!!)
                }
                fos.flush()
            } finally {
                extractor.release()
            }
        }
    }

    private fun createLameInstance(): Lame {
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val mpg = MPGLib()
        val res = Reservoir()
        val tak = Takehiro()
        val psy = PsyModel()
        val iface = Interface()
        val common = Common()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, res, qupvt, tak)
        qupvt.setModules(tak, res, psy)
        res.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        mpg.setModules(iface, common)
        return lame
    }

    private fun decodePcmChunks(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        durationUs: Long,
        onProgress: (Float) -> Unit,
        onChunk: (pcmBytes: ByteArray, sampleRate: Int, channels: Int) -> Unit
    ) {
        val mime = inputFormat.getString(MediaFormat.KEY_MIME)
            ?: error("Unknown audio MIME type.")
        val decoder = MediaCodec.createDecoderByType(mime)
        decoder.configure(inputFormat, null, null, 0)
        decoder.start()

        val info = MediaCodec.BufferInfo()
        var sawInputEos = false
        var sawOutputEos = false
        var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE))
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2

        try {
            while (!sawOutputEos) {
                if (!sawInputEos) {
                    val inIdx = decoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                val pts = extractor.sampleTime
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val fmt = decoder.outputFormat
                        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    outIdx >= 0 -> {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val chunk = ByteArray(info.size)
                            outBuf.position(info.offset)
                            outBuf.get(chunk)
                            onChunk(chunk, sampleRate, channels)
                        }
                        if (durationUs > 0L && info.presentationTimeUs >= 0L) {
                            onProgress((info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 0.98f))
                        }
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) sawOutputEos = true
                        decoder.releaseOutputBuffer(outIdx, false)
                    }
                }
            }
        } finally {
            runCatching { decoder.stop(); decoder.release() }
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        info: MediaCodec.BufferInfo,
        onBuffer: (ByteBuffer, MediaCodec.BufferInfo) -> Unit
    ) {
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(info, 0L)
            if (outIdx >= 0) {
                val outBuf = encoder.getOutputBuffer(outIdx)
                if (outBuf != null) onBuffer(outBuf, info)
                encoder.releaseOutputBuffer(outIdx, false)
            } else break
        }
    }

    private fun findTrack(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun buildAdtsHeader(packetLen: Int, sampleRate: Int, channels: Int): ByteArray {
        val freqIdx = when (sampleRate) {
            96000 -> 0; 88200 -> 1; 64000 -> 2; 48000 -> 3; 44100 -> 4; 32000 -> 5
            24000 -> 6; 22050 -> 7; 16000 -> 8; 12000 -> 9; 11025 -> 10; 8000 -> 11
            else -> 4
        }
        val profile = 2 // AAC-LC
        val header = ByteArray(7)
        header[0] = 0xFF.toByte()
        header[1] = 0xF9.toByte()
        header[2] = (((profile - 1) shl 6) + (freqIdx shl 2) + (channels shr 2)).toByte()
        header[3] = (((channels and 3) shl 6) + (packetLen shr 11)).toByte()
        header[4] = ((packetLen and 0x7FF) shr 3).toByte()
        header[5] = (((packetLen and 7) shl 5) + 0x1F).toByte()
        header[6] = 0xFC.toByte()
        return header
    }

    private suspend fun recordSavedAsset(
        fileName: String,
        sourceUri: String,
        mime: String,
        ext: String,
        category: MediaCategory,
        savedUri: Uri,
        size: Long
    ) {
        val now = System.currentTimeMillis()
        downloadDao.insert(
            DownloadEntity(
                id = UUID.randomUUID().toString(),
                sourceUrl = sourceUri,
                downloadUrl = savedUri.toString(),
                title = fileName.substringBeforeLast('.'),
                fileName = fileName,
                relativePath = storageManager.relativePathForCategory(category),
                contentUri = savedUri.toString(),
                mimeType = mime,
                extension = ext,
                platform = Platform.DIRECT_MEDIA.name,
                category = category.name,
                creatorName = "VYLO Converter",
                thumbnailUrl = null,
                totalBytes = size,
                downloadedBytes = size,
                speedBytesPerSec = 0L,
                status = DownloadStatus.COMPLETED.name,
                qualityLabel = ext.uppercase(),
                createdAt = now,
                updatedAt = now,
                completedAt = now
            )
        )
    }
}
