package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class SilenceTrimTest {
 private val rate=8000
 private fun audio(frames:Int,ch:Int,loud:IntRange,level:Short=10000):ShortArray=ShortArray(frames*ch){val f=it/ch;if(f in loud)level else 2}
 private fun find(a:ShortArray,ch:Int,db:Int=-50,margin:Int=50)=SilenceTrim.find((a.size/ch).toLong(),rate,ch,db,margin){s,n->a.copyOfRange((s*ch).toInt(),((s+n)*ch).toInt())}
 @Test fun findsSpeechWithMargin(){val a=audio(8000*10,1,16000..39999);val (s,e)=find(a,1)!!;assertEquals(16000-400L,s);assertEquals(40000+400L,e)}
 @Test fun marginClipsAtFileEdges(){val a=audio(8000*2,1,100..15900);val (s,e)=find(a,1)!!;assertEquals(0L,s);assertEquals(16000L,e)}
 @Test fun allQuietReturnsNull(){assertNull(find(audio(8000,1,0..-1),1))}
 @Test fun anyChannelCountsAsLoud(){val a=ShortArray(8000*4*2){2};for(f in 16000..16200)a[f*2+1]=9000;val (s,e)=find(a,2)!!;assertTrue(s<=16000&&e>=16200)}
 @Test fun thresholdDecidesWhatIsQuiet(){val a=audio(8000*4,1,8000..23999,level=200);assertNotNull(find(a,1,-50));assertNull(find(a,1,-30))}
 @Test fun neverCutsInsideLoudPart(){val a=audio(8000*6,1,12345..30001);val (s,e)=find(a,1,margin=0)!!;assertTrue(s<=12345);assertTrue(e>=30002)}
 @Test fun noSpeechInMiddleIsKept(){val a=audio(8000*10,1,8000..9000);for(f in 60000..60500)a[f]=9000;val (s,e)=find(a,1)!!;assertTrue(s<=8000);assertTrue(e>=60501)}
 @Test fun planAcceptsResult(){val a=audio(8000*10,1,16000..39999);val (s,e)=find(a,1)!!;val p=TrimPlan(a.size.toLong(),rate).withEnd(e).withStart(s);assertEquals(15600L,p.startFrame);assertEquals(40400L,p.endFrame)}
}
