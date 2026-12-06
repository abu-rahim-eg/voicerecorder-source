package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class EnhancementDraftTest {
 private fun fixture(): Pair<File,File> {
  val root=Files.createTempDirectory("enhancement").toFile();val a=File(root,"original.wav")
  RandomAccessFile(a,"rw").use { o ->o.write(ByteArray(44));repeat(1024) { o.write(0);o.write(16) };WavIO.header(o,2048,16000,1,16) };return a to root
 }
 @Test fun neutralFloatWorkingCopyAndSeparateSavePreserveOriginal() {
  val (a,root)=fixture();val before=a.readBytes();val out=File(root,"saved.wav")
  EnhancementDraft(a,root).use { d ->
   assertEquals(32,WavIO.read(d.latest()).bits);assertEquals(16000,WavIO.read(d.latest()).sampleRate)
   d.saveAs(out)
  }
  assertArrayEquals(before,a.readBytes());assertTrue(out.isFile);assertEquals(setOf("original.wav","saved.wav"),root.list()!!.toSet())
 }
 @Test fun eqUsesDenoiseOutputAndEarlierChangeInvalidatesEq() {
  val (a,root)=fixture()
  EnhancementDraft(a,root).use { d ->
   d.renderDenoise { input,output -> input.copyTo(output) };val denoised=d.latest()
   d.renderEq(EqSnapshot.capture(EqEngine().apply { outputGainDb=-6f }),100)
   assertNotEquals(denoised,d.latest());assertTrue(WavAnalysis.measure(d.latest()).channels.single().samplePeak<0.1)
   d.removeDenoise();assertFalse(denoised.exists());assertEquals(0.125,WavAnalysis.measure(d.latest()).channels.single().samplePeak,0.000001)
  }
 }
 @Test fun failedRenderKeepsAcceptedDraftAndOriginal() {
  val (a,root)=fixture();val before=a.readBytes()
  EnhancementDraft(a,root).use { d ->val accepted=d.latest()
   try { d.renderDenoise { _,o ->o.writeText("bad");error("processor failed") };fail() } catch(_:IllegalStateException) {}
   assertEquals(accepted,d.latest());assertArrayEquals(before,a.readBytes())
  }
 }
 @Test fun changedOriginalOrOccupiedOutputCannotSave() {
  val (a,root)=fixture();val out=File(root,"saved.wav").apply { writeText("keep") }
  EnhancementDraft(a,root).use { d ->
   try { d.saveAs(out);fail() } catch(_:IllegalArgumentException) {}
   assertEquals("keep",out.readText());a.appendBytes(byteArrayOf(0,0))
   try { d.saveAs(File(root,"new.wav"));fail() } catch(_:IllegalStateException) {}
   assertFalse(File(root,"new.wav").exists())
  }
 }
 @Test fun stageComparisonUsesImmediateInputAndInvalidatesDependentPairs() {
  val (a,root)=fixture()
  EnhancementDraft(a,root).use { d ->
   assertNull(d.stagePair(0));assertNull(d.stagePair(1))
   d.renderDenoise { input,out ->input.copyTo(out) };val first=d.stagePair(0)!!
   d.renderEq(EqSnapshot.capture(EqEngine().apply { outputGainDb=-3f }),50)
   val second=d.stagePair(1)!!;assertEquals(first.second,second.first)
   assertEquals(d.latest(),second.second);assertEquals(first.first,d.wholePair().first)
   d.removeEq();assertNull(d.stagePair(1));assertEquals(first,d.stagePair(0))
   d.renderEq(EqSnapshot.capture(EqEngine()),100)
   d.renderDenoise { input,out ->input.copyTo(out) }
   assertNull(d.stagePair(1));assertNotEquals(first.second,d.stagePair(0)!!.second)
  }
 }
 @Test fun originalPcmDenoiseReceivesUnconvertedInputAndCreatesFloatStage() {
  val (a,root)=fixture();val before=a.readBytes()
  EnhancementDraft(a,root).use { d ->
   d.renderOriginalDenoise(50) { input,out ->
    assertEquals(a,input);assertEquals(16,WavIO.read(input).bits)
    EqWavRender.render(input,out,EqSnapshot.capture(EqEngine().apply { outputGainDb=-6f }))
   }
   assertEquals(32,WavIO.read(d.latest()).bits)
   val p=WavAnalysis.measure(d.latest()).channels.single().samplePeak
   assertTrue(p in 0.093..0.095);assertArrayEquals(before,a.readBytes())
   d.renderEq(EqSnapshot.capture(EqEngine()),100);assertNotNull(d.stagePair(1))
  }
 }
 @Test fun mismatchedOriginalProcessorOutputCannotBecomeStage() {
  val (a,root)=fixture()
  EnhancementDraft(a,root).use { d ->val before=d.latest()
   try { d.renderOriginalDenoise(100) { _,out ->
    RandomAccessFile(out,"rw").use { o ->o.write(ByteArray(44));o.write(byteArrayOf(1,2));WavIO.header(o,2,48000,1,16) }
   };fail() } catch(_:IllegalArgumentException) {}
   assertEquals(before,d.latest());assertNull(d.stagePair(0))
  }
 }
 @Test fun repeatablePeakBlocksFollowActualEarlierResults() {
  val (a,root)=fixture();val before=a.readBytes()
  EnhancementDraft(a,root).use { d ->
   d.renderNormalize(1,Normalization.Request(Normalization.Mode.PEAK,-12.0))
   val first=d.stagePair(1)!!
   d.renderEq(EqSnapshot.capture(EqEngine().apply { outputGainDb=-6f }),100,190)
   d.renderNormalize(201,Normalization.Request(Normalization.Mode.PEAK,-3.0))
   assertEquals(-3.0,WavAnalysis.measure(d.latest()).channels.single().peakDbfs,0.00001)
   assertNotEquals(first.second,d.stagePair(201)!!.first)
   assertEquals(1024,WavAnalysis.measure(d.latest()).frames.toInt());assertArrayEquals(before,a.readBytes())
  }
 }
 @Test fun originalPcmStageCannotSilentlyBypassEarlierNormalization() {
  val (a,root)=fixture()
  EnhancementDraft(a,root).use { d ->
   d.renderNormalize(1,Normalization.Request(Normalization.Mode.PEAK,-12.0));val accepted=d.latest()
   try { d.renderOriginalDenoise(100,90) { _,_ ->fail("Must reject before original bypass") };fail() }catch(_:IllegalArgumentException){}
   assertEquals(accepted,d.latest())
  }
 }
 @Test fun temporaryEqInputUsesEarlierStagesNotLaterOutput() {
  val (a,root)=fixture()
  EnhancementDraft(a,root).use { d ->
   d.renderNormalize(101,Normalization.Request(Normalization.Mode.PEAK,-12.0));val expected=d.latest()
   d.renderEq(EqSnapshot.capture(EqEngine().apply { outputGainDb=-6f }),100,190)
   d.renderGain(-3.0,290)
   assertEquals(expected,d.inputBefore(190));assertNotEquals(d.latest(),d.inputBefore(190))
  }
 }

 @Test fun gapStageChangesTimelineAndFollowingEffectsUseShortenedInput() {
  val root=Files.createTempDirectory("chain-gaps").toFile();val source=File(root,"in.wav")
  RandomAccessFile(source,"rw").use {o ->o.write(ByteArray(44));repeat(16000) {i ->val bits=(if(i in 3200 until 12800)0f else .1f).toBits();repeat(4){o.write(bits ushr(it*8))}};WavIO.header(o,64000,16000,1,32)}
  val before=source.readBytes()
  EnhancementDraft(source,root).use {d ->
   val report=d.renderGaps(GapShortening.Parameters(minimumMs=200,retainedMs=100,fadeMs=0))
   assertTrue(report.outputFrames<report.inputFrames)
   val shortened=d.latest();d.renderGain(-6.0,2900)
   assertEquals(shortened,d.stagePair(2900)!!.first)
   assertEquals(report.outputFrames,WavIO.read(d.latest()).dataSize/4)
   assertArrayEquals(before,source.readBytes())
   d.renderGaps(GapShortening.Parameters(amount=0))
   assertNull(d.stagePair(2900));assertEquals(64000,WavIO.read(d.latest()).dataSize.toInt())
  }
 }
 @Test fun editingEarlierNormalizeMeasuresItsOwnInputNotLaterEq() {
  val(a,root)=fixture();val before=a.readBytes()
  EnhancementDraft(a,root).use {d ->
   d.renderNormalize(1,Normalization.Request(Normalization.Mode.PEAK,-6.0))
   d.renderEq(EqSnapshot.capture(EqEngine().apply {outputGainDb=-6f}),100,190)
   assertEquals(-12.0,WavAnalysis.measure(d.latest()).channels.single().peakDbfs,0.0001)
   d.renderNormalize(1,Normalization.Request(Normalization.Mode.PEAK,-9.0))
   assertEquals(-9.0,WavAnalysis.measure(d.latest()).channels.single().peakDbfs,0.0001)
   assertNull(d.stagePair(190));assertArrayEquals(before,a.readBytes())
   d.renderNormalize(1,Normalization.Request(Normalization.Mode.PEAK,-9.0))
   assertEquals(-9.0,WavAnalysis.measure(d.latest()).channels.single().peakDbfs,0.0001)
  }
 }
 @Test fun editingEarlierPeakMatchMeasuresItsOwnInputNotDownstreamGain() {
  val(a,root)=fixture();val before=a.readBytes()
  EnhancementDraft(a,root).use {d ->
   d.renderGain(-6.0,2);d.renderPeakMatch(3);d.renderGain(-12.0,4)
   d.renderPeakMatch(3)
   assertEquals(0.125,WavAnalysis.measure(d.latest()).channels.single().samplePeak,0.00001)
   assertNull(d.stagePair(4));assertArrayEquals(before,a.readBytes())
  }
 }
 @Test fun removingEqClearsEveryInvalidatedDownstreamComparison() {
  val(a,root)=fixture();val before=a.readBytes()
  EnhancementDraft(a,root).use {d ->
   d.renderDenoise {input,out ->input.copyTo(out)};val retained=d.stagePair(0)
   d.renderEq(EqSnapshot.capture(EqEngine().apply {outputGainDb=-3f}),100)
   d.renderGain(-6.0,2);d.renderPeakMatch(3)
   val removed=listOf(1,2,3).map {d.stagePair(it)!!.second}
   d.removeEq()
   for(stage in listOf(1,2,3))assertNull(d.stagePair(stage))
   assertEquals(retained,d.stagePair(0));assertEquals(retained!!.second,d.latest())
   assertTrue(removed.none {it.exists()});assertEquals(retained,d.wholePair());assertArrayEquals(before,a.readBytes())
  }
 }
 @Test fun failedNormalizationVerificationNeverAcceptsOrReplacesPriorStage(){
  val root=Files.createTempDirectory("normalization-verify-failure").toFile();val original=File(root,"original.wav")
  RandomAccessFile(original,"rw").use{o->o.write(ByteArray(44));repeat(32000){i->val value=(kotlin.math.sin(2*Math.PI*440*i/16000)*8000).toInt();o.write(value);o.write(value ushr 8)};WavIO.header(o,64000,16000,1,16)}
  var measures=0
  EnhancementDraft(original,root,measureLoudness={file,cancelled->
   if(++measures==2)throw IllegalStateException("Verification unavailable")
   LoudnessWavAnalysis.Result(-18.0,.25)
  }).use{d->
   d.renderGain(-3.0,stage=1);val accepted=d.latest();val before=accepted.readBytes()
   try{d.renderNormalize(1,Normalization.Request(Normalization.Mode.LUFS,-20.0,-1.0));fail()}catch(_:IllegalStateException){}
   assertEquals(2,measures);assertEquals(accepted,d.latest());assertArrayEquals(before,d.latest().readBytes());assertNotNull(d.stagePair(1))
  }
 }

 @Test fun peakMatchSourceChangeBeforeAcceptanceKeepsPriorStage(){
  val(a,root)=fixture();var armed=false;var changed=false
  EnhancementDraft(a,root,cancelled={
   if(armed && !changed && root.walkTopDown().any{it.isFile && it.name.startsWith(".level_render_")}){
    changed=true;RandomAccessFile(a,"rw").use{it.seek(44);it.write(1)}
   };false
  }).use{d->
   d.renderGain(-3.0,stage=1);val accepted=d.latest();val before=accepted.readBytes();armed=true
   try{d.renderPeakMatch(stage=1);fail()}catch(_:IllegalStateException){}
   assertTrue(changed);assertEquals(accepted,d.latest());assertArrayEquals(before,d.latest().readBytes())
  }
 }

 @Test fun normalizationCannotRenderFromChangedMeasuredInput(){
  val(a,root)=fixture();var mutated=false
  EnhancementDraft(a,root,measureLoudness={input,_->
   RandomAccessFile(input,"rw").use{it.seek(44);it.write(1)};mutated=true
   LoudnessWavAnalysis.Result(-18.0,.25)
  }).use{d->
   d.renderGain(-3.0,stage=1);val accepted=d.latest();val before=accepted.readBytes()
   try{d.renderNormalize(1,Normalization.Request(Normalization.Mode.LUFS,-20.0,-1.0));fail()}catch(e:IllegalStateException){assertTrue(e.message!!.contains("changed"))}
   assertTrue(mutated);assertEquals(accepted,d.latest());assertArrayEquals(before,d.latest().readBytes())
  }
 }
}
