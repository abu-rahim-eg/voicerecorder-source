package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.CancellationException

/** Disk-backed offline adapter: clip processing, track processing, then master processing.
 * Clip time edits change that clip's rendered duration, never silently move other clip starts.
 * Track time edits change its rendered timeline; no implicit cross-track synchronization.
 * All source pins are checked again before a separate output can be published. */
internal object MultitrackEffectsRender {
 fun auditionEq(context:Context?,cache:File,p:MultitrackProject,target:Target,eq:EqSnapshot,opener:MultitrackSourceAccess.Opener,cancelled:()->Boolean={false}):OrderedEffectsAudition.Snapshot {
  val plan=when(target.kind){"clip"->p.eq.copy(clips=p.eq.clips-requireNotNull(target.id));"track"->p.eq.copy(tracks=p.eq.tracks-requireNotNull(target.id));else->p.eq.copy(master=null)}
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.EQ)).let{it.replace(it.items.single().copy(eq=eq))}
  // Legacy master EQ precedes master output gain. Inspect before that downstream gain.
  val prepared=p.copy(eq=plan,masterGainDb=if(target.kind=="master")0.0 else p.masterGainDb)
  return audition(context,cache,prepared,target,chain,opener,cancelled)
 }
 data class Target(val kind:String,val id:String?=null){init{require(kind in setOf("clip","track","master"));require(kind=="master" || id!=null)}}
 /** Capture the exact immediate target input after upstream effects/EQ, not an isolated approximation. */
 fun audition(context:Context?,cache:File,p:MultitrackProject,target:Target,chain:OrderedAudioEffects,opener:MultitrackSourceAccess.Opener,cancelled:()->Boolean={false}):OrderedEffectsAudition.Snapshot {
  val effects=when(target.kind){"clip"->p.effects.copy(clips=p.effects.clips+(requireNotNull(target.id) to chain));"track"->p.effects.copy(tracks=p.effects.tracks+(requireNotNull(target.id) to chain));else->p.effects.copy(master=chain)}
  val output=File(cache,"audition_mix_"+UUID.randomUUID()+".wav");var captured:OrderedEffectsAudition.Snapshot?=null
  try{
   renderIn(context,cache,p.copy(effects=effects),output,opener,cancelled){where,input,list->
    if(where==target){check(captured==null);captured=OrderedEffectsAudition.render(context,input,cache,list,cancelled)}
   }
   return requireNotNull(captured){"Target is muted or has no audible clips. Unmute it to audition its actual processing input."}
  }catch(t:Throwable){captured?.let{ResourceCleanup.afterFailure(t,{DraftWorkspace.remove(it.directory)})};throw t}finally{output.delete()}
 }

 /** startFrame and endFrame are the start and end of the mix he set in the bar: the rendered file begins at the start and ends
  * at the end. endFrame below zero renders the whole project. Auditions and previews call this without them. */
 fun render(context:Context,p:MultitrackProject,output:File,opener:MultitrackSourceAccess.Opener,
            startFrame:Long=0L,endFrame:Long=-1L,cancelled:()->Boolean={false}):MultitrackWavRender.Report {
  return renderIn(context,context.cacheDir,p,output,opener,cancelled,startFrame,endFrame)
 }
  /** Every filter list in the project with the conversion it needs, in the order the render meets them. */
  fun conversionPlans(p:MultitrackProject):List<ConversionPlan.Plan>{
   val out=ArrayList<ConversionPlan.Plan>()
   for(track in p.tracks){
    for(clip in track.clips)if(!clip.muted && track.id in p.audibleTrackIds()){
     val source=p.sources.firstOrNull{it.id==clip.sourceId} ?: continue
     out+=ConversionPlan.plan(p.effects.clips[clip.id] ?: OrderedAudioEffects(),p.rate,source.channels)
    }
    if(track.id in p.audibleTrackIds())out+=ConversionPlan.plan(p.effects.tracks[track.id] ?: OrderedAudioEffects(),p.rate,2)
   }
   out+=ConversionPlan.plan(p.effects.master,p.rate,2)
   return out
  }
 internal fun renderIn(context:Context?,cache:File,p:MultitrackProject,output:File,opener:MultitrackSourceAccess.Opener,cancelled:()->Boolean={false},
                       startFrame:Long=0L,endFrame:Long=-1L,observe:((Target,File,OrderedAudioEffects)->Unit)?=null):MultitrackWavRender.Report {
  val region=MixRegion.of(p.durationFrames,startFrame,endFrame)
  val from=region?.first ?: 0L;val to=region?.second ?: 0L
  if(p.effects.isEmpty && observe==null)return MultitrackWavRender.renderWithSources(p,output,opener,cancelled=cancelled,startFrame=from,endFrame=to)
  // Each stage converts to the rate it needs and comes back, exactly as the file window does. Only a filter that
  // cannot run even after that stops the render, and it is named with its reason.
  val cannotRun=mutableListOf<String>()
  fun plan(chain:OrderedAudioEffects,channels:Int){
   ConversionPlan.plan(chain,p.rate,channels).skipped.forEach{step->cannotRun.add(step.kind.label+" ("+step.skippedBecause+")")}
  }
  for(track in p.tracks){
   for(clip in track.clips)if(!clip.muted && track.id in p.audibleTrackIds())plan(p.effects.clips[clip.id] ?: OrderedAudioEffects(),p.sources.single{it.id==clip.sourceId}.channels)
   if(track.id in p.audibleTrackIds())plan(p.effects.tracks[track.id] ?: OrderedAudioEffects(),2)
  }
  plan(p.effects.master,2)
  require(cannotRun.isEmpty()){"This filter cannot run on this project and nothing was written: "+cannotRun.joinToString(", ")+". Remove it or change its settings."}
  fun checkSources(){check(MultitrackSources.inspect(p,MultitrackSourceAccess.resolver(opener),cancelled).all{it.status==MultitrackSources.Status.READY}){"Sources changed or are unavailable"}}
  checkSources();require(!output.exists() && !java.nio.file.Files.isSymbolicLink(output.toPath()))
  require(p.sources.none{it.reference.startsWith('/') && File(it.reference).canonicalFile==output.canonicalFile})
  val work=File(cache,"track_filters_"+UUID.randomUUID());check(work.mkdirs())
  fun newFile()=File(work,UUID.randomUUID().toString()+".wav")
  fun pin(file:File,id:String):MultitrackProject.Source {
   val info=WavIO.read(file);return MultitrackProject.Source(id,file.absolutePath,info.dataSize/info.frameSize,info.sampleRate,info.channels,DraftJournal.identity(file,cancelled).let{MultitrackProject.ContentIdentity(it.length,it.sha256)})
  }
  fun process(input:File,chain:OrderedAudioEffects,target:Target):File {
   observe?.invoke(target,input,chain)
   if(chain.items.isEmpty())return input
   val result=newFile();OrderedEffectsRender.render(context,input,work,chain,cancelled).use{it.saveAs(result,cancelled)};return result
  }
  try {
   val finalSources=mutableListOf<MultitrackProject.Source>();val finalTracks=mutableListOf<MultitrackProject.Track>()
   val audible=p.audibleTrackIds()
   for(track in p.tracks){
    if(cancelled())throw CancellationException("Track filters cancelled")
    if(track.id !in audible || track.clips.none{!it.muted})continue
    val sources=mutableListOf<MultitrackProject.Source>();val clips=mutableListOf<MultitrackProject.Clip>()
    for(clip in track.clips.filterNot{it.muted}){
     val source=p.sources.single{it.id==clip.sourceId};val segment=newFile()
     opener.open(source.reference).use{input->
      RandomAccessFile(segment,"rw").use{out->
       require(clip.frames<=(0xffffffffL-36)/(source.channels*4));out.write(ByteArray(44));var at=0L
       val bytes=ByteArray(2048*source.channels*4);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
       while(at<clip.frames){
        if(cancelled())throw CancellationException("Clip preparation cancelled")
        val count=minOf(2048L,clip.frames-at).toInt();val samples=input.read(clip.sourceStart+at,count)
        require(samples.size==count*source.channels && samples.all{it.isFinite()})
        samples.forEachIndexed{i,x->buffer.putFloat(i*4,x)};out.write(bytes,0,samples.size*4);at+=count
       }
       WavIO.header(out,clip.frames*source.channels*4,source.rate,source.channels,32);out.fd.sync()
      }
     }
     var file=segment
     p.eq.clips[clip.id]?.let{eq->val next=newFile();EqWavRender.render(file,next,eq,cancelled);file=next}
     val clipEffects=p.effects.clips[clip.id] ?: OrderedAudioEffects()
     file=process(file,clipEffects,Target("clip",clip.id))
     val prepared=pin(file,clip.id);sources+=prepared;val ratio=if(clip.frames>0)prepared.frames.toDouble()/clip.frames else 1.0
     /* A length-changing clip filter scales the fades with the clip, so a speed change keeps the same fade shape. */
     val fi=if(prepared.frames==clip.frames)clip.fadeInFrames else Math.min(prepared.frames,Math.round(clip.fadeInFrames*ratio))
     val fo=if(prepared.frames==clip.frames)clip.fadeOutFrames else Math.min(prepared.frames-fi,Math.round(clip.fadeOutFrames*ratio))
     clips+=clip.copy(sourceId=prepared.id,sourceStart=0,frames=prepared.frames,fadeInFrames=fi,fadeOutFrames=fo)
    }
    if(clips.isEmpty())continue
    val trackInput=newFile()
    val legacyEq=p.eq.tracks[track.id]
    // A muted one-frame tail preserves the original project extent, including muted tracks.
    // This is a render-only decision and never becomes saved user content.
    val tailId="tail"+UUID.randomUUID().toString().replace("-","")
    val tail=MultitrackProject.Clip(tailId,sources.first().id,0,1,p.durationFrames-1,muted=true)
    val trackProject=MultitrackProject(p.name,p.rate,sources,listOf(track.copy(clips=clips+tail,gainDb=0.0,pan=0.0,muted=false,solo=false)),eq=MultitrackEq(tracks=if(legacyEq==null)emptyMap()else mapOf(track.id to legacyEq)))
    MultitrackWavRender.render(trackProject,trackInput,cancelled=cancelled)
    val trackResult=process(trackInput,p.effects.tracks[track.id] ?: OrderedAudioEffects(),Target("track",track.id))
    val prepared=pin(trackResult,track.id);finalSources+=prepared
    finalTracks+=track.copy(clips=listOf(MultitrackProject.Clip(track.id,prepared.id,0,prepared.frames,0)),muted=false,solo=false)
   }
   if(finalTracks.isEmpty()){
    val silent=newFile();MultitrackWavRender.renderWithSources(p.copy(effects=MultitrackEffects(),masterGainDb=0.0,eq=MultitrackEq()),silent,opener,cancelled=cancelled)
    val source=pin(silent,"silent");finalSources+=source;finalTracks+=MultitrackProject.Track("silent","Silent",listOf(MultitrackProject.Clip("silent",source.id,0,source.frames,0)))
   }
   val masterInput=newFile();val prepared=MultitrackProject(p.name,p.rate,finalSources,finalTracks,p.masterGainDb,MultitrackEq(master=p.eq.master))
   // Only the final master mix is bounded: the per-track working copies keep the whole timeline so the master reads real positions.
   MultitrackWavRender.render(prepared,masterInput,cancelled=cancelled,startFrame=from,endFrame=to)
   val result=process(masterInput,p.effects.master,Target("master"));checkSources()
   val info=WavIO.read(result);val measurement=WavAnalysis.measure(result,cancelled)
   var overrange=0L
   RandomAccessFile(result,"r").use{input->input.seek(info.dataOffset);val bytes=ByteArray(8192);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);var left=info.dataSize
    while(left>0){if(cancelled())throw CancellationException("Master measurement cancelled");val n=minOf(left,bytes.size.toLong()).toInt();input.readFully(bytes,0,n);for(i in 0 until n/4)if(kotlin.math.abs(buffer.getFloat(i*4))>1f)overrange++;left-=n}
   }
   checkSources()
   TemporaryAudioFile.withFile(".filtered_master_",".wav.part",output.absoluteFile.parentFile){temp->
    // withFile reserves a file; checked copy requires an unused destination.
    check(temp.delete());VerifiedAudioCopy.save(result,DraftJournal.identity(result,cancelled),temp,cancelled=cancelled)
    checkSources();if(cancelled())throw CancellationException("Filtered master cancelled")
    java.nio.file.Files.move(temp.toPath(),output.toPath())
   }
   return MultitrackWavRender.Report(info.dataSize/info.frameSize,measurement.channels.maxOf{it.samplePeak},overrange)
  }finally{DraftWorkspace.remove(work)}
 }
}
