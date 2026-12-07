package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.util.UUID

/** Immutable audition files outlive the render draft. Caller owns the returned directory.
 * Timeline alignment is carried from known tool semantics, never inferred from equal lengths. */
internal object OrderedEffectsAudition {
 data class PairFiles(val label:String,val input:File,val result:File,val aligned:Boolean)
 data class Snapshot(val directory:File,val pairs:List<PairFiles>,val source:DraftJournal.Identity,val rendered:DraftJournal.Identity,val reports:List<String> = emptyList()){
  fun verify(cancelled:()->Boolean={false}){
   check(DraftJournal.identity(File(source.path),cancelled)==source){"Original changed since preview; render a new preview"}
   check(DraftJournal.identity(pairs.first().result,cancelled)==rendered){"Preview changed; render a new preview"}
  }
  /** Save exactly the auditioned whole-list output, never a fresh render with possibly changed input. */
  fun saveAs(destination:File,cancelled:()->Boolean={false}){
   verify(cancelled)
   VerifiedAudioCopy.save(pairs.first().result,rendered,destination,directory,cancelled)
  }
 }
 fun render(context:Context?,input:File,root:File,effects:OrderedAudioEffects,cancelled:()->Boolean={false}):Snapshot {
  return renderWithProgress(context,input,root,effects,{},cancelled)
 }
 fun renderWithProgress(context:Context?,input:File,root:File,effects:OrderedAudioEffects,progress:(String)->Unit,cancelled:()->Boolean={false},regionalCache:AudioRegionalGainCache?=null):Snapshot {
  val sourceIdentity=DraftJournal.identity(input,cancelled)
  val directory=File(root,"audition_"+UUID.randomUUID());check(directory.mkdirs())
  try {
   val reports=mutableListOf<String>()
   return OrderedEffectsRender.renderWithProgress(context,input,root,effects,{message->if(message.startsWith("Multiband maximum gain reduction:"))reports.add(message);progress(message)},cancelled,regionalCache).use{draft->
    progress("Preparing verified full-quality audition copies. This may take time.")
    val copies=mutableMapOf<String,File>()
    fun copy(file:File):File=copies.getOrPut(file.absolutePath){
     val next=File(directory,UUID.randomUUID().toString()+".wav")
     VerifiedAudioCopy.save(file,DraftJournal.identity(file,cancelled),next,cancelled=cancelled);next
    }
    var previous=draft.wholePair().first
    // A filter that was skipped for a reason must not be labelled as bypassed: the two mean different things.
    val sourceInfo=WavIO.read(input)
    val notRun=ConversionPlan.plan(effects,sourceInfo.sampleRate,sourceInfo.channels).skipped.associateBy{it.itemId}
    val stages=effects.items.mapIndexed{index,item->
     val pair=draft.stagePair(index+1);val before=pair?.first ?: previous;val after=pair?.second ?: before
     previous=after
     val why=when{ pair!=null->""; notRun[item.id]!=null->" (not run: "+notRun.getValue(item.id).skippedBecause+")"; else->" (bypassed)" }
     PairFiles("${index+1}. ${item.kind.label}"+why,copy(before),copy(after),pair==null || OrderedEffectsCompatibility.preservesTimeline(item))
    }
    val all=draft.wholePair()
    val whole=PairFiles("Whole filter list",copy(all.first),copy(all.second),effects.bypass || effects.items.all{OrderedEffectsCompatibility.preservesTimeline(it)})
    // Saving a draft revalidates the original; do so before publishing the audition snapshots.
    val checked=File(directory,"checked.wav");draft.saveAs(checked,cancelled);check(checked.delete())
    check(DraftJournal.identity(input,cancelled)==sourceIdentity){"Original changed during preview"}
    Snapshot(directory,listOf(whole)+stages,sourceIdentity,DraftJournal.identity(whole.result,cancelled),reports.toList())
   }
  }catch(t:Throwable){ResourceCleanup.afterFailure(t,{DraftWorkspace.remove(directory)});throw t}
 }
 fun difference(pair:PairFiles,output:File,cancelled:()->Boolean={false}){
  require(pair.aligned){"Time-changing effect requires separate input and result timelines"}
  val info=WavIO.read(pair.input)
  ResidualPreview.render(pair.input,pair.result,output,ResidualPreview.Alignment(info.sampleRate,info.channels,info.dataSize/info.frameSize),cancelled)
 }
}
