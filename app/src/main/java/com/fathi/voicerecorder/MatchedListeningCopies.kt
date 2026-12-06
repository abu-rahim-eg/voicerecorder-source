package com.fathi.voicerecorder

import java.io.File
import java.util.UUID

/** Attenuation-only whole-file RMS A/B copies. Never changes accepted/exported audio. */
internal object MatchedListeningCopies {
 data class Result(val input:File,val result:File,val inputGain:Float,val resultGain:Float)
 fun render(pair:OrderedEffectsAudition.PairFiles,root:File,cancelled:()->Boolean={false}):Result {
  val a=DraftJournal.identity(pair.input,cancelled);val b=DraftJournal.identity(pair.result,cancelled)
  val ai=WavIO.read(pair.input);val bi=WavIO.read(pair.result)
  require(ai.sampleRate==bi.sampleRate && ai.channels==bi.channels){"A/B rate/channels differ; no listening conversion is hidden"}
  val x=WavAnalysis.measure(pair.input,cancelled);val y=WavAnalysis.measure(pair.result,cancelled)
  require(x.frames>0 && y.frames>0)
  require(x.channels.any{it.rms>0} && y.channels.any{it.rms>0}){"Cannot RMS-match silence; use raw listening"}
  val gains=ListeningLevelMatch.gains(x,y)
  val first=File(root,"listen_a_"+UUID.randomUUID()+".wav");val second=File(root,"listen_b_"+UUID.randomUUID()+".wav")
  val af=File(root,"listen_af_"+UUID.randomUUID()+".wav");val bf=File(root,"listen_bf_"+UUID.randomUUID()+".wav")
  try{
   EqWavRender.render(pair.input,af,EqSnapshot.capture(EqEngine()),cancelled);EqWavRender.render(pair.result,bf,EqSnapshot.capture(EqEngine()),cancelled)
   LevelWavRender.render(af,first,gains.first.toDouble(),cancelled);LevelWavRender.render(bf,second,gains.second.toDouble(),cancelled)
   check(DraftJournal.identity(pair.input,cancelled)==a && DraftJournal.identity(pair.result,cancelled)==b){"A/B source changed"}
   return Result(first,second,gains.first,gains.second)
  }catch(t:Throwable){ResourceCleanup.afterFailure(t,{first.delete()},{second.delete()});throw t}finally{af.delete();bf.delete()}
 }
}
