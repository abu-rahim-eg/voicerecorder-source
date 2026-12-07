package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.*

class MonoPreparationTest {
    private fun wav(root: File,name: String,rate: Int,channels: Int,count: Int, sample: (Int,Int)->Float): File {
        val f=File(root,name)
        RandomAccessFile(f,"rw").use { out ->
            out.write(ByteArray(44))
            repeat(count) { i -> repeat(channels) { c -> val bits=sample(i,c).toBits();repeat(4) { out.write(bits ushr (it*8)) } } }
            WavIO.header(out,count*channels*4L,rate,channels,32)
        };return f
    }
    private fun values(f: File): FloatArray {
        val info=WavIO.read(f)
        return RandomAccessFile(f,"r").use { input -> input.seek(info.dataOffset);FloatArray((info.dataSize/4).toInt()) {
            Float.fromBits(input.readUnsignedByte() or (input.readUnsignedByte() shl 8) or (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 24))
        } }
    }
    @Test fun exactDurationMonoAverageAndPreservedOriginal() {
        val root=Files.createTempDirectory("mono").toFile();val a=wav(root,"original",44100,2,44101) { _,c -> if(c==0) .75f else -.25f };val before=a.readBytes();val out=File(root,"out")
        MonoPreparation.render(a,out,16000)
        val info=WavIO.read(out);assertEquals(16000,info.sampleRate);assertEquals(1,info.channels);assertEquals(32,info.bits)
        assertEquals((44101L*16000+22050)/44100,info.dataSize/4)
        assertTrue(values(out).all { abs(it-.25f)<1e-6 });assertArrayEquals(before,a.readBytes())
    }
    @Test fun antiAliasSuppressesOutOfBandAndPreservesVoiceBand() {
        val root=Files.createTempDirectory("alias").toFile()
        fun renderTone(hz: Int): Double {
            val a=wav(root,"tone$hz",48000,1,48000) { i,_ -> (.5*sin(2*PI*hz*i/48000)).toFloat() };val out=File(root,"out$hz")
            MonoPreparation.render(a,out,16000);val v=values(out);return sqrt(v.sliceArray(1000..14999).map { it.toDouble().pow(2) }.average())
        }
        assertTrue(renderTone(1000) in .34.. .36)
        assertTrue(renderTone(12000)<.0001)
    }
    @Test fun sameRateIsExactAverageAndUpsampleDoesNotChangeTempo() {
        val root=Files.createTempDirectory("same-rate").toFile();val a=wav(root,"a",16000,2,1601) { i,c -> if(c==0) (i%20)/40f else 0f }
        val out=File(root,"same");MonoPreparation.render(a,out,16000)
        assertTrue(values(out).withIndex().all { (i,v) -> v==(i%20)/80f })
        val up=File(root,"up");MonoPreparation.render(a,up,48000);assertEquals(4803L,WavIO.read(up).dataSize/4)
    }
    @Test fun roomRateConversionPreservesStereoInsteadOfAveraging() {
        val root=Files.createTempDirectory("stereo-room").toFile();try {
            val a=wav(root,"a",48000,2,4801) {_,c ->if(c==0).25f else -.75f};val before=a.readBytes();val out=File(root,"out")
            MonoPreparation.renderChannels(a,out,44100,true)
            val info=WavIO.read(out);assertEquals(2,info.channels);assertEquals(44100,info.sampleRate);assertEquals((4801L*44100+24000)/48000,info.dataSize/info.frameSize)
            assertTrue(values(out).withIndex().all {(i,v)->abs(v-(if(i%2==0).25f else -.75f))<1e-6});assertArrayEquals(before,a.readBytes())
        }finally{root.deleteRecursively()}
    }
    @Test fun sameRateStereoRemainsSampleExact() {
        val root=Files.createTempDirectory("stereo-exact").toFile();try {val a=wav(root,"a",44100,2,89) {i,c ->(i+c)/512f};val out=File(root,"out");MonoPreparation.renderChannels(a,out,44100,true);assertArrayEquals(a.readBytes(),out.readBytes())}finally{root.deleteRecursively()}
    }
    @Test fun cancellationAndExistingTargetNeverDamageOriginal() {
        val root=Files.createTempDirectory("cancel").toFile();val a=wav(root,"a",44100,1,20000) { _,_ -> .5f };val before=a.readBytes();val out=File(root,"out");var checks=0
        try { MonoPreparation.render(a,out,16000) { ++checks>=5 };fail() } catch(_: java.util.concurrent.CancellationException) {}
        assertFalse(out.exists());assertArrayEquals(before,a.readBytes())
        out.writeText("keep")
        try { MonoPreparation.render(a,out,16000);fail() } catch(_: IllegalArgumentException) {}
        assertEquals("keep",out.readText())
    }

    @Test fun eightThousandIsAcceptedAndKeepsStereoApart() {
        val root=Files.createTempDirectory("rate-8000").toFile()
        try {
            val a=wav(root,"a",44100,2,4410) {_,c ->if(c==0).4f else -.4f}
            val out=File(root,"out");MonoPreparation.renderChannels(a,out,8000,true)
            val info=WavIO.read(out)
            assertEquals(8000,info.sampleRate);assertEquals(2,info.channels)
            assertEquals((4410L*8000+22050)/44100,info.dataSize/info.frameSize)
            val v=values(out)
            assertEquals(.4f,v[0],0.001f);assertEquals(-.4f,v[1],0.001f)
            val mono=File(root,"mono");MonoPreparation.renderChannels(a,mono,8000,false)
            val m=values(mono)
            assertEquals(1,WavIO.read(mono).channels);assertEquals(0f,m[0],0.001f)
        } finally { root.deleteRecursively() }
    }
}
