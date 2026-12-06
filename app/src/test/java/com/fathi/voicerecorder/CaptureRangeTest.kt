package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CaptureRangeTest {
 private fun pcm(values:FloatArray,bits:Int=32):ByteArray {val b=ByteBuffer.allocate(values.size*bits/8).order(ByteOrder.LITTLE_ENDIAN);values.forEach{when(bits){16->b.putShort((it*32768).toInt().toShort());24->{val v=(it*8388608).toInt();repeat(3){n->b.put((v ushr (n*8)).toByte())}};else->b.putFloat(it)}};return b.array()}
 @Test fun preservesFramesAndSilencesBothOutsideBoundsAtAllDepths(){for(bits in listOf(16,24,32)){
  val input=pcm(FloatArray(480){when(it/160){0->.1f;1->.001f;else->.9f}},bits)
  val p=CaptureRange.Processor(CaptureRange.Parameters(lowerDb=-30,upperDb=-10),8000,1,bits);val out=p.process(input)+p.finish();val n=160*bits/8
  assertEquals(input.size,out.size);assertArrayEquals(input.copyOfRange(0,n),out.copyOfRange(0,n));assertTrue(out.drop(n).all{it==0.toByte()})}}
 @Test fun loudestChannelControlsBothButUnityNeverChangesBytes(){val input=pcm(FloatArray(640){if(it%2==0).1f else -.001f});val p=CaptureRange.Processor(CaptureRange.Parameters(lowerDb=-30,upperDb=-10),8000,2,32);assertArrayEquals(input,p.process(input)+p.finish())}
 @Test fun fadesAndDetectorAreReadFragmentIndependent(){val settings=CaptureRange.Parameters(true,-30,-10,true,40,40);val input=pcm(FloatArray(1280){if(it in 160..799).1f else 0f})
  val a=CaptureRange.Processor(settings,8000,1,32);val expected=a.process(input)+a.finish();val b=CaptureRange.Processor(settings,8000,1,32);var at=0;val output=java.io.ByteArrayOutputStream()
  while(at<input.size){val n=minOf(148,input.size-at);output.write(b.process(input.copyOfRange(at,at+n)));at+=n};output.write(b.finish());assertArrayEquals(expected,output.toByteArray());assertEquals(input.size,expected.size)
  val f=ByteBuffer.wrap(expected).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();assertTrue(f[160]<.001f);assertTrue(f[450]>.05f);assertTrue(f[799]<.001f)
 }
 @Test fun partialTailKeptAndEndAloneDoesNotFadeOut(){val input=pcm(FloatArray(1001){.1f});val p=CaptureRange.Processor(CaptureRange.Parameters(fadesEnabled=true,fadeOutMs=60),44100,1,32);assertArrayEquals(input,p.process(input)+p.finish());assertEquals(0,p.finish().size)}
 @Test fun disabledIsExactAndFadesCanBeDisabledWithoutClearingValues(){val input=pcm(floatArrayOf(.00001f,.9f));val p=CaptureRange.Processor(CaptureRange.Parameters(enabled=false,lowerDb=-30,upperDb=-10,fadesEnabled=true,fadeInMs=60),8000,1,32);assertArrayEquals(input,p.process(input));val q=CaptureRange.Processor(CaptureRange.Parameters(fadeInMs=60,fadeOutMs=60),8000,1,32);val full=pcm(FloatArray(160){.1f});assertArrayEquals(full,q.process(full)+q.finish())}
 @Test fun invalidBoundsAndExcessiveMemoryRefused(){for(p in listOf(CaptureRange.Parameters(lowerDb=-10,upperDb=-30),CaptureRange.Parameters(fadeInMs=-1)))try{p.validate();fail()}catch(_:IllegalArgumentException){};try{CaptureRange.Processor(CaptureRange.Parameters(fadesEnabled=true,fadeOutMs=60000),192000,2,32);fail()}catch(_:IllegalArgumentException){}}
 @Test fun nonFiniteFloatRejectedWhenEnabled(){val p=CaptureRange.Processor(CaptureRange.Parameters(),8000,1,32);try{p.process(pcm(FloatArray(160){Float.NaN}));fail()}catch(_:IllegalArgumentException){}}
}
