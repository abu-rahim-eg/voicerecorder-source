package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.sin

class GtcrnAudioTest {
    private fun wav(root: File, count: Int): File {
        val file=File(root,"input.wav")
        RandomAccessFile(file,"rw").use { output ->
            output.write(ByteArray(44))
            repeat(count) { i -> val bits=(0.25*sin(i*0.07)).toFloat().toBits();repeat(4) { output.write(bits ushr (8*it)) } }
            WavIO.header(output,count*4L,16000,1,32)
        };return file
    }
    private fun samples(file: File): List<Float> = RandomAccessFile(file,"r").use { input ->
        val info=WavIO.read(file);input.seek(info.dataOffset)
        List((info.dataSize/4).toInt()) { Float.fromBits(input.readUnsignedByte() or (input.readUnsignedByte() shl 8) or
            (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 24)) }
    }
    @Test fun bypassSpectrumRetainsFullDurationAtAllBoundaries() {
        for (count in listOf(1,255,256,257,511,512,513,1025,33001)) {
            val root=Files.createTempDirectory("gtcrn-stft").toFile();val input=wav(root,count);val output=File(root,"result.wav")
            GtcrnAudio.render(input,output,{ it })
            assertEquals(count*4L,WavIO.read(output).dataSize)
            samples(input).zip(samples(output)).forEach { (a,b) -> assertEquals(a.toDouble(),b.toDouble(),1e-6) }
        }
    }
    @Test fun zeroMixIsExactlyDryForFloatInput() {
        val root=Files.createTempDirectory("gtcrn-dry").toFile();val input=wav(root,5000);val output=File(root,"result.wav")
        GtcrnAudio.render(input,output,{ FloatArray(514) },0)
        assertArrayEquals(input.readBytes(),output.readBytes())
    }
    @Test fun zeroSpectrumIsSilentAtFullWet() {
        val root=Files.createTempDirectory("gtcrn-zero").toFile();val input=wav(root,5000);val output=File(root,"result.wav")
        GtcrnAudio.render(input,output,{ FloatArray(514) })
        assertTrue(samples(output).all { it==0f })
    }
    @Test fun cancellationDeletesOnlyUnfinishedResult() {
        val root=Files.createTempDirectory("gtcrn-cancel").toFile();val input=wav(root,5000);val before=input.readBytes();val output=File(root,"result.wav");var checks=0
        try { GtcrnAudio.render(input,output,{ it },cancelled={ ++checks>5 });fail("must cancel") }
        catch (_:java.util.concurrent.CancellationException) {}
        assertFalse(output.exists());assertArrayEquals(before,input.readBytes())
    }
    @Test fun fftRoundtripRestoresSignal() {
        val original=DoubleArray(512) { sin(it*0.17) };val real=original.copyOf();val imaginary=DoubleArray(512)
        AudioFft.transform(real,imaginary);AudioFft.transform(real,imaginary,true)
        real.indices.forEach { assertEquals(original[it],real[it],1e-10);assertEquals(0.0,imaginary[it],1e-10) }
    }
    @Test fun pinnedModelReferenceMatchesInputSpectrumAndReconstruction() {
        val root=Files.createTempDirectory("gtcrn-real-reference").toFile()
        fun resource(name: String)=javaClass.getResourceAsStream("/gtcrn/"+name)!!.use { it.readBytes() }
        fun floats(name: String): FloatArray {
            val b=java.nio.ByteBuffer.wrap(resource(name)).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return FloatArray(b.remaining()).also { b.get(it) }
        }
        val input=File(root,"input.wav").apply { writeBytes(resource("input.wav")) }
        val output=File(root,"output.wav");val spectrum=floats("input-spectrum.f32");val processed=floats("output-spectrum.f32");var frame=0
        GtcrnAudio.render(input,output,{ actual ->
            actual.indices.forEach { k -> assertEquals(spectrum[frame*514+k].toDouble(),actual[k].toDouble(),2e-6) }
            processed.copyOfRange(frame*514,++frame*514)
        })
        assertEquals(9,frame)
        val expected=floats("expected.f32");val actual=samples(output)
        assertEquals(2049,actual.size)
        actual.indices.forEach { assertEquals(expected[it].toDouble(),actual[it].toDouble(),2e-6) }
    }

}
