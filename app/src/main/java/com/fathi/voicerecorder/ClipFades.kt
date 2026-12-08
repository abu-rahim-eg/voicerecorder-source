package com.fathi.voicerecorder

import kotlin.math.*

/** Deterministic linked-channel envelope. No automatic gain, overlap or timeline movement. */
internal object ClipFades {
 enum class Curve{LINEAR,EQUAL_POWER}
 /** The curve said in words, so "equal power" never reaches the user as EQUAL_POWER or equal_power. */
 fun spoken(curve:Curve):String=when(curve){Curve.LINEAR->"linear";Curve.EQUAL_POWER->"equal power"}
 fun amplitude(clip:MultitrackProject.Clip,offset:Long):Double {
  require(offset in 0 until clip.frames)
  fun rise(value:Double)=if(clip.fadeCurve==Curve.LINEAR)value else sin(value*PI/2)
  var gain=1.0
  if(clip.fadeInFrames>0 && offset<clip.fadeInFrames)gain*=rise(if(clip.fadeInFrames==1L)0.0 else offset.toDouble()/(clip.fadeInFrames-1))
  if(clip.fadeOutFrames>0 && offset>=clip.frames-clip.fadeOutFrames)gain*=rise(if(clip.fadeOutFrames==1L)0.0 else (clip.frames-1-offset).toDouble()/(clip.fadeOutFrames-1))
  return gain
 }
 fun set(project:MultitrackProject,id:String,fadeIn:Long,fadeOut:Long,curve:Curve):MultitrackProject {
  require(project.tracks.any{t->t.clips.any{it.id==id}})
  return project.copy(tracks=project.tracks.map{t->t.copy(clips=t.clips.map{if(it.id==id)it.copy(fadeInFrames=fadeIn,fadeOutFrames=fadeOut,fadeCurve=curve)else it})})
 }
 fun crossfade(project:MultitrackProject,outgoing:String,incoming:String,curve:Curve):MultitrackProject {
  require(outgoing!=incoming)
  val track=project.tracks.singleOrNull{t->t.clips.any{it.id==outgoing} && t.clips.any{it.id==incoming}} ?: error("Choose two clips on the same track")
  val a=track.clips.single{it.id==outgoing};val b=track.clips.single{it.id==incoming}
  require(!a.muted && !b.muted){"Unmute both clips to create an audible crossfade"}
  val end=a.position+a.frames
  require(a.position<b.position && b.position<end && b.position+b.frames>=end){"Incoming clip must start inside outgoing clip and reach its end. Position clips explicitly first."}
  val overlap=end-b.position
  require(overlap>=2){"Crossfade needs at least 2 samples of overlap"}
  return set(set(project,a.id,a.fadeInFrames,overlap,curve),b.id,overlap,b.fadeOutFrames,curve)
 }
}
