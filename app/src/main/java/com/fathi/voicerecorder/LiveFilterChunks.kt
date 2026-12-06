package com.fathi.voicerecorder

import java.io.File
import java.security.MessageDigest

/** Pure helpers for chunked live filtering. A chunk is rendered from a time slice of the project, with a warm-up lead-in
 * so filter memory (compressors, gates, EQ tails) has settled before the first heard frame. */
internal object LiveFilterChunks {
 private val CHUNKABLE=setOf(OrderedAudioEffects.Kind.HUM,OrderedAudioEffects.Kind.CLICK,OrderedAudioEffects.Kind.EQ,OrderedAudioEffects.Kind.NOISE_GATE,
  OrderedAudioEffects.Kind.MULTIBAND,OrderedAudioEffects.Kind.COMPRESSOR,OrderedAudioEffects.Kind.SATURATION,OrderedAudioEffects.Kind.DEESSER,
  OrderedAudioEffects.Kind.LIMITER,OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.BALANCE,OrderedAudioEffects.Kind.PAN_RANGE)
 /** True when every active filter can be rendered piece by piece. Neural, length-changing and whole-file measuring
  * filters (Normalize, Match peak) are not chunkable here; they stay on the full render path (stage L5). */
 fun chunkable(e:MultitrackEffects):Boolean {
  fun ok(c:OrderedAudioEffects)=c.bypass || c.items.all{it.bypass || it.mix==0 || it.kind in CHUNKABLE}
  return ok(e.master) && e.tracks.values.all(::ok) && e.clips.values.all(::ok)
 }
 /** Slice [from,until) of the timeline as its own project that starts at frame 0, or null when the cut would pass through
  * a clip fade (the fade could not be kept exact). Clips keep their ids so filter lists stay attached. */
 fun slice(p:MultitrackProject,from:Long,until:Long):MultitrackProject? {
  require(from>=0 && until>from)
  val tracks=ArrayList<MultitrackProject.Track>()
  for(t in p.tracks){
   val clips=ArrayList<MultitrackProject.Clip>()
   for(c in t.clips){
    val start=c.position;val end=c.position+c.frames
    if(end<=from || start>=until)continue
    val cutLeft=maxOf(from,start);val cutRight=minOf(until,end)
    if(cutLeft>start && c.fadeInFrames>0 && cutLeft<start+c.fadeInFrames)return null
    if(cutRight<end && c.fadeOutFrames>0 && cutRight>end-c.fadeOutFrames)return null
    val fin=if(cutLeft>start)0L else c.fadeInFrames
    val fout=if(cutRight<end)0L else c.fadeOutFrames
    val frames=cutRight-cutLeft
    clips+=c.copy(sourceStart=c.sourceStart+(cutLeft-start),frames=frames,position=cutLeft-from,
     fadeInFrames=minOf(fin,frames),fadeOutFrames=minOf(fout,frames-minOf(fin,frames)))
   }
   tracks+=t.copy(clips=clips)
  }
  val kept=tracks.flatMap{it.clips}.map{it.id}.toSet()
  val live=tracks.filter{it.clips.isNotEmpty()}
  val ids=live.map{it.id}.toSet()
  if(kept.isEmpty())return null
  val used=live.flatMap{it.clips}.map{it.sourceId}.toSet()
  return p.copy(sources=p.sources.filter{it.id in used},tracks=live,
   eq=p.eq.copy(clips=p.eq.clips.filterKeys{it in kept},tracks=p.eq.tracks.filterKeys{it in ids}),
   effects=p.effects.copy(clips=p.effects.clips.filterKeys{it in kept},tracks=p.effects.tracks.filterKeys{it in ids}))
 }
 /** Widen [from,until) so no clip fade is cut: a clip whose fade-in or fade-out region is cut is taken whole. */
 fun widen(p:MultitrackProject,from:Long,until:Long):Pair<Long,Long> {
  var f=from;var u=until
  repeat(4){
   var changed=false
   for(c in p.tracks.flatMap{it.clips}){
    val start=c.position;val end=start+c.frames
    if(end<=f || start>=u)continue
    if(start<f && c.fadeInFrames>0 && f<start+c.fadeInFrames){f=start;changed=true}
    if(end>u && c.fadeOutFrames>0 && u>end-c.fadeOutFrames){u=end;changed=true}
   }
   if(!changed)return f to u
  }
  return f to u
 }
 /** Stable cache key: everything that changes the heard result is inside the slice description (sources with pinned
  * identity, filter chains, levels, fades) plus the chunk position and warm-up length. */
 fun key(slice:MultitrackProject,chunkIndex:Long,warmFrames:Long):String {
  val d=MessageDigest.getInstance("SHA-256").digest((slice.toString()+"|"+chunkIndex+"|"+warmFrames).toByteArray())
  return d.joinToString(""){"%02x".format(it)}
 }
 fun chunkStart(index:Long,chunkFrames:Long)=index*chunkFrames
 fun chunkIndex(frame:Long,chunkFrames:Long)=frame/chunkFrames
}

/** Rendered-chunk cache. Memory part is a byte-limited LRU; the disk part is a byte-limited LRU of float files. */
internal class ChunkCache(private val dir:File,ramBytes:Long,private val diskBytes:Long) {
 private val ramLimit=ramBytes
 private val ram=object:LinkedHashMap<String,FloatArray>(16,0.75f,true){}
 private var ramUsed=0L
 init {dir.mkdirs()}
 @Synchronized fun get(key:String):FloatArray? {
  ram[key]?.let{return it}
  val f=File(dir,key+".f32");if(!f.isFile)return null
  return try{
   val bytes=f.readBytes();val buf=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
   val a=FloatArray(buf.remaining());buf.get(a);f.setLastModified(System.currentTimeMillis());putRam(key,a);a
  }catch(e:java.io.IOException){null}
 }
 @Synchronized fun put(key:String,data:FloatArray){
  putRam(key,data)
  val f=File(dir,key+".f32");val tmp=File(dir,key+".tmp")
  val bb=java.nio.ByteBuffer.allocate(data.size*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);bb.asFloatBuffer().put(data)
  tmp.writeBytes(bb.array());if(!tmp.renameTo(f))tmp.delete()
  trimDisk()
 }
 private fun putRam(key:String,data:FloatArray){
  ram.remove(key)?.let{ramUsed-=it.size*4L}
  ram[key]=data;ramUsed+=data.size*4L
  val it=ram.entries.iterator()
  while(ramUsed>ramLimit && it.hasNext()){val e=it.next();if(e.key==key && ram.size==1)break;if(e.key==key)continue;ramUsed-=e.value.size*4L;it.remove()}
 }
 private fun trimDisk(){
  val files=dir.listFiles{f->f.name.endsWith(".f32")}?.sortedBy{it.lastModified()}?.toMutableList() ?: return
  var total=files.sumOf{it.length()}
  while(total>diskBytes && files.size>1){val f=files.removeAt(0);total-=f.length();f.delete()}
 }
 @Synchronized fun ramBytesUsed()=ramUsed
 @Synchronized fun clear(){ram.clear();ramUsed=0;dir.listFiles()?.forEach{it.delete()}}
}
