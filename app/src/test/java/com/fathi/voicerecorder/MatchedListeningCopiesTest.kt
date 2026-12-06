package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class MatchedListeningCopiesTest {
 private fun wave(file:File,value:Float,frames:Int=100){RandomAccessFile(file,"rw").use{o->o.write(ByteArray(44));repeat(frames){o.writeInt(Integer.reverseBytes(value.toBits()));o.writeInt(Integer.reverseBytes((-value/2).toBits()))};WavIO.header(o,frames*8L,48000,2,32)}}
 private fun run(action:(File,OrderedEffectsAudition.PairFiles)->Unit){val r=Files.createTempDirectory("matchedlisten").toFile();try{val a=File(r,"a.wav");val b=File(r,"b.wav");wave(a,.5f);wave(b,.25f);action(r,OrderedEffectsAudition.PairFiles("Test",a,b,true))}finally{r.deleteRecursively()}}
 @Test fun attenuatesLouderOnlyAndNeverChangesOriginalOrResult()=run{root,pair->val beforeA=pair.input.readBytes();val beforeB=pair.result.readBytes();val out=MatchedListeningCopies.render(pair,root);assertEquals(.5f,out.inputGain,0f);assertEquals(1f,out.resultGain,0f);assertArrayEquals(out.input.readBytes(),out.result.readBytes());assertArrayEquals(beforeA,pair.input.readBytes());assertArrayEquals(beforeB,pair.result.readBytes());assertTrue(root.listFiles()!!.none{it.name.startsWith("listen_af_") || it.name.startsWith("listen_bf_")})}
 @Test fun differingTimelineLengthsRemainSeparateNotSubtracted()=run{root,pair->wave(pair.result,.25f,70);val out=MatchedListeningCopies.render(pair.copy(aligned=false),root);assertEquals(100L,WavIO.read(out.input).dataSize/8);assertEquals(70L,WavIO.read(out.result).dataSize/8);assertEquals(.5f,out.inputGain,0f)}
 @Test fun silenceRefusedRatherThanClaimMatched()=run{root,pair->wave(pair.result,0f);try{MatchedListeningCopies.render(pair,root);fail()}catch(_:IllegalArgumentException){};assertEquals(2,root.listFiles()!!.size)}
 @Test fun cancellationNeverPublishesListeningCopies()=run{root,pair->try{MatchedListeningCopies.render(pair,root){true};fail()}catch(_:java.util.concurrent.CancellationException){};assertEquals(2,root.listFiles()!!.size)}
}
