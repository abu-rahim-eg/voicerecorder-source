package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
class MultitrackProjectFileTest {
 private fun project()=MultitrackProject("Session 1",48000,listOf(MultitrackProject.Source("s","content://provider/tree/تسجيل%20one/document/audio",1000,48000,2)),listOf(MultitrackProject.Track("a","Voice",listOf(MultitrackProject.Clip("c","s",100,600,50,-3.0,true)),-6.0,.25,false,true)),-1.0)
 @Test fun roundTripPreservesExactReferencesAndAllDecisionsWithoutOpeningSources() {
  val p=project();assertEquals(p,MultitrackProjectFile.decode(MultitrackProjectFile.encode(p).inputStream()))
  val root=Files.createTempDirectory("project-file").toFile();val out=File(root,"session.vrm")
  MultitrackProjectFile.saveNew(p,out);assertEquals(p,out.inputStream().use{MultitrackProjectFile.decode(it)});assertEquals(listOf("session.vrm"),root.list()!!.toList())
 }
 @Test fun occupiedProjectIsNotChangedAndSourceRemainsUnopened() {
  val root=Files.createTempDirectory("project-collision").toFile();val out=File(root,"session.vrm").apply{writeText("older project")}
  try {MultitrackProjectFile.saveNew(project(),out);fail()}catch(_:IllegalArgumentException){}
  assertEquals("older project",out.readText());assertEquals(1,root.list()!!.size)
 }
 @Test fun truncatedTrailingAndUnsupportedDataAreRejected() {
  val bytes=MultitrackProjectFile.encode(project())
  for(cut in listOf(0,1,7,bytes.size-1))try{MultitrackProjectFile.decode(bytes.copyOf(cut).inputStream());fail()}catch(_:Exception){}
  try{MultitrackProjectFile.decode((bytes+byteArrayOf(0)).inputStream());fail()}catch(_:IllegalArgumentException){}
  bytes[7]=14;try{MultitrackProjectFile.decode(bytes.inputStream());fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun theStartAndEndOfTheMixAreSavedWithTheProject() {
  val p=project().copy(mixStartFrame=100,mixEndFrame=400)
  val bytes=MultitrackProjectFile.encode(p)
  assertEquals("a stored pair makes the file version 13",13,DataInputStream(bytes.inputStream()).let{it.readInt();it.readInt()})
  assertEquals(p,MultitrackProjectFile.decode(bytes.inputStream()))
  val root=Files.createTempDirectory("project-pair").toFile();val out=File(root,"session.vrm")
  MultitrackProjectFile.saveNew(p,out)
  val reopened=out.inputStream().use{MultitrackProjectFile.decode(it)}
  assertEquals(p,reopened);assertEquals(100L to 400L,reopened.mixPair)
 }
 @Test fun aProjectSavedBeforeThisChangeOpensWithTheWholeMix() {
  val p=project()
  val bytes=MultitrackProjectFile.encode(p)
  assertEquals("no pair and no ripple is version 11",11,DataInputStream(bytes.inputStream()).let{it.readInt();it.readInt()})
  val back=MultitrackProjectFile.decode(bytes.inputStream())
  assertEquals(0L,back.mixStartFrame);assertEquals(0L,back.mixEndFrame)
  assertEquals(0L to back.durationFrames,back.mixPair)
 }
 @Test fun rippleAndAPairAreBothKeptInTheSameFile() {
  val base=project()
  val p=base.copy(tracks=base.tracks.map{it.copy(ripple=true)},mixStartFrame=100,mixEndFrame=400)
  val bytes=MultitrackProjectFile.encode(p)
  assertEquals(13,DataInputStream(bytes.inputStream()).let{it.readInt();it.readInt()})
  val back=MultitrackProjectFile.decode(bytes.inputStream())
  assertEquals(p,back);assertEquals(true,back.tracks.first().ripple);assertEquals(100L to 400L,back.mixPair)
 }
 @Test fun aPairOutsideTheProjectIsRefused() {
  val base=project()
  try{base.copy(mixStartFrame=400,mixEndFrame=100);fail()}catch(_:IllegalArgumentException){}
  try{base.copy(mixStartFrame=0,mixEndFrame=5000);fail()}catch(_:IllegalArgumentException){}
  try{base.copy(mixStartFrame=-1,mixEndFrame=400);fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun malformedCountAndOversizedStreamsFailBounded() {
  val b=ByteArrayOutputStream();DataOutputStream(b).apply{writeInt(0x56524d31);writeInt(1);writeUTF("x");writeInt(48000);writeDouble(0.0);writeInt(Int.MAX_VALUE);flush()}
  try{MultitrackProjectFile.decode(b.toByteArray().inputStream());fail()}catch(_:IllegalArgumentException){}
  var read=0
  val input=object:InputStream(){override fun read():Int {read++;return 0};override fun read(b:ByteArray,off:Int,len:Int):Int {java.util.Arrays.fill(b,off,off+len,0.toByte());read+=len;return len}}
  try{MultitrackProjectFile.decode(input);fail()}catch(_:IllegalArgumentException){}
  assertEquals(16*1024*1024+1,read)
 }
 @Test fun projectRoundTripRetainsExactClipTrackAndMasterEqRouting() {
  val base=project();val snapshot=EqSnapshot(-3f,true,listOf(EqBand(1,freqHz=800f,gainDb=4f,q=.8f)))
  val p=base.copy(eq=MultitrackEq(mapOf("c" to snapshot),mapOf("a" to snapshot),snapshot))
  val q=MultitrackProjectFile.decode(MultitrackProjectFile.encode(p).inputStream())
  assertEquals(p,q);assertEquals(snapshot.encode(),q.eq.clips.getValue("c").encode())
  try{p.copy(eq=MultitrackEq(tracks=mapOf("missing" to snapshot)));fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun splittingClipKeepsItsEqOnBothResultingClips() {
  val base=project();val snapshot=EqSnapshot.capture(EqEngine().apply{outputGainDb=-6f})
  val p=base.copy(eq=MultitrackEq(clips=mapOf("c" to snapshot)))
  val q=p.split("c",200,"right")
  assertEquals(snapshot,q.eq.clips["c"]);assertEquals(snapshot,q.eq.clips["right"]);assertEquals(1,p.eq.clips.size)
 }
 @Test fun versionFourKeepsSeparateListsAndSplitRemovalRoutes(){
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.GAPS))
  val p=project().copy(effects=MultitrackEffects(mapOf("c" to chain),mapOf("a" to chain),chain))
  assertEquals(p,MultitrackProjectFile.decode(MultitrackProjectFile.encode(p).inputStream()))
  val split=p.split("c",200,"right");assertEquals(chain,split.effects.clips["right"])
  assertFalse(split.removeClip("right").effects.clips.containsKey("right"))
  val removed=p.removeTrack("a");assertTrue(removed.effects.clips.isEmpty());assertTrue(removed.effects.tracks.isEmpty())
 }
 @Test fun legacyVersionThreeLoadsWithNoInventedFilterLists(){
  val p=project();val encoded=MultitrackProjectFile.encode(p);val legacy=encoded.copyOf(encoded.size-55);legacy[7]=3
  assertEquals(p,MultitrackProjectFile.decode(legacy.inputStream()))
 }
 @Test fun legacyVersionTwoLoadsWithNoInventedEq() {
  val p=project();val encoded=MultitrackProjectFile.encode(p)
  // V4 appends 8 route-count bytes and a length-prefixed 13-byte empty chain.
  // V3 has 9 bytes of empty EQ routing.
  val legacy=encoded.copyOf(encoded.size-64);legacy[7]=2
  assertEquals(p,MultitrackProjectFile.decode(legacy.inputStream()))
 }
 @Test fun trackQuickListRoundTripsAndDefaultTracksStayNull(){
  val p=project();val q=listOf(OrderedAudioEffects.Kind.BALANCE,OrderedAudioEffects.Kind.EQ)
  val custom=p.copy(tracks=p.tracks.map{it.copy(quick=q)});assertEquals(custom,MultitrackProjectFile.decode(MultitrackProjectFile.encode(custom).inputStream()))
  assertNull(MultitrackProjectFile.decode(MultitrackProjectFile.encode(p).inputStream()).tracks.single().quick)
  val empty=p.copy(tracks=p.tracks.map{it.copy(quick=emptyList())});assertEquals(emptyList<OrderedAudioEffects.Kind>(),MultitrackProjectFile.decode(MultitrackProjectFile.encode(empty).inputStream()).tracks.single().quick)
 }
 @Test fun invalidQuickListRefused(){try{project().let{it.copy(tracks=it.tracks.map{t->t.copy(quick=listOf(OrderedAudioEffects.Kind.EQ,OrderedAudioEffects.Kind.EQ))})};fail()}catch(_:IllegalArgumentException){}}
}
