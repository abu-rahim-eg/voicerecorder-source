package com.fathi.voicerecorder

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Live mix with track, clip and master filters, rendered chunk by chunk and cached. Chunks ahead of the playhead are
 * prepared in the background. When a chunk is not ready the reader either waits (and reports it) or, in unfiltered
 * mode, plays the unfiltered sound for that stretch (and reports it). */
internal class LiveFilteredMixer(
 private val project:MultitrackProject,private val cache:ChunkCache,private val chunkFrames:Long,private val warmFrames:Long,
 private val aheadChunks:Int,private val playUnfilteredWhileWaiting:Boolean,
 private val renderSlice:(MultitrackProject,Int)->FloatArray,
 private val unfiltered:(Long,Int)->FloatArray,
 private val onWaiting:()->Unit={},private val onReady:()->Unit={}):LiveMixEngine.Mixer,LiveMixEngine.Warmable,AutoCloseable {
 private val length=project.durationFrames
 private val locks=ConcurrentHashMap<String,Any>()
 private val worker=Executors.newSingleThreadExecutor{r->Thread(r,"live-filter-chunks").apply{isDaemon=true}}
 private var waiting=false
 @Volatile private var closed=false
 val chunkCount:Long get()=if(length==0L)0 else (length+chunkFrames-1)/chunkFrames

 private fun keyFor(index:Long):String? {
  val cs=index*chunkFrames;val ce=minOf(length,cs+chunkFrames)
  val (f,u)=LiveFilterChunks.widen(project,maxOf(0,cs-warmFrames),ce)
  val slice=LiveFilterChunks.slice(project,f,u) ?: return null
  return LiveFilterChunks.key(slice,index,warmFrames)
 }
 /** Rendered stereo frames of chunk [index], or silence for a stretch with no clips. */
 private fun make(index:Long):FloatArray {
  val cs=index*chunkFrames;val ce=minOf(length,cs+chunkFrames);val n=(ce-cs).toInt()
  val (f,u)=LiveFilterChunks.widen(project,maxOf(0,cs-warmFrames),ce)
  val slice=LiveFilterChunks.slice(project,f,u) ?: return FloatArray(n*2)
  val total=(u-f).toInt()
  val rendered=renderSlice(slice,total)
  require(rendered.size==total*2){"Chunk render returned the wrong length"}
  val skip=(cs-f).toInt()
  return rendered.copyOfRange(skip*2,(skip+n)*2)
 }
 private fun ensure(index:Long):FloatArray {
  val key=keyFor(index) ?: return FloatArray(((minOf(length,index*chunkFrames+chunkFrames)-index*chunkFrames).toInt())*2)
  cache.get(key)?.let{return it}
  val lock=locks.getOrPut(key){Any()}
  synchronized(lock){
   cache.get(key)?.let{return it}
   val data=make(index);cache.put(key,data);return data
  }
 }
 private fun ready(index:Long):Boolean{val k=keyFor(index) ?: return true;return cache.get(k)!=null}
 private fun prefetch(from:Long){
  for(i in from until minOf(chunkCount,from+aheadChunks)){
   if(closed)return
   if(!ready(i))worker.execute{if(!closed)try{ensure(i)}catch(e:Throwable){AppLog.error("Live filter chunk failed",e)}}
  }
 }
 override fun warm(frame:Long){if(length>0)prefetch((frame/chunkFrames).coerceAtMost(chunkCount-1))}
 override fun read(start:Long,count:Int):FloatArray {
  val out=FloatArray(count*2)
  var at=start;var written=0
  while(written<count){
   val idx=at/chunkFrames;val cs=idx*chunkFrames
   val take=minOf((count-written).toLong(),cs+chunkFrames-at).toInt()
   val offset=(at-cs).toInt()
   if(playUnfilteredWhileWaiting && !ready(idx)){
    if(!waiting){waiting=true;onWaiting()}
    prefetch(idx)
    System.arraycopy(unfiltered(at,take),0,out,written*2,take*2)
   } else {
    if(!ready(idx)){if(!waiting){waiting=true;onWaiting()}}
    val data=ensure(idx)
    System.arraycopy(data,offset*2,out,written*2,take*2)
   }
   at+=take;written+=take
  }
  if(waiting && !(playUnfilteredWhileWaiting && !ready(start/chunkFrames))){waiting=false;onReady()}
  prefetch(start/chunkFrames+1)
  return out
 }
 override fun close(){closed=true;worker.shutdownNow()}
}
