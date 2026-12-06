package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class SoundRepairPlanTest {
 private fun fixture():Pair<File,File> {
  val root=Files.createTempDirectory("repair-plan").toFile();val input=File(root,"in.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(16000) {i ->val b=(if(i%20<10).1f else -.1f).toBits();repeat(4) {out.write(b ushr(it*8))}};WavIO.header(out,64000,16000,1,32)}
  return input to root
 }
 @Test fun allFourStagesRetainSettingsAndUsePreviousOutputWithoutChangingOriginal() {
  val (input,root)=fixture();val before=input.readBytes()
  val plan=SoundRepairPlan(ClickRepair.Parameters(),HumRepair.Parameters(),IntervalRepair.Parameters(200,400,IntervalRepair.Mode.PLOSIVE),IntervalRepair.Parameters(600,800,IntervalRepair.Mode.BREATH))
  assertEquals(plan,plan.copy())
  EnhancementDraft(input,root).use {d ->
   plan.render(d)
   val click=d.stagePair(1350)!!;val hum=d.stagePair(1400)!!;val plosive=d.stagePair(1410)!!;val breath=d.stagePair(1420)!!
   assertEquals(click.second,hum.first);assertEquals(hum.second,plosive.first);assertEquals(plosive.second,breath.first)
   assertEquals(WavIO.read(input).dataSize,WavIO.read(d.latest()).dataSize)
   assertArrayEquals(before,input.readBytes())
  }
 }
 @Test fun emptyPlanIsNeutralAndInvalidSelectedIntervalDoesNotReplacePreviousAcceptedStage() {
  val (input,root)=fixture()
  EnhancementDraft(input,root).use {d ->
   val initial=d.latest();SoundRepairPlan().render(d);assertEquals(initial,d.latest())
   try {SoundRepairPlan(hum=HumRepair.Parameters(),breath=IntervalRepair.Parameters(900,1100)).render(d);fail()} catch(_:IllegalArgumentException) {}
   assertNotNull(d.stagePair(1400));assertNull(d.stagePair(1420));assertEquals(d.stagePair(1400)!!.second,d.latest())
  }
 }
}
