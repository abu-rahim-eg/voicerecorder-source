package com.fathi.voicerecorder

import kotlin.math.*

/** Channel-linked digital RMS, used on raw input before either capture gate. */
internal object PcmRms {
 fun dbfs(data:ByteArray,count:Int,bits:Int,channels:Int):Double {
  require(bits in listOf(16,24,32) && channels in 1..2);val width=bits/8;val frame=width*channels
  require(count in 0..data.size && count%frame==0);if(count==0)return Double.NEGATIVE_INFINITY
  var loudest=0.0
  repeat(channels){c->var energy=0.0;for(o in c*width until count step frame){val x=when(bits){
   16->((data[o].toInt() and 255) or (data[o+1].toInt() shl 8)).toShort()/32768.0
   24->((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or (data[o+2].toInt() shl 16))/8388608.0
   else->Float.fromBits((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or ((data[o+2].toInt() and 255) shl 16) or (data[o+3].toInt() shl 24)).toDouble()}
   require(x.isFinite()) {"Non-finite raw capture PCM"};energy+=x*x};loudest=max(loudest,sqrt(energy/(count/frame)))}
  return if(loudest==0.0)Double.NEGATIVE_INFINITY else 20*log10(loudest)
 }
}

/** Source-stage automatic capture. No IO, preferences, or silence muting. The range alone
 * handles muting. Retention caps actual quiet frames per gap, without inventing padding.
 * Quiet time before the delay remains eligible; extra quiet time may be retained after the
 * controller auto-pauses, up to the independent retention budget. No pre-trigger roll. */
internal class AutomaticCaptureBuffer(settings:AutomaticCaptureControl.Settings,val rate:Int,val channels:Int,val bits:Int) {
 val control=AutomaticCaptureControl(settings,rate)
 private val frame=channels*(bits/8)
 private val pending=ByteArray(maxOf(1,rate/50)*frame)
 private val detector=ByteArray(pending.size)
 private var count=0;private var quietKept=0L;private var closed=false
 private val retention=rate.toLong()*settings.retainedSilenceSeconds
 data class Slice(val pcm:ByteArray,val transition:AutomaticCaptureControl.Transition,val raw:ByteArray=pcm)
 init {require(channels in 1..2 && bits in listOf(16,24,32));control.arm()}
 private fun evaluate(n:Int):Slice {
  val db=PcmRms.dbfs(detector,n,bits,channels);val before=control.state;val transition=control.observe(db,n/frame)
  val loud=db>=control.settings.thresholdDb
  val eligible=before==AutomaticCaptureControl.State.RECORDING || before==AutomaticCaptureControl.State.AUTO_PAUSED || transition==AutomaticCaptureControl.Transition.RESUME
  val frames=when { !eligible->0; loud->{quietKept=0;n/frame};else->minOf(n/frame.toLong(),(retention-quietKept).coerceAtLeast(0)).toInt().also{quietKept+=it}}
  return Slice(pending.copyOf(frames*frame),transition,detector.copyOf(frames*frame))
 }
 fun process(input:ByteArray,n:Int=input.size,raw:ByteArray=input):List<Slice> {
  check(!closed);require(n in 0..input.size && n<=raw.size && n%frame==0)
  val out=ArrayList<Slice>();var at=0
  while(at<n){val take=minOf(pending.size-count,n-at);input.copyInto(pending,count,at,at+take);raw.copyInto(detector,count,at,at+take);at+=take;count+=take
   if(count==pending.size){out.add(evaluate(count));count=0}}
  return out
 }
 /** Flush accepted partial audio before entering a manual pause, then require manual resume. */
 fun manualPause():List<Slice> {check(!closed);val tail=if(count>0)listOf(evaluate(count))else emptyList();count=0;quietKept=0;control.manualPause();return tail}
 fun manualResume(){check(!closed);count=0;quietKept=0;control.manualResume()}
 fun finish():List<Slice> {if(closed)return emptyList();val tail=if(count>0)listOf(evaluate(count))else emptyList();closed=true;count=0;control.disarm();return tail}
}
