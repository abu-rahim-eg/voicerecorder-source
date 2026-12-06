package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class RenderPublicationTest {
 private fun fixture():Pair<File,File> {
  val root=Files.createTempDirectory("render-publication").toFile();val input=File(root,"input.wav")
  RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(8000) {i ->val bits=(if(i<1000).25f else 0f).toBits();repeat(4){out.write(bits ushr(it*8))}};WavIO.header(out,32000,16000,1,32)}
  return input to root
 }
 private fun race(prefix:String,render:(File,File,()->Boolean)->Unit) {
  val(input,root)=fixture();val before=input.readBytes();val output=File(root,"result.wav");var created=false
  try {render(input,output) {
   if(!created&&root.list()!!.any {it.startsWith(prefix)}) {output.writeText("unrelated file");created=true};false
  };fail()} catch(_:java.nio.file.FileAlreadyExistsException) {}
  assertTrue(created);assertEquals("unrelated file",output.readText());assertArrayEquals(before,input.readBytes())
  assertFalse(root.list()!!.any {it.startsWith(prefix)})
 }
 @Test fun eqDoesNotReplaceLateDestination()=race(".eq_render_") {input,out,cancel ->EqWavRender.render(input,out,EqSnapshot.capture(EqEngine()),cancel);Unit}
 @Test fun gapEditingDoesNotReplaceLateDestination()=race(".gap_render_") {input,out,cancel ->GapShortening.render(input,out,GapShortening.Parameters(amount=0),cancel);Unit}
 @Test fun compressorDoesNotReplaceLateDestination()=race(".dynamics_render_") {input,out,cancel ->DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR),cancel);Unit}
 @Test fun lookaheadLimiterDoesNotReplaceLateDestination()=race(".limiter_render_") {input,out,cancel ->DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER),cancel);Unit}
 @Test fun oversampledSaturationDoesNotReplaceLateDestination()=race(".saturation_render_") {input,out,cancel ->DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,oversampling=8),cancel);Unit}
 @Test fun clickRepairDoesNotReplaceLateDestination()=race(".click_render_") {input,out,cancel ->ClickRepair.render(input,out,ClickRepair.Parameters(),cancel);Unit}
 @Test fun humRepairDoesNotReplaceLateDestination()=race(".hum_render_") {input,out,cancel ->HumRepair.render(input,out,HumRepair.Parameters(),cancel);Unit}
 @Test fun intervalRepairDoesNotReplaceLateDestination()=race(".interval_render_") {input,out,cancel ->IntervalRepair.render(input,out,IntervalRepair.Parameters(endMs=200),cancel)}
 @Test fun timeSilenceDoesNotReplaceLateDestination()=race(".time_render_") {input,out,cancel ->TimeSelectionEdit.render(input,out,50,200,TimeSelectionEdit.Mode.SILENCE,cancel);Unit}
 @Test fun timeDeleteDoesNotReplaceLateDestination()=race(".time_render_") {input,out,cancel ->TimeSelectionEdit.render(input,out,50,200,TimeSelectionEdit.Mode.DELETE,cancel);Unit}
 @Test fun monoPreparationDoesNotReplaceLateDestination()=race(".prepare_render_") {input,out,cancel ->MonoPreparation.render(input,out,16000,cancel)}
 @Test fun gtcrnDoesNotReplaceLateDestination()=race(".gtcrn_render_") {input,out,cancel ->GtcrnAudio.render(input,out,{it},100,cancel)}
 @Test fun vadDoesNotReplaceLateDestination()=race(".vad_render_") {input,out,cancel ->SileroAudio.render(input,out,SileroAudio.Parameters(),object:SileroAudio.Detector {override fun probability(samples:FloatArray)=1f},cancel);Unit}
}
