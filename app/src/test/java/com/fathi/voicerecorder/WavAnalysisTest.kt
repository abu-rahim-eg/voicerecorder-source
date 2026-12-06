package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.sqrt

class WavAnalysisTest {
    private fun wav(bits: Int, channels: Int, data: ByteArray): File {
        val file=File(Files.createTempDirectory("analysis-test").toFile(),"input.wav")
        RandomAccessFile(file,"rw").use {
            it.write(ByteArray(44));it.write(data);if (data.size % 2 != 0) it.write(0)
            WavIO.header(it,data.size.toLong(),48000,channels,bits)
        }; return file
    }
    @Test fun signed16StereoKeptSeparateAndOriginalUnchanged() {
        val data=byteArrayOf(0,64,0,0,0,-64,0,-128)
        val file=wav(16,2,data);val before=file.readBytes();val result=WavAnalysis.measure(file)
        assertEquals(2L,result.frames);assertEquals(0.5,result.channels[0].samplePeak,0.0)
        assertEquals(0.5,result.channels[0].rms,0.0)
        assertEquals(1.0,result.channels[1].samplePeak,0.0)
        assertEquals(sqrt(0.5),result.channels[1].rms,1e-12)
        assertEquals(1L,result.channels[1].fullScaleSamples)
        assertArrayEquals(before,file.readBytes())
    }
    @Test fun signed24BitBothRailsAndSilence() {
        val file=wav(24,1,byteArrayOf(0,0,-128,-1,-1,127,0,0,0))
        val result=WavAnalysis.measure(file)
        assertEquals(3L,result.frames);assertEquals(1.0,result.channels[0].samplePeak,0.0)
        assertEquals(2L,result.channels[0].fullScaleSamples)
    }
    @Test fun floatOverRangeReportedWithoutClipping() {
        val data=listOf(0.5f,-1.25f,0f).flatMap { value ->
            val b=value.toBits();listOf(b.toByte(),(b ushr 8).toByte(),(b ushr 16).toByte(),(b ushr 24).toByte())
        }.toByteArray()
        val result=WavAnalysis.measure(wav(32,1,data))
        assertEquals(1.25,result.channels.single().samplePeak,0.0)
        assertTrue(result.channels.single().peakDbfs > 0);assertEquals(1L,result.channels.single().fullScaleSamples)
    }
    @Test fun silenceHasNegativeInfiniteDbNotNan() {
        val result=WavAnalysis.measure(wav(16,1,ByteArray(128)))
        assertEquals(Double.NEGATIVE_INFINITY,result.channels.single().peakDbfs,0.0)
        assertEquals(Double.NEGATIVE_INFINITY,result.channels.single().rmsDbfs,0.0)
    }
    @Test fun cancellationDoesNotTouchInput() {
        val file=wav(16,1,ByteArray(150000));val before=file.readBytes();var calls=0
        try { WavAnalysis.measure(file) { ++calls > 1 };fail("must cancel") }
        catch (_:CancellationException) {}
        assertArrayEquals(before,file.readBytes())
    }
    @Test fun nonFiniteFloatIsRejected() {
        val b=Float.NaN.toBits();val data=byteArrayOf(b.toByte(),(b ushr 8).toByte(),(b ushr 16).toByte(),(b ushr 24).toByte())
        try { WavAnalysis.measure(wav(32,1,data));fail("must reject NaN") }
        catch (_:IllegalArgumentException) {}
    }
    @Test fun chunkBoundaryPreserves24BitStereoFrames() {
        val data=ByteArray(6*15000)
        for (i in data.indices step 6) { data[i+2]=64;data[i+5]=-64 }
        val result=WavAnalysis.measure(wav(24,2,data))
        assertEquals(15000L,result.frames)
        result.channels.forEach { assertEquals(0.5,it.rms,1e-12);assertEquals(0.5,it.samplePeak,0.0) }
    }
    @Test fun changedFileDoesNotReturnMisleadingMeasurement() {
        val file=wav(16,1,ByteArray(128));var checked=false
        try {
            WavAnalysis.measure(file) {
                if (!checked) { checked=true;RandomAccessFile(file,"rw").use { it.setLength(file.length()+2) } }
                false
            }
            fail("must reject a changed recording")
        } catch (_:IllegalStateException) {}
    }
}
