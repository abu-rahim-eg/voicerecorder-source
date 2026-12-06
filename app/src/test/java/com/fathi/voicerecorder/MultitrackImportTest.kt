package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class MultitrackImportTest {
 private fun src(id:String)=MultitrackProject.Source(id,"/x/"+id+".wav",1000,48000,2)
 private fun clip(id:String,s:String,frames:Long,pos:Long=0)=MultitrackProject.Clip(id,s,0,frames,pos)
 private fun base():MultitrackProject=MultitrackProject("p",48000,listOf(src("s0")),listOf(MultitrackProject.Track("t0","Track 1",listOf(clip("c0","s0",400,100)))))
 /** Same shape MultitrackAddSource produces: one new single-clip track per picked file, named after the file. */
 private fun withPicked(p:MultitrackProject,names:List<String>):MultitrackProject{var c=p;names.forEachIndexed{i,n->val s=src("n"+i);c=c.copy(sources=c.sources+s,tracks=c.tracks+MultitrackProject.Track("tn"+i,n,listOf(clip("cn"+i,s.id,200L+i,0))))};return c}
 @Test fun defaultNamesCountUpAndSkipUsed(){var p=MultitrackProject("p",48000,emptyList(),emptyList());p=MultitrackImport.addEmptyTrack(p,"a");p=MultitrackImport.addEmptyTrack(p,"b");assertEquals(listOf("Track 1","Track 2"),p.tracks.map{it.name})
  val q=p.copy(tracks=p.tracks.map{if(it.id=="a")it.copy(name="Voice")else it});assertEquals("Track 3",MultitrackImport.nextDefaultName(q))
  assertTrue(MultitrackImport.isDefaultName("Track 12"));assertFalse(MultitrackImport.isDefaultName("Track one"));assertFalse(MultitrackImport.isDefaultName("My Track 1"))}
 @Test fun renameValidatesAndKeepsOthers(){val p=base();val r=MultitrackImport.rename(p,"t0","  Voice  ");assertEquals("Voice",r.tracks[0].name)
  try{MultitrackImport.rename(p,"t0","  ");fail()}catch(_:IllegalArgumentException){};try{MultitrackImport.rename(p,"zz","a");fail()}catch(_:IllegalArgumentException){}}
 @Test fun defaultNamedTrackTakesFirstClipNameUserNameKept(){val p=base();assertEquals("Intro",MultitrackImport.applyFirstClipName(p,"t0","Intro").tracks[0].name)
  val named=MultitrackImport.rename(p,"t0","Mine");assertEquals("Mine",MultitrackImport.applyFirstClipName(named,"t0","Intro").tracks[0].name)}
 @Test fun ownTracksKeepsOneTrackPerFile(){val b=base();val a=withPicked(b,listOf("A","B","C"));val r=MultitrackImport.arrange(b,a,MultitrackImport.Mode.OWN_TRACKS,null);assertEquals(a,r);assertEquals(4,r.tracks.size)}
 @Test fun oneAfterAnotherAppendsOnTargetTrack(){val b=base();val a=withPicked(b,listOf("A","B","C"));val r=MultitrackImport.arrange(b,a,MultitrackImport.Mode.ONE_AFTER_ANOTHER,"t0")
  assertEquals(listOf("t0"),r.tracks.map{it.id});val c=r.tracks[0].clips;assertEquals(listOf("c0","cn0","cn1","cn2"),c.map{it.id})
  assertEquals(500L,c[1].position);assertEquals(700L,c[2].position);assertEquals(901L,c[3].position);assertEquals("Track 1",r.tracks[0].name)}
 @Test fun emptyTargetTakesFirstFileNameAndStartsAtZero(){val b=MultitrackImport.addEmptyTrack(MultitrackProject("p",48000,emptyList(),emptyList()),"e");val a=withPicked(b,listOf("A","B"))
  val r=MultitrackImport.arrange(b,a,MultitrackImport.Mode.ONE_AFTER_ANOTHER,"e");assertEquals("A",r.tracks.single().name);assertEquals(listOf(0L,200L),r.tracks.single().clips.map{it.position})}
 @Test fun userNamedEmptyTargetKeepsItsName(){var b=MultitrackImport.addEmptyTrack(MultitrackProject("p",48000,emptyList(),emptyList()),"e");b=MultitrackImport.rename(b,"e","Mine");val a=withPicked(b,listOf("A"))
  assertEquals("Mine",MultitrackImport.arrange(b,a,MultitrackImport.Mode.ONE_AFTER_ANOTHER,"e").tracks.single().name)}
 @Test fun refusals(){val b=base();try{MultitrackImport.arrange(b,b,MultitrackImport.Mode.OWN_TRACKS,null);fail()}catch(_:IllegalArgumentException){}
  try{MultitrackImport.arrange(b,withPicked(b,listOf("A")),MultitrackImport.Mode.ONE_AFTER_ANOTHER,null);fail()}catch(_:IllegalArgumentException){}
  try{MultitrackImport.arrange(b,withPicked(b,listOf("A")),MultitrackImport.Mode.ONE_AFTER_ANOTHER,"nope");fail()}catch(_:IllegalArgumentException){}}
 @Test fun rippleDefaultsToAllAndSurvivesSave(){val p=base();assertEquals(MultitrackEdits.Ripple.ALL,p.ripple)
  for(r in MultitrackEdits.Ripple.values()){val q=p.copy(ripple=r);assertEquals(r,MultitrackProjectFile.decode(MultitrackProjectFile.encode(q).inputStream()).ripple)}}
 @Test fun deleteClipClosesTheGapWithRippleAllAndKeepsItWithOff(){
  val p=MultitrackProject("p",48000,listOf(src("s0")),listOf(MultitrackProject.Track("a","A",listOf(clip("c1","s0",100,0),clip("c2","s0",100,100),clip("c3","s0",100,200))),MultitrackProject.Track("b","B",listOf(clip("c4","s0",100,300)))))
  val all=MultitrackEdits.remove(p,"c1",MultitrackEdits.Ripple.ALL);assertEquals(listOf(0L,100L),all.tracks[0].clips.map{it.position});assertEquals(200L,all.tracks[1].clips[0].position)
  val track=MultitrackEdits.remove(p,"c1",MultitrackEdits.Ripple.TRACK);assertEquals(listOf(0L,100L),track.tracks[0].clips.map{it.position});assertEquals(300L,track.tracks[1].clips[0].position)
  val off=MultitrackEdits.remove(p,"c1",MultitrackEdits.Ripple.OFF);assertEquals(listOf(100L,200L),off.tracks[0].clips.map{it.position})}
 @Test fun masterChainChangesTheWholeMixInPreviewPath(){
  val root=java.nio.file.Files.createTempDirectory("masterfx").toFile()
  try{val source=File(root,"source.wav");java.io.RandomAccessFile(source,"rw").use{o->o.write(ByteArray(44));repeat(16){o.writeInt(Integer.reverseBytes(.25f.toBits()));o.writeInt(Integer.reverseBytes(-.5f.toBits()))};WavIO.header(o,128,48000,2,32)}
   val init=MultitrackProject("p",48000,listOf(MultitrackProject.Source("s",source.absolutePath,16,48000,2)),listOf(MultitrackProject.Track("a","A",listOf(clip("c1","s",16,0))),MultitrackProject.Track("b","B",listOf(clip("c2","s",16,0)))))
   val pinned=MultitrackSources.relink(init,"s",source.absolutePath,MultitrackSources.localWav)
   val plain=File(root,"plain.wav");MultitrackWavRender.render(pinned,plain)
   val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN));val half=chain.replace(chain.items.single().copy(gainDb=-6.020599913279624))
   val out=File(root,"out.wav");MultitrackEffectsRender.renderIn(null,root,pinned.copy(effects=MultitrackEffects(master=half)),out,MultitrackSourceAccess.local)
   fun floats(f:File):FloatArray{val i=WavIO.read(f);val b=java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN);return FloatArray((i.dataSize/4).toInt()){b.getFloat(i.dataOffset.toInt()+it*4)}}
   val a=floats(plain);val h=floats(out);assertEquals(a.size,h.size);assertTrue(a.any{it!=0f})
   for(i in a.indices)assertEquals(a[i]*0.5f,h[i],1e-6f)
   // Both tracks sum to twice one track, and the master halves the sum, so one track level comes out.
   assertEquals(.25f,h[0],1e-6f)
  }finally{root.deleteRecursively()}
 }
}
