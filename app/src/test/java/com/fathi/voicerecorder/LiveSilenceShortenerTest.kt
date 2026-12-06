package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.*
class LiveSilenceShortenerTest {
 private fun pcm(n:Int,v:Float)=ByteBuffer.allocate(n*4).order(ByteOrder.LITTLE_ENDIAN).also{b->repeat(n){b.putFloat(v)}}.array()
 @Test fun quietTimeIsCappedPerGapWithoutMutingOrPadding(){val p=LiveSilenceShortener(LiveSilenceShortener.Settings(-40,1),8000,1,32);val sound=pcm(160,.1f);val quiet=pcm(16000,.001f);val out=p.process(sound+quiet+sound)+p.finish();assertArrayEquals(sound+quiet.copyOf(8000*4)+sound,out);assertEquals(8000L,p.omittedFrames)}
 @Test fun rawSoundPreventsFalseSilenceFromMutedPayload(){val p=LiveSilenceShortener(LiveSilenceShortener.Settings(-40,1),8000,1,32);val input=pcm(16000,0f);assertArrayEquals(input,p.process(input,detector=pcm(16000,.1f))+p.finish());assertEquals(0L,p.omittedFrames)}
 @Test fun fragmentsAndPartialTailAreIndependent(){val input=pcm(161,.1f)+pcm(17001,.001f)+pcm(177,.2f);val processor={LiveSilenceShortener(LiveSilenceShortener.Settings(-40,1),8000,1,32)};val a=processor();val expected=a.process(input)+a.finish();val b=processor();val out=java.io.ByteArrayOutputStream();var at=0;while(at<input.size){val n=minOf(148,input.size-at);out.write(b.process(input.copyOfRange(at,at+n)));at+=n};out.write(b.finish());assertArrayEquals(expected,out.toByteArray());assertEquals(0,b.finish().size)}
 @Test fun loudSecondChannelKeepsBothChannels(){val p=LiveSilenceShortener(LiveSilenceShortener.Settings(-40,1),8000,2,32);val input=ByteBuffer.allocate(16000*8).order(ByteOrder.LITTLE_ENDIAN).also{b->repeat(16000){b.putFloat(0f);b.putFloat(.1f)}}.array();assertArrayEquals(input,p.process(input)+p.finish())}
 @Test fun invalidControlsRefused(){try{LiveSilenceShortener.Settings(-9,1);fail()}catch(_:IllegalArgumentException){};try{LiveSilenceShortener.Settings(-40,0);fail()}catch(_:IllegalArgumentException){}}
}
