package com.fathi.voicerecorder

import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.CancellationException

/** Read-only inspection. No automatic relink, staging, download, permission grant or copying. */
internal object MultitrackSources {
 data class Observed(val identity:MultitrackProject.ContentIdentity,val frames:Long,val rate:Int,val channels:Int)
 fun interface Resolver {fun inspect(reference:String,cancelled:()->Boolean):Observed}
 enum class Status { READY, UNPINNED, MISSING, CHANGED, FORMAT_MISMATCH, UNAVAILABLE }
 data class Inspection(val sourceId:String,val status:Status,val observed:Observed?=null)
 fun inspect(project:MultitrackProject,resolver:Resolver,cancelled:()->Boolean={false}):List<Inspection> {
  project.validate()
  return project.sources.map {source->
   if(cancelled())throw CancellationException("Project source inspection cancelled")
   try {
    val actual=resolver.inspect(source.reference,cancelled)
    if(cancelled())throw CancellationException("Project source inspection cancelled")
    require(actual.frames>0 && actual.rate in 8000..192000 && actual.channels in 1..2)
    val status=when {
     actual.frames!=source.frames || actual.rate!=source.rate || actual.channels!=source.channels -> Status.FORMAT_MISMATCH
     source.identity==null -> Status.UNPINNED
     source.identity!=actual.identity -> Status.CHANGED
     else -> Status.READY
    }
    Inspection(source.id,status,actual)
   } catch(e:CancellationException) {throw e}
   catch(_:FileNotFoundException) {Inspection(source.id,Status.MISSING)}
   catch(_:Exception) {Inspection(source.id,Status.UNAVAILABLE)}
  }
 }
 /** The name to speak for a reference: the file name, never an internal id. */
 fun nameOf(reference:String):String{
  val tail=reference.substringAfterLast('/').substringAfterLast(':')
  return tail.ifBlank{reference}
 }
 /** What differs, in words, when a chosen file cannot stand in for the original. Null when it can. */
 fun mismatch(expectedFrames:Long,expectedRate:Int,expectedChannels:Int,actual:Observed):String?=when{
  actual.rate!=expectedRate->"its sample rate is "+SettingsNormalization.rateText(actual.rate)+" and this project needs "+SettingsNormalization.rateText(expectedRate)
  actual.channels!=expectedChannels->"it has "+actual.channels+" channel"+(if(actual.channels==1)" and this project needs "+expectedChannels else "s and this project needs "+expectedChannels)
  actual.frames!=expectedFrames->"it is a different length and the timeline needs the original length exactly"
  else->null
 }
 /** One message for every source that is not ready, with the count and the file names. */
 /** The status said in words, so the raw enum name never reaches the user. */
 fun spoken(status:Status):String=when(status){
  Status.READY->"ready"
  Status.UNPINNED->"not yet verified"
  Status.MISSING->"missing"
  Status.CHANGED->"changed since it was added"
  Status.FORMAT_MISMATCH->"different rate, channels or length"
  Status.UNAVAILABLE->"cannot be opened"
 }
 fun summary(project:MultitrackProject,inspections:List<Inspection>):String?{
  val notReady=inspections.filter{it.status!=Status.READY}
  if(notReady.isEmpty())return null
  val names=notReady.map{n->nameOf(project.sources.firstOrNull{it.id==n.sourceId}?.reference ?: n.sourceId)}
  return notReady.size.toString()+" source"+(if(notReady.size==1)" is" else "s are")+" not ready: "+names.joinToString(", ")+". Choose each one again. Nothing was deleted or changed."
 }
 /** Explicit baseline capture/relink operation. Caller must preview and approve changed references. */
 fun relink(project:MultitrackProject,sourceId:String,reference:String,resolver:Resolver,cancelled:()->Boolean={false}):MultitrackProject {
  val source=project.sources.single{it.id==sourceId}
  // Validate the new reference before handing it to any provider.
  project.copy(sources=project.sources.map{if(it.id==sourceId)it.copy(reference=reference)else it})
  if(cancelled())throw CancellationException("Project source relink cancelled")
  val actual=resolver.inspect(reference,cancelled)
  mismatch(source.frames,source.rate,source.channels,actual)?.let{throw IllegalArgumentException("That file cannot stand in for "+nameOf(source.reference)+": "+it+". Choose another file.")}
  if(cancelled())throw CancellationException("Project source relink cancelled")
  return project.copy(sources=project.sources.map{if(it.id==sourceId)it.copy(reference=reference,identity=actual.identity)else it})
 }
 /** Local WAV adapter only. Provider-native references use MultitrackSourceAccess.documents. */
 val localWav=Resolver {reference,cancelled->
  require(reference.startsWith('/')) {"Provider reference requires a document resolver"}
  val file=File(reference);if(!file.exists())throw FileNotFoundException(reference)
  val before=DraftJournal.identity(file,cancelled);val info=WavIO.read(file)
  check(DraftJournal.identity(file,cancelled)==before) {"Source changed during project inspection"}
  Observed(MultitrackProject.ContentIdentity(before.length,before.sha256),info.dataSize/info.frameSize,info.sampleRate,info.channels)
 }
}
