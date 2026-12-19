package com.vylo.downloader

import com.vylo.core.MediaIntegrity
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

/**
 * Real media output proof test:
 * Encodes a genuine 1-second 440Hz stereo sine wave via de.sciss:jump3r LAME encoder
 * into a real playable MP3 file and verifies header integrity + SHA-256 + byte size.
 */
class NativeMp3EncoderTest {

    @Test
    fun encodesRealPlayableMp3AndVerifiesIntegrity() {
        val sampleRate = 44100
        val numSamples = sampleRate // 1 second
        val left = IntArray(numSamples)
        val right = IntArray(numSamples)
        for (i in 0 until numSamples) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).toInt() shl 16
            left[i] = s
            right[i] = s
        }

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

        val gfp = lame.lame_init()
        gfp.in_samplerate = sampleRate
        gfp.out_samplerate = sampleRate
        gfp.num_channels = 2
        gfp.brate = 192
        gfp.quality = 5
        gfp.VBR = VbrMode.vbr_off
        gfp.mode = MPEGMode.JOINT_STEREO
        gfp.bWriteVbrTag = false
        gfp.write_id3tag_automatic = false
        assertEquals(0, lame.lame_init_params(gfp))

        val outFile = File.createTempFile("vylo_real_440hz_", ".mp3")
        try {
            val mp3Buf = ByteArray((1.25 * numSamples + 7200).toInt())
            FileOutputStream(outFile).use { fos ->
                val encoded = lame.lame_encode_buffer_int(gfp, left, right, numSamples, mp3Buf, 0, mp3Buf.size)
                assertTrue("Expected encoded MP3 bytes > 0", encoded > 0)
                fos.write(mp3Buf, 0, encoded)
                val flushed = lame.lame_encode_flush(gfp, mp3Buf, 0, mp3Buf.size)
                if (flushed > 0) fos.write(mp3Buf, 0, flushed)
            }
            lame.lame_close(gfp)

            val report = MediaIntegrity.verifyFile(outFile, "mp3")
            println("REAL MP3 ENCODED -> ${report.sizeBytes} bytes, format=${report.formatDetected}, sha256=${report.sha256}")
            assertTrue("MP3 integrity check failed: ${report.detail}", report.valid)
            assertEquals("mp3", report.formatDetected)
            // 192 kbps * 1 second ~= 24,000 bytes
            assertTrue("Expected ~24KB MP3 for 1s @192kbps, got ${report.sizeBytes}", report.sizeBytes in 18_000L..32_000L)
        } finally {
            outFile.delete()
        }
    }
}
