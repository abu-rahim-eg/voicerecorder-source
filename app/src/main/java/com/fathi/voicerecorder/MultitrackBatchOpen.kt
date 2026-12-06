package com.fathi.voicerecorder

import java.util.concurrent.CancellationException

/** All-or-nothing decision construction. No source copies or externally visible partial project. */
internal object MultitrackBatchOpen {
 data class Selection(val reference:String,val name:String)
 fun prepare(selections:List<Selection>,resolver:MultitrackSources.Resolver,cancelled:()->Boolean={false}):MultitrackProject {
  require(selections.isNotEmpty() && selections.size<=256){"Choose between 1 and 256 WAV files"}
  require(selections.map{it.reference}.distinct().size==selections.size){"The same file was selected more than once"}
  val checked=selections.map{selection->
   if(cancelled())throw CancellationException("Multitrack batch cancelled")
   require(selection.reference.startsWith('/') || selection.reference.startsWith("content://")){"Invalid source reference"}
   val observed=resolver.inspect(selection.reference,cancelled)
   if(cancelled())throw CancellationException("Multitrack batch cancelled")
   require(observed.frames>0 && observed.rate in 8000..192000 && observed.channels in 1..2){"Unsupported WAV format: "+selection.name}
   observed
  }
  require(checked.all{it.rate==checked.first().rate}){"All selected WAV files must have the same sample rate. No automatic resampling."}
  var project:MultitrackProject?=null
  for((index,selection) in selections.withIndex()){
   project=MultitrackAddSource.add(project,selection.reference,selection.name,MultitrackSources.Resolver{_,_->checked[index]},cancelled)
  }
  if(cancelled())throw CancellationException("Multitrack batch cancelled")
  return requireNotNull(project)
 }
}
