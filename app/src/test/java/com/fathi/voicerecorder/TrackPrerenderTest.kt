package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TrackPrerenderTest {
 private fun src(id:String)=MultitrackProject.Source(id,"/$id.wav",10000,48000,1,MultitrackProject.ContentIdentity(100,"a".repeat(64)))
 private fun tr(id:String)=MultitrackProject.Track(id,"T"+id,listOf(MultitrackProject.Clip("c"+id,"s"+id,0,5000,0)),gainDb=-6.0,pan=0.5)
 private fun heavy()=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.DEEPFILTER))
 private fun light()=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN))
 private fun project(a:OrderedAudioEffects,b:OrderedAudioEffects)=MultitrackProject("P",48000,listOf(src("sa"),src("sb")),listOf(tr("a"),tr("b")).let{l->
  listOf(l[0].copy(clips=listOf(MultitrackProject.Clip("ca","sa",0,5000,0))),l[1].copy(clips=listOf(MultitrackProject.Clip("cb","sb",0,5000,0))))},0.0,effects=MultitrackEffects(tracks=mapOf("a" to a,"b" to b)))
 private fun wav(frames:Int,file:File){
  RandomAccessFile(file,"rw").use{o->o.write(ByteArray(44));val bb=ByteBuffer.allocate(frames*8).order(ByteOrder.LITTLE_ENDIAN);for(i in 0 until frames*2)bb.putFloat(0.1f);o.write(bb.array());WavIO.header(o,frames*8L,48000,2,32)}
 }
 private fun dir()=java.nio.file.Files.createTempDirectory("pre").toFile()
 @Test fun onlyHeavyAudibleTracksNeedPrerender(){
  val p=project(heavy(),light())
  assertTrue(TrackPrerender.needs(p,p.tracks[0]));assertFalse(TrackPrerender.needs(p,p.tracks[1]))
  assertTrue(TrackPrerender.anyNeeds(p))
  assertFalse(TrackPrerender.anyNeeds(project(light(),light())))
  assertFalse(TrackPrerender.needs(p.copy(tracks=p.tracks.map{it.copy(muted=true)}),p.tracks[0]))
 }
 @Test fun masterHeavyIsNotLiveSupported(){
  assertTrue(TrackPrerender.liveSupported(MultitrackEffects(master=light())))
  assertFalse(TrackPrerender.liveSupported(MultitrackEffects(master=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE)))))
 }
 @Test fun prepareReplacesTrackAndCachesByKey(){
  val p=project(heavy(),light());val d=dir();var renders=0
  val render={_:MultitrackProject,f:File->renders++;wav(7000,f)}
  val out=TrackPrerender.prepare(p,d,render)
  val a=out.tracks.first{it.id=="a"}
  assertEquals("pre_a",a.clips.single().id)
  assertEquals(0.0,a.gainDb,0.0);assertEquals(0.0,a.pan,0.0)
  assertEquals(7000L,a.clips.single().frames);assertEquals(1,renders)
  assertTrue(out.effects.tracks.containsKey("b"));assertFalse(out.effects.tracks.containsKey("a"))
  assertTrue(LiveFilterChunks.chunkable(out.effects))
  TrackPrerender.prepare(p,d,render);assertEquals(1,renders)
  d.deleteRecursively()
 }
 @Test fun singleTrackHasOnlyItsOwnPartsAndNoMasterGain(){
  val p=project(heavy(),light()).copy(masterGainDb=-3.0)
  val s=TrackPrerender.single(p,p.tracks[0])
  assertEquals(1,s.tracks.size);assertEquals(0.0,s.masterGainDb,0.0);assertEquals(setOf("sa"),s.sources.map{it.id}.toSet())
  assertEquals(setOf("a"),s.effects.tracks.keys)
 }
 @Test fun cancelStopsPreparation(){
  val p=project(heavy(),light());val d=dir()
  assertThrows(java.util.concurrent.CancellationException::class.java){TrackPrerender.prepare(p,d,{_,f->wav(100,f)},{true})}
  d.deleteRecursively()
 }
 @Test fun trimRemovesOldestFirst(){
  val d=dir();val a=File(d,"a.wav");val b=File(d,"b.wav");a.writeBytes(ByteArray(600));b.writeBytes(ByteArray(600));a.setLastModified(1000);b.setLastModified(2000)
  TrackPrerender.trim(d,700);assertFalse(a.exists());assertTrue(b.exists());d.deleteRecursively()
 }
}
