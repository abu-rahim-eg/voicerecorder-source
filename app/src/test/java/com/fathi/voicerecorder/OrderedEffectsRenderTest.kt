package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class OrderedEffectsRenderTest {
 private fun fixture():Pair<File,File>{val root=Files.createTempDirectory("ordered-render").toFile();val input=File(root,"قديم.wav")
  RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));repeat(16000){out.writeInt(Integer.reverseBytes(.25f.toBits()))};WavIO.header(out,64000,16000,1,32)};return input to root}
 private fun gainNormalize(reverse:Boolean):OrderedAudioEffects {
  val c=OrderedAudioEffects().add(if(reverse)listOf(OrderedAudioEffects.Kind.NORMALIZE,OrderedAudioEffects.Kind.GAIN)else listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.NORMALIZE))
  return c.copy(items=c.items.map{if(it.kind==OrderedAudioEffects.Kind.GAIN)it.copy(gainDb=-6.020599913279624)else it.copy(normalization=Normalization.Request(Normalization.Mode.PEAK,-12.041199826559248))})
 }
 @Test fun listOrderChangesActualRenderedResultAndLeavesOriginal(){
  val(input,root)=fixture();val before=input.readBytes()
  OrderedEffectsRender.render(null,input,root,gainNormalize(false)).use{assertEquals(.25,WavAnalysis.measure(it.latest()).channels.single().samplePeak,.000001)}
  OrderedEffectsRender.render(null,input,root,gainNormalize(true)).use{assertEquals(.125,WavAnalysis.measure(it.latest()).channels.single().samplePeak,.000001)}
  assertArrayEquals(before,input.readBytes());assertEquals(listOf(input.name),root.list()!!.toList())
 }
 @Test fun deleteActuallyShortensAndFailureCleansWorkspace(){
  val(input,root)=fixture();val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DELETE));val chain=c.replace(c.items.single().copy(startMs=100,endMs=200))
  OrderedEffectsRender.render(null,input,root,chain).use{assertEquals(14400L,WavAnalysis.measure(it.latest()).frames)}
  try{OrderedEffectsRender.render(null,input,root,c.replace(c.items.single().copy(endMs=2000)));fail()}catch(_:IllegalArgumentException){}
  assertEquals(listOf(input.name),root.list()!!.toList())
 }
 @Test fun trackAndClipListsProcessIndependentlyThenMaster(){
  val(input,root)=fixture();val identity=DraftJournal.identity(input)
  val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
  fun gain(db:Double):OrderedAudioEffects{val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));return c.replace(c.items.single().copy(gainDb=db))}
  val p=MultitrackProject("Project",16000,listOf(source),listOf(MultitrackProject.Track("a","A",listOf(MultitrackProject.Clip("c","s",0,16000,0)))),effects=MultitrackEffects(mapOf("c" to gain(-6.020599913279624)),mapOf("a" to gain(-6.020599913279624)),gain(-6.020599913279624)))
  val out=File(root,"result.wav");val report=MultitrackEffectsRender.renderIn(null,root,p,out,MultitrackSourceAccess.local)
  assertEquals(.03125,report.samplePeak,.000001);assertEquals(16000L,report.frames);assertEquals(0L,report.overrangeSamples)
  assertEquals(setOf(input.name,out.name),root.list()!!.toSet())
 }
 @Test fun aFilterThatCannotRunIsNamedAndTheRestOfTheListStillRuns(){
  val(input,root)=fixture()
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.PAN_RANGE,OrderedAudioEffects.Kind.GAIN))
   .let{c->c.copy(items=c.items.map{if(it.kind==OrderedAudioEffects.Kind.GAIN)it.copy(gainDb=-6.020599913279624)else it})}
  val messages=mutableListOf<String>()
  OrderedEffectsRender.renderWithProgress(null,input,root,chain,{messages.add(it)}).use{
   // The pan range needs a stereo file, so it is left out and said out loud; the gain still runs.
   assertEquals(.125,WavAnalysis.measure(it.latest()).channels.single().samplePeak,.000001)
  }
  assertTrue(messages.toString(),messages.any{it.startsWith("Not run: Pan range mute")&&it.contains("1 channel")})
 }
 @Test fun bypassSkipsWithoutDeletingParameters(){
  val(input,root)=fixture();val c=gainNormalize(true);val bypass=c.copy(items=c.items.map{it.copy(bypass=true)})
  OrderedEffectsRender.render(null,input,root,bypass).use{assertEquals(.25,WavAnalysis.measure(it.latest()).channels.single().samplePeak,0.0)}
  assertEquals(-6.020599913279624,bypass.items.last().gainDb,0.0)
 }
 @Test fun clipTimeChangeKeepsOtherStartsAndMutedProjectExtent(){
  val(input,root)=fixture();val identity=DraftJournal.identity(input)
  val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
  val c=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DELETE));val chain=c.replace(c.items.single().copy(startMs=100,endMs=200))
  val p=MultitrackProject("Project",16000,listOf(source),listOf(MultitrackProject.Track("a","A",listOf(MultitrackProject.Clip("c","s",0,16000,0))),MultitrackProject.Track("b","B",listOf(MultitrackProject.Clip("d","s",0,16000,32000)),muted=true)),effects=MultitrackEffects(mapOf("c" to chain)))
  val out=File(root,"time.wav");assertEquals(48000L,MultitrackEffectsRender.renderIn(null,root,p,out,MultitrackSourceAccess.local).frames)
  assertEquals(32000L,p.tracks[1].clips.single().position)
 }
 @Test fun wholeListBypassRetainsIndividualDecisionsAndOriginalLevel(){
  val(input,root)=fixture();val c=gainNormalize(true).copy(bypass=true)
  OrderedEffectsRender.render(null,input,root,c).use{assertEquals(.25,WavAnalysis.measure(it.latest()).channels.single().samplePeak,0.0)}
  assertFalse(c.items.first().bypass);assertEquals(c,OrderedEffectsFile.decode(OrderedEffectsFile.encode(c)))
 }
 @Test fun legacyRendererRefusesRatherThanSilentlyIgnoringNewLists(){
  val(input,root)=fixture();val identity=DraftJournal.identity(input)
  val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
  val p=MultitrackProject("Project",16000,listOf(source),listOf(MultitrackProject.Track("a","A",listOf(MultitrackProject.Clip("c","s",0,16000,0)))),effects=MultitrackEffects(master=gainNormalize(true)))
  val output=File(root,"ignored.wav");try{MultitrackWavRender.render(p,output);fail()}catch(_:IllegalArgumentException){};assertFalse(output.exists())
 }

 @Test fun theProjectKnowsWhichFilterListsNeedAConversion(){
  val(input,root)=fixture()
  try{
   val identity=DraftJournal.identity(input)
   val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
   val deep=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEEPFILTER))
   val p=MultitrackProject("Project",16000,listOf(source),listOf(MultitrackProject.Track("a","A",listOf(MultitrackProject.Clip("c","s",0,16000,0)))),effects=MultitrackEffects(mapOf("c" to deep)))
   val plans=MultitrackEffectsRender.conversionPlans(p)
   assertEquals(3,plans.size)
   assertEquals(1,plans.count{it.needsConversion})
   assertEquals(48000,plans.first{it.needsConversion}.converted.single().runRate)
   ConversionPlan.forgetSpokenSession()
   val sentence=ConversionPlan.projectSpokenBefore(plans,16000)
   assertTrue(sentence,sentence.contains("48 kilohertz"))
   assertTrue(sentence,sentence.contains("Your project is not changed"))
   ConversionPlan.forgetSpokenSession()
  }finally{root.deleteRecursively()}
 }

 @Test fun aFilterThatCannotRunStopsTheProjectAndNamesIt(){
  val(input,root)=fixture()
  try{
   val identity=DraftJournal.identity(input)
   val source=MultitrackProject.Source("s",input.absolutePath,16000,16000,1,MultitrackProject.ContentIdentity(identity.length,identity.sha256))
   val balance=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.BALANCE)).let{c->c.replace(c.items.single().copy(balancePercent=30))}
   val p=MultitrackProject("Project",16000,listOf(source),listOf(MultitrackProject.Track("a","A",listOf(MultitrackProject.Clip("c","s",0,16000,0)))),effects=MultitrackEffects(mapOf("c" to balance)))
   val out=File(root,"result.wav")
   var message:String?=null
   try{MultitrackEffectsRender.renderIn(null,root,p,out,MultitrackSourceAccess.local);fail()}catch(e:IllegalArgumentException){message=e.message}
   assertTrue(message ?: "",(message ?: "").contains("Balance left and right"))
   assertTrue(message ?: "",(message ?: "").contains("nothing was written"))
   assertFalse(out.exists())
   assertEquals(setOf(input.name),root.list()!!.toSet())
  }finally{root.deleteRecursively()}
 }
}
