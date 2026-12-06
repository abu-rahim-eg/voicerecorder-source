package com.fathi.voicerecorder

/** Two-stage read-only relink. Approval binds the exact proposed reference and observed content. */
internal object MultitrackRelink {
 data class Proposal(val original:MultitrackProject,val sourceId:String,val reference:String,val observed:MultitrackSources.Observed)
 fun prepare(project:MultitrackProject,sourceId:String,reference:String,resolver:MultitrackSources.Resolver,cancelled:()->Boolean={false}):Proposal {
  val revised=MultitrackSources.relink(project,sourceId,reference,resolver,cancelled)
  val source=revised.sources.single{it.id==sourceId}
  return Proposal(project,sourceId,reference,MultitrackSources.Observed(requireNotNull(source.identity),source.frames,source.rate,source.channels))
 }
 fun commit(current:MultitrackProject,proposal:Proposal,resolver:MultitrackSources.Resolver,cancelled:()->Boolean={false}):MultitrackProject {
  require(current==proposal.original) {"Project changed since relink preview. Inspect again."}
  val revised=MultitrackSources.relink(current,proposal.sourceId,proposal.reference,resolver,cancelled)
  val s=revised.sources.single{it.id==proposal.sourceId}
  check(MultitrackSources.Observed(requireNotNull(s.identity),s.frames,s.rate,s.channels)==proposal.observed) {"Selected source changed since relink preview. Inspect again."}
  return revised
 }
}
