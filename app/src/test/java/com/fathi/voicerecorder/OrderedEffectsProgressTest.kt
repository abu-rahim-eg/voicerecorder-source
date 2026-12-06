package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class OrderedEffectsProgressTest {
 @Test fun firstAndLastStageReadoutDoesNotInventElapsedPercentage(){assertEquals("Filter 1 of 3: Gain. Processing. No time estimate available.",OrderedEffectsProgress.stage(0,3,"Gain",false));assertTrue(OrderedEffectsProgress.stage(2,3,"Normalize",false).startsWith("Filter 3 of 3"))}
 @Test fun bypassIsExplicit(){assertEquals("Filter 1 of 1: Gain. Bypassed.",OrderedEffectsProgress.stage(0,1,"Gain",true))}
 @Test(expected=IllegalArgumentException::class) fun invalidStageRefused(){OrderedEffectsProgress.stage(3,3,"Gain",false)}
 @Test(expected=IllegalArgumentException::class) fun emptyListHasNoImaginaryStage(){OrderedEffectsProgress.stage(0,0,"Gain",false)}
 @Test fun actualRenderReportsOnlyOrderedStagesAndCopyMilestone(){
  val root=java.nio.file.Files.createTempDirectory("progress").toFile()
  try{val file=java.io.File(root,"in.wav");java.io.RandomAccessFile(file,"rw").use{it.write(ByteArray(44));repeat(100){_->it.writeInt(Integer.reverseBytes(.2f.toBits()))};WavIO.header(it,400,48000,1,32)}
   val events=mutableListOf<String>();val fx=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.GAIN))
   val rendered=OrderedEffectsAudition.renderWithProgress(null,file,root,fx,{events.add(it)})
   assertEquals(3,events.size);assertTrue(events[0].startsWith("Filter 1 of 2"));assertTrue(events[1].startsWith("Filter 2 of 2"));assertTrue(events[2].contains("verified"));rendered.verify()
  }finally{root.deleteRecursively()}
 }
}

