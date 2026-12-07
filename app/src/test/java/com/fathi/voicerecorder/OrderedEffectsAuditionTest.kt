package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class OrderedEffectsAuditionTest {
 private fun fixture():Pair<File,File>{val root=Files.createTempDirectory("audition").toFile();val input=File(root,"voice.wav")
  RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));repeat(16000){out.writeInt(Integer.reverseBytes(.25f.toBits()))};WavIO.header(out,64000,16000,1,32)};return input to root}
 @Test fun saveUsesExactFrozenOutput(){
  val(input,root)=fixture();val a=OrderedEffectsAudition.render(null,input,root,OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE)))
  val output=File(root,"saved.wav");a.saveAs(output);assertArrayEquals(a.pairs.first().result.readBytes(),output.readBytes())
 }
 @Test fun changedOriginalRefusesFrozenSave(){
  val(input,root)=fixture();val a=OrderedEffectsAudition.render(null,input,root,OrderedAudioEffects());RandomAccessFile(input,"rw").use{it.seek(44);it.writeInt(0)}
  val output=File(root,"saved.wav");try{a.saveAs(output);fail()}catch(_:IllegalStateException){};assertFalse(output.exists())
 }
 @Test fun tamperedPreviewRefusesSave(){
  val(input,root)=fixture();val a=OrderedEffectsAudition.render(null,input,root,OrderedAudioEffects());RandomAccessFile(a.pairs.first().result,"rw").use{it.seek(44);it.writeInt(0)}
  val output=File(root,"saved.wav");try{a.saveAs(output);fail()}catch(_:IllegalStateException){};assertFalse(output.exists())
 }
 @Test fun snapshotsOutliveDraftAndEachStageUsesImmediateInput(){
  val(input,root)=fixture();var c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.GAIN));c=c.copy(items=c.items.map{it.copy(gainDb=-6.020599913279624)})
  val a=OrderedEffectsAudition.render(null,input,root,c);assertEquals(3,a.pairs.size)
  assertTrue(a.pairs.all{it.input.isFile && it.result.isFile && it.aligned})
  assertEquals(a.pairs[1].result,a.pairs[2].input)
  assertEquals(.0625,WavAnalysis.measure(a.pairs[0].result).channels.single().samplePeak,.000001)
  val difference=File(root,"difference.wav");OrderedEffectsAudition.difference(a.pairs[1],difference)
  assertEquals(.125,WavAnalysis.measure(difference).channels.single().samplePeak,.000001)
  DraftWorkspace.remove(a.directory);assertTrue(input.isFile)
 }
 @Test fun timeChangingSemanticsNeverInferAlignmentFromEqualDuration(){
  val(input,root)=fixture();val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAPS))
  val a=OrderedEffectsAudition.render(null,input,root,chain)
  assertEquals(WavAnalysis.measure(a.pairs[0].input).frames,WavAnalysis.measure(a.pairs[0].result).frames)
  assertTrue(a.pairs.none{it.aligned})
  try{OrderedEffectsAudition.difference(a.pairs[0],File(root,"wrong.wav"));fail()}catch(_:IllegalArgumentException){}
  assertFalse(File(root,"wrong.wav").exists())
 }
 // A model filter that needs another rate is now prepared instead of refused, so in this environment the
 // failure here comes from the missing model context, not from the compatibility list. What the check still
 // proves: the compatibility list answers for bypass, and a failed audition leaves the folder as it was.
 @Test fun compatibilityChecksAndACleanFailureLeaveNothingBehind(){
  val(input,root)=fixture();val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.ROOM))
  assertEquals(1,OrderedEffectsCompatibility.issues(c,16000,1).size)
  assertTrue(OrderedEffectsCompatibility.issues(c.copy(bypass=true),16000,1).isEmpty())
  assertTrue(OrderedEffectsCompatibility.issues(c,44100,2).isEmpty())
  try{OrderedEffectsAudition.render(null,input,root,c);fail()}catch(_:IllegalArgumentException){}
  assertEquals(setOf(input.name),root.list()!!.toSet())
 }
 @Test fun stereoTrackUsesIndependentModelAdapterWithoutRelaxingRate(){
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GTCRN,OrderedAudioEffects.Kind.SILERO))
  assertTrue(OrderedEffectsCompatibility.issues(c,16000,2).isEmpty())
  assertEquals(2,OrderedEffectsCompatibility.issues(c,44100,2).size)
  assertTrue(OrderedEffectsCompatibility.issues(c,16000,1).isEmpty())
 }

 @Test fun bypassedStagesStillHaveAuditionsWithSilentDifference(){
  val(input,root)=fixture();val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAPS)).copy(bypass=true)
  val a=OrderedEffectsAudition.render(null,input,root,chain);assertEquals(2,a.pairs.size);assertTrue(a.pairs.all{it.aligned})
  val out=File(root,"bypass.wav");OrderedEffectsAudition.difference(a.pairs[1],out);assertEquals(0.0,WavAnalysis.measure(out).channels.single().samplePeak,0.0)
 }
 @Test fun multitrackAuditionUsesActualUpstreamInputForEachTarget(){
  val(input,root)=fixture();val identity=DraftJournal.identity(input)
  val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
  var gain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));gain=gain.replace(gain.items.single().copy(gainDb=-6.020599913279624))
  val p=MultitrackProject("Session",16000,listOf(source),listOf(MultitrackProject.Track("t","Voice",listOf(MultitrackProject.Clip("c","s",0,16000,0)))),effects=MultitrackEffects(mapOf("c" to gain),mapOf("t" to gain),gain))
  for((target,peak) in listOf(MultitrackEffectsRender.Target("clip","c") to .25,MultitrackEffectsRender.Target("track","t") to .125,MultitrackEffectsRender.Target("master") to .0625)){
   val a=MultitrackEffectsRender.audition(null,root,p,target,gain,MultitrackSourceAccess.local)
   assertEquals(peak,WavAnalysis.measure(a.pairs.first().input).channels.first().samplePeak,.000001)
   assertEquals(peak/2,WavAnalysis.measure(a.pairs.first().result).channels.first().samplePeak,.000001)
   DraftWorkspace.remove(a.directory)
  }
  assertEquals(setOf(input.name),root.list()!!.toSet())
 }

 @Test fun legacyProjectEqAuditionIsBeforeItsOwnEqAndMasterGain(){
  val(input,root)=fixture();val identity=DraftJournal.identity(input)
  val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
  val eq=EqSnapshot.capture(EqEngine().apply{outputGainDb=-6.0206f})
  val p=MultitrackProject("Session",16000,listOf(source),listOf(MultitrackProject.Track("t","Voice",listOf(MultitrackProject.Clip("c","s",0,16000,0)))),masterGainDb=-6.020599913279624,eq=MultitrackEq(mapOf("c" to eq),mapOf("t" to eq),eq))
  for((target,peak) in listOf(MultitrackEffectsRender.Target("clip","c") to .25,MultitrackEffectsRender.Target("track","t") to .125,MultitrackEffectsRender.Target("master") to .0625)){
   val a=MultitrackEffectsRender.auditionEq(null,root,p,target,eq,MultitrackSourceAccess.local)
   assertEquals(peak,WavAnalysis.measure(a.pairs.first().input).channels.first().samplePeak,.000001)
   assertEquals(peak/2,WavAnalysis.measure(a.pairs.first().result).channels.first().samplePeak,.000001)
   DraftWorkspace.remove(a.directory)
  }
 }

 @Test fun aRefusedFilterIsLabelledNotRunAndTheRestStillHasPairs(){
  val(input,root)=fixture()
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.PAN_RANGE,OrderedAudioEffects.Kind.GAIN))
   .let{c->c.copy(items=c.items.map{if(it.kind==OrderedAudioEffects.Kind.GAIN)it.copy(gainDb=-6.020599913279624)else it})}
  val a=OrderedEffectsAudition.render(null,input,root,chain)
  assertEquals(3,a.pairs.size)
  assertTrue(a.pairs[1].label,a.pairs[1].label.contains("not run"))
  assertFalse(a.pairs[1].label.contains("bypassed"))
  assertEquals(.125,WavAnalysis.measure(a.pairs[2].result).channels.single().samplePeak,.000001)
  assertEquals(.25,WavAnalysis.measure(a.pairs[0].input).channels.single().samplePeak,.000001)
 }
}
