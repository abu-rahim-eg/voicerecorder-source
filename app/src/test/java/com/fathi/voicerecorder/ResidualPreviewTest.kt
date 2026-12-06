package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class ResidualPreviewTest {
    private fun root()=Files.createTempDirectory("residual-test").toFile()
    private fun wav(root: File, name: String, values: List<Float>): File {
        val file=File(root,name)
        RandomAccessFile(file,"rw").use { out ->
            out.write(ByteArray(44))
            values.forEach { value -> val bits=value.toBits();repeat(4) { out.write(bits ushr (8*it)) } }
            WavIO.header(out,values.size*4L,16000,1,32)
        }
        return file
    }
    private fun samples(file: File): List<Float> {
        val info=WavIO.read(file)
        return RandomAccessFile(file,"r").use { input ->
            input.seek(info.dataOffset)
            List((info.dataSize/4).toInt()) {
                val bits=input.readUnsignedByte() or (input.readUnsignedByte() shl 8) or
                    (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 24)
                Float.fromBits(bits)
            }
        }
    }
    @Test fun rendersActualDifferenceWithoutOverwritingOrClamping() {
        val r=root();val a=wav(r,"original.wav",listOf(0.5f,-0.75f,1f));val b=wav(r,"processed.wav",listOf(0.25f,0.75f,-1f))
        val beforeA=a.readBytes();val beforeB=b.readBytes();val output=File(r,"residual.wav")
        ResidualPreview.render(a,b,output,ResidualPreview.Alignment(16000,1,3))
        assertEquals(listOf(0.25f,-1.5f,2f),samples(output))
        assertArrayEquals(beforeA,a.readBytes());assertArrayEquals(beforeB,b.readBytes())
        val before=output.readBytes()
        try { ResidualPreview.render(a,b,output,ResidualPreview.Alignment(16000,1,3));fail("must not overwrite") }
        catch (_:IllegalArgumentException) {}
        assertArrayEquals(before,output.readBytes())
    }
    @Test fun identicalAudioProducesZeroResidual() {
        val r=root();val a=wav(r,"original.wav",List(5000) { 0.125f });val output=File(r,"residual.wav")
        ResidualPreview.render(a,a,output,ResidualPreview.Alignment(16000,1,5000))
        assertTrue(samples(output).all { it==0f });assertEquals(5000*4L,WavIO.read(output).dataSize)
    }
    @Test fun missingFramesCannotBeMistakenForAlignedRemovedAudio() {
        val r=root();val a=wav(r,"original.wav",listOf(1f,0f));val b=wav(r,"processed.wav",listOf(1f));val output=File(r,"residual.wav")
        try { ResidualPreview.render(a,b,output,ResidualPreview.Alignment(16000,1,2));fail("must reject incomplete result") }
        catch (_:IllegalArgumentException) {}
        assertFalse(output.exists())
    }
    @Test fun cancellationRemovesPendingOutputAndPreservesSources() {
        val r=root();val a=wav(r,"original.wav",List(10000) { 0.5f });val b=wav(r,"processed.wav",List(10000) { 0.25f })
        val beforeA=a.readBytes();val beforeB=b.readBytes();var checks=0
        try {
            ResidualPreview.render(a,b,File(r,"residual.wav"),ResidualPreview.Alignment(16000,1,10000)) { ++checks>=6 }
            fail("must cancel")
        } catch (_:java.util.concurrent.CancellationException) {}
        assertArrayEquals(beforeA,a.readBytes());assertArrayEquals(beforeB,b.readBytes())
        assertEquals(setOf("original.wav","processed.wav"),r.list()!!.toSet())
    }
    @Test fun nonFiniteInputCannotProducePreview() {
        val r=root();val a=wav(r,"original.wav",listOf(Float.NaN));val b=wav(r,"processed.wav",listOf(0f))
        try { ResidualPreview.render(a,b,File(r,"residual.wav"),ResidualPreview.Alignment(16000,1,1));fail("must reject") }
        catch (_:IllegalArgumentException) {}
        assertEquals(setOf("original.wav","processed.wav"),r.list()!!.toSet())
    }
}
