package com.fathi.voicerecorder

import java.util.UUID

/** Explicit source attachment, no copy or conversion. Identity and format come from the opener. */
internal object MultitrackAddSource {
 fun add(project:MultitrackProject?,reference:String,name:String,resolver:MultitrackSources.Resolver,cancelled:()->Boolean={false}):MultitrackProject {
  require(reference.startsWith('/') || reference.startsWith("content://"))
  if(cancelled())throw java.util.concurrent.CancellationException("Source attachment cancelled")
  val observed=resolver.inspect(reference,cancelled)
  if(cancelled())throw java.util.concurrent.CancellationException("Source attachment cancelled")
  val base=project ?: MultitrackProject("Untitled project",observed.rate,emptyList(),emptyList())
  require(observed.rate==base.rate) {"Source rate differs from the project. No automatic resampling."}
  val label=name.filter{it.code>=32}.take(1024).ifBlank{"Audio source"}
  fun id(prefix:String)=prefix+UUID.randomUUID().toString().replace("-","")
  val source=MultitrackProject.Source(id("s"),reference,observed.frames,observed.rate,observed.channels,observed.identity)
  val clip=MultitrackProject.Clip(id("c"),source.id,0,source.frames,0)
  val track=MultitrackProject.Track(id("t"),label,listOf(clip))
  if(cancelled())throw java.util.concurrent.CancellationException("Source attachment cancelled")
  return base.copy(sources=base.sources+source,tracks=base.tracks+track)
 }
}
