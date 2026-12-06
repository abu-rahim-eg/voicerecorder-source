package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import com.fathi.voicerecorder.WaveformLandmarkList as L
class WaveformLandmarkListTest {
 private fun file(samples:List<Pair<Float,Float>>):File{val f=File(Files.createTempDirectory("landmarklist").toFile(),"in.wav");RandomAccessFile(f,"rw").use{r->r.write(ByteArray(44));val b=ByteBuffer.allocate(samples.size*8).order(ByteOrder.LITTLE_ENDIAN);samples.forEach{b.putFloat(it.first);b.putFloat(it.second)};r.write(b.array());WavIO.header(r,samples.size*8L,8000,2,32)};return f}
 private val sig=List(16000){if(it in 1000..2999 || it in 9000..11999)0f to 0f else .5f to .5f}
 @Test fun listsEverySilenceWithDurationInOrder(){val i=L.scan(file(sig),L.Settings(types=setOf(L.Type.SILENCE)));assertEquals(listOf(1000L,9000L),i.landmarks.map{it.frame});assertEquals(listOf(2000L,3000L),i.landmarks.map{it.silenceFrames});assertEquals(8000,i.rate)}
 @Test fun firstLastAndNumberAreOneBased(){val i=L.scan(file(sig),L.Settings(types=setOf(L.Type.SILENCE)));assertEquals(1000L,L.first(i.landmarks)!!.frame);assertEquals(9000L,L.last(i.landmarks)!!.frame);assertEquals(9000L,L.byNumber(i.landmarks,2)!!.frame);assertNull(L.byNumber(i.landmarks,0));assertNull(L.byNumber(i.landmarks,3))}
 @Test fun describeSpeaksNumberTypeTimeAndDuration(){val i=L.scan(file(sig),L.Settings(types=setOf(L.Type.SILENCE)));assertTrue(L.describe(i,1).contains("silence"));assertTrue(L.describe(i,1).contains("250 milliseconds"));assertEquals("No landmark number 5",L.describe(i,5))}
 @Test fun typeChoiceFiltersPeaks(){val s=List(16000){when{it in 1600..1759 ->.8f to -.8f;it in 9600..9759 ->.9f to -.9f;else->.1f to -.1f}};val i=L.scan(file(s),L.Settings(types=setOf(L.Type.PEAK)));assertTrue(i.landmarks.isNotEmpty());assertTrue(i.landmarks.all{it.type==L.Type.PEAK})}
 @Test fun peakSensitivityRaisesFloor(){val s=List(16000){if(it in 1600..1759)(.02f to .02f) else if(it in 9600..9759)(.9f to .9f) else (.001f to .001f)};val low=L.scan(file(s),L.Settings(silenceDb=-60,types=setOf(L.Type.PEAK)));val high=L.scan(file(s),L.Settings(silenceDb=-60,peakAboveSilenceDb=30,types=setOf(L.Type.PEAK)));assertTrue(low.landmarks.size>high.landmarks.size)}
 @Test fun selectionBetweenIsOrderIndependentAndRejectsBad(){val i=L.scan(file(sig),L.Settings(types=setOf(L.Type.SILENCE)));assertEquals(1000L to 9000L,L.selectionBetween(i,2,1));assertNull(L.selectionBetween(i,1,1));assertNull(L.selectionBetween(i,1,7))}
 @Test fun zeroCrossingSnapFindsNearestSignChangeAndNullWhenNone(){val s=List(8000){if(it<4000)(.5f to .5f) else (-.5f to -.5f)};val f=file(s);assertEquals(4000L,L.snapToZeroCrossing(f,3990,10));assertNull(L.snapToZeroCrossing(f,1000,10));assertNull(L.snapToZeroCrossing(f,99999,10))}
 @Test fun scanLeavesSourceUnchangedAndCancels(){val f=file(sig);val b=f.readBytes();L.scan(f);assertArrayEquals(b,f.readBytes());try{L.scan(f,cancelled={true});fail()}catch(_:java.util.concurrent.CancellationException){};assertArrayEquals(b,f.readBytes())}
 @Test fun presetsAreValidDistinctStartingValues(){assertNotEquals(L.Preset.SPEECH.settings,L.Preset.MUSIC.settings)}
}
