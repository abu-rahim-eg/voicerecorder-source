package com.fathi.voicerecorder

import kotlin.math.*

/** Independent implementation of the A2 capture contract, not the existing peak gate. */
object CaptureRange {
 data class Parameters(val enabled:Boolean=true,val lowerDb:Int=-60,val upperDb:Int=0,
                       val fadesEnabled:Boolean=false,val fadeInMs:Int=0,val fadeOutMs:Int=0) {
  fun validate(){require(lowerDb in -60..-1 && upperDb in -59..0 && lowerDb<upperDb);require(fadeInMs in 0..60000 && fadeOutMs in 0..60000)}
 }
 /** 20ms loudest-channel RMS decisions, linked channels, out-of-range time replaced with zeros.
  * Fade-out uses bounded lookahead. Stream end is not a range exit. Flush before manual pause.
  * In-range bytes with unity gain are retained exactly, including float PCM. */
 class Processor(val parameters:Parameters,val rate:Int,val channels:Int,val bits:Int) {
  private val width=bits/8;private val frame=width*channels
  private val windowFrames=maxOf(1,rate/50)
  private val pending=ByteArray(windowFrames*frame)
  private var filled=0;private var closed=false
  private val fadeIn=if(parameters.enabled && parameters.fadesEnabled)parameters.fadeInMs.toLong()*rate/1000 else 0L
  private val fadeOut=if(parameters.enabled && parameters.fadesEnabled)parameters.fadeOutMs.toLong()*rate/1000 else 0L
  private val ahead=((fadeOut+windowFrames-1)/windowFrames).toInt()
  private var run=0L
  private data class Window(val data:ByteArray,val accepted:Boolean)
  private val queue=java.util.ArrayDeque<Window>()
  init {parameters.validate();require(rate in 8000..192000 && channels in 1..2 && bits in listOf(16,24,32));require((ahead.toLong()+2)*pending.size<=64L*1024*1024) {"Range fade lookahead exceeds the 64 MiB safety limit at this quality"}}
  private fun sample(data:ByteArray,o:Int):Double=when(bits){
   16->((data[o].toInt() and 255) or (data[o+1].toInt() shl 8)).toShort()/32768.0
   24->((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or (data[o+2].toInt() shl 16))/8388608.0
   else->Float.fromBits((data[o].toInt() and 255) or ((data[o+1].toInt() and 255) shl 8) or ((data[o+2].toInt() and 255) shl 16) or (data[o+3].toInt() shl 24)).toDouble()
  }
  private fun enqueue(){
   var rms=0.0
   repeat(channels){c->var energy=0.0;for(o in c*width until filled step frame){val x=sample(pending,o);require(x.isFinite()) {"Non-finite microphone PCM"};energy+=x*x};rms=max(rms,sqrt(energy/(filled/frame)))}
   val db=if(rms==0.0)Double.NEGATIVE_INFINITY else 20*log10(rms)
   queue.add(Window(pending.copyOf(filled),db>=parameters.lowerDb && db<=parameters.upperDb));filled=0
  }
  private fun emit():ByteArray {
   val head=queue.removeFirst();if(!head.accepted){run=0;return ByteArray(head.data.size)}
   val out=head.data;var distance=out.size/frame;var exit=false
   for(next in queue){if(!next.accepted){exit=true;break};distance+=next.data.size/frame}
   repeat(out.size/frame){f->var gain=if(fadeIn>0)min(1.0,(run+f+1).toDouble()/fadeIn)else 1.0
    if(exit && fadeOut>0)gain*=min(1.0,(distance-f).toDouble()/fadeOut)
    if(gain<1.0)repeat(channels){c->val o=f*frame+c*width;val x=sample(out,o)*gain
     val encoded=when(bits){16->(x*32768).roundToInt().coerceIn(-32768,32767);24->(x*8388608).roundToInt().coerceIn(-8388608,8388607);else->x.toFloat().toBits()}
     repeat(width){out[o+it]=(encoded ushr(8*it)).toByte()}}
   };run=min(fadeIn,run+out.size/frame);return out
  }
  fun process(input:ByteArray,count:Int=input.size):ByteArray {
   check(!closed);require(count in 0..input.size && count%frame==0)
   if(!parameters.enabled)return input.copyOf(count)
   val parts=ArrayList<ByteArray>();var at=0
   while(at<count){val n=minOf(pending.size-filled,count-at);input.copyInto(pending,filled,at,at+n);filled+=n;at+=n
    if(filled==pending.size){enqueue();while(queue.size>ahead)parts.add(emit())}}
   return join(parts)
  }
  fun finish():ByteArray {if(closed)return ByteArray(0);closed=true;if(filled>0)enqueue();val parts=ArrayList<ByteArray>();while(queue.isNotEmpty())parts.add(emit());return join(parts)}
  private fun join(parts:List<ByteArray>):ByteArray {val out=ByteArray(parts.sumOf{it.size});var at=0;for(p in parts){p.copyInto(out,at);at+=p.size};return out}
 }
}
