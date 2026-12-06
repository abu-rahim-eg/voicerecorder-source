package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
class WaveformLandmarksTest {
 private fun file(samples:List<Pair<Float,Float>>):File{val f=File(Files.createTempDirectory("landmark").toFile(),"in.wav");RandomAccessFile(f,"rw").use{r->r.write(ByteArray(44));val b=ByteBuffer.allocate(samples.size*8).order(ByteOrder.LITTLE_ENDIAN);samples.forEach{b.putFloat(it.first);b.putFloat(it.second)};r.write(b.array());WavIO.header(r,samples.size*8L,8000,2,32)};return f}
 @Test fun secondChannelAndAntiphaseProtectNonSilence(){val f=file(List(8000){.5f to -.5f});val r=WaveformLandmarks.scan(f,500);assertNull(r.nearestSilenceFrame);assertEquals(4000L,r.loudestFrame);assertEquals(.5,r.peak,0.0)}
 @Test fun nearestSilenceInsideRunReturnsCurrentPosition(){val f=file(List(8000){if(it in 2000..4999)0f to 0f else .5f to -.5f});assertEquals(3200L,WaveformLandmarks.scan(f,400).nearestSilenceFrame)}
 @Test fun nearestSilenceChoosesClosestBoundary(){val f=file(List(8000){if(it in 1000..2999)0f to 0f else .5f to .5f});assertEquals(2999L,WaveformLandmarks.scan(f,700).nearestSilenceFrame)}
 @Test fun shortQuietSpikeIsNotSilence(){val f=file(List(8000){if(it in 3000..3010)0f to 0f else .5f to .5f});assertNull(WaveformLandmarks.scan(f,400).nearestSilenceFrame)}
 @Test fun clippingNearestAndMaximumHaveDifferentMeaning(){val f=file(List(8000){when(it){1000->1f to 0f;6000->2f to -2f;else->.5f to .5f}});val r=WaveformLandmarks.scan(f,100);assertEquals(1000L,r.nearestClipFrame);assertEquals(6000L,r.loudestFrame)}
 @Test fun silentInputHasNoInventedLoudestPoint(){val f=file(List(8000){0f to 0f});val before=f.readBytes();val r=WaveformLandmarks.scan(f,900);assertNull(r.loudestFrame);assertEquals(7200L,r.nearestSilenceFrame);assertArrayEquals(before,f.readBytes())}
 @Test fun cancellationPreservesSource(){val f=file(List(8000){.2f to .2f});val b=f.readBytes();try{WaveformLandmarks.scan(f,0,cancelled={true});fail()}catch(_:java.util.concurrent.CancellationException){};assertArrayEquals(b,f.readBytes())}
 @Test fun directionalSilenceUsesStartAndDoesNotStayAtCurrent(){val f=file(List(16000){if(it in 1000..2999 || it in 9000..11999)0f to 0f else .5f to .5f});val r=WaveformLandmarks.scan(f,600);assertEquals(1000L,r.previousSilence);assertEquals(9000L,r.nextSilence)}
 @Test fun directionalLocalPeaksUseEnvelopeTurningPoints(){val f=file(List(16000){when{it in 1600..1759 ->.8f to -.8f;it in 9600..9759 ->.9f to -.9f;else->.1f to -.1f}});val r=WaveformLandmarks.scan(f,700);assertEquals(1600L,r.previousPeak);assertEquals(9600L,r.nextPeak)}
}
