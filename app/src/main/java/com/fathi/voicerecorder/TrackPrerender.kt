package com.fathi.voicerecorder

import java.io.File
import java.security.MessageDigest

/** Live support for filters that cannot be rendered piece by piece (neural, Normalize, Match peak, length-changing).
 * Such a track is rendered once, alone, with its own filters, into a cached WAV. Live playback then mixes that WAV in
 * place of the track. Light filters on other tracks and the master stay on the chunked path. */
internal object TrackPrerender {
 /** Live can play unless the MASTER list has a filter that needs the whole mix. Those keep the render-then-play path. */
 fun liveSupported(e:MultitrackEffects)=LiveFilterChunks.chunkable(MultitrackEffects(master=e.master))

 private fun ownEffects(p:MultitrackProject,track:MultitrackProject.Track):MultitrackEffects {
  val ids=track.clips.map{it.id}.toSet()
  return MultitrackEffects(clips=p.effects.clips.filterKeys{it in ids},tracks=p.effects.tracks.filterKeys{it==track.id})
 }
 fun needs(p:MultitrackProject,track:MultitrackProject.Track):Boolean {
  if(track.id !in p.audibleTrackIds() || track.clips.all{it.muted})return false
  val own=ownEffects(p,track)
  return !own.isEmpty && !LiveFilterChunks.chunkable(own)
 }
 fun anyNeeds(p:MultitrackProject)=p.tracks.any{needs(p,it)}

 /** The track alone: its clips, EQ and filters; no master gain or master filters; audible by construction. */
 fun single(p:MultitrackProject,track:MultitrackProject.Track):MultitrackProject {
  val ids=track.clips.map{it.id}.toSet();val used=track.clips.map{it.sourceId}.toSet()
  return p.copy(sources=p.sources.filter{it.id in used},tracks=listOf(track.copy(muted=false,solo=false)),masterGainDb=0.0,
   eq=MultitrackEq(clips=p.eq.clips.filterKeys{it in ids},tracks=p.eq.tracks.filterKeys{it==track.id}),effects=ownEffects(p,track))
 }
 fun key(single:MultitrackProject):String=MessageDigest.getInstance("SHA-256").digest(single.toString().toByteArray()).joinToString(""){"%02x".format(it)}

 /** Replace the track by its prepared audio. Level and pan are already inside the prepared file. Mute and solo stay. */
 fun substitute(p:MultitrackProject,track:MultitrackProject.Track,source:MultitrackProject.Source):MultitrackProject {
  val ids=track.clips.map{it.id}.toSet()
  val clip=MultitrackProject.Clip("pre_"+track.id,source.id,0,source.frames,0)
  val replaced=track.copy(clips=listOf(clip),gainDb=0.0,pan=0.0)
  val usedElsewhere=p.tracks.filter{it.id!=track.id}.flatMap{it.clips}.map{it.sourceId}.toSet()
  return p.copy(sources=p.sources.filter{it.id in usedElsewhere}+source,tracks=p.tracks.map{if(it.id==track.id)replaced else it},
   eq=p.eq.copy(clips=p.eq.clips.filterKeys{it !in ids},tracks=p.eq.tracks-track.id),
   effects=p.effects.copy(clips=p.effects.clips.filterKeys{it !in ids},tracks=p.effects.tracks-track.id))
 }

 /** [render] writes the single-track project to the given new WAV file (32-bit float stereo). Cached by key. */
 fun prepare(p:MultitrackProject,cacheDir:File,render:(MultitrackProject,File)->Unit,cancelled:()->Boolean={false},onTrack:(String)->Unit={}):MultitrackProject {
  cacheDir.mkdirs();var out=p
  for(track in p.tracks){
   if(!needs(p,track))continue
   if(cancelled())throw java.util.concurrent.CancellationException("Preparing filters cancelled")
   onTrack(track.name)
   val one=single(p,track);val file=File(cacheDir,key(one)+".wav")
   if(!file.isFile){
    val tmp=File(cacheDir,key(one)+".part");tmp.delete();render(one,tmp)
    if(cancelled()){tmp.delete();throw java.util.concurrent.CancellationException("Preparing filters cancelled")}
    check(tmp.renameTo(file)){"Prepared track could not be stored"}
   }
   file.setLastModified(System.currentTimeMillis())
   val info=WavIO.read(file);val frames=info.dataSize/info.frameSize
   if(frames<=0){out=out.copy(tracks=out.tracks.filter{it.id!=track.id});continue}
   val id=DraftJournal.identity(file,cancelled)
   val source=MultitrackProject.Source("pre_src_"+track.id,file.absolutePath,frames,info.sampleRate,info.channels,MultitrackProject.ContentIdentity(id.length,id.sha256))
   out=substitute(out,track,source)
  }
  return out
 }
 fun trim(dir:File,maxBytes:Long,keep:Set<String> = emptySet()){
  val files=dir.listFiles{f->f.name.endsWith(".wav")}?.sortedBy{it.lastModified()}?.toMutableList() ?: return
  var total=files.sumOf{it.length()}
  while(total>maxBytes && files.isNotEmpty()){val f=files.removeAt(0);if(f.absolutePath in keep)continue;total-=f.length();f.delete()}
 }
}
