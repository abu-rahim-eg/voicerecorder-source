package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.*
import java.util.concurrent.CancellationException
import kotlin.math.*

/** A2 RecordingRepair-inspired LF-burst proposals, never phoneme recognition or auto-apply.
 * 10ms linked-channel envelopes and an 810ms local median context. Constant memory scan;
 * at most 50 candidate intervals returned. Continuous bass and runs longer than120ms
 * are refused. User must listen, select and render the existing interval high-pass tool. */
internal object PlosiveCandidates {
 data class Candidate(val startMs:Long,val endMs:Long,val lowRmsDb:Double)
 data class Report(val candidates:List<Candidate>,val totalCandidates:Long)
 private data class Block(val number:Long,val low:Double,val full:Double)
 fun search(input:File,cancelled:()->Boolean={false}):Report {
  val info=WavIO.read(input);val identity=DraftJournal.identity(input,cancelled)
  require(info.sampleRate%100==0){"LF-burst search needs an exact 10ms frame size"}
  val frames=info.sampleRate/100;val bytes=ByteArray(frames*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
  val state=DoubleArray(info.channels);val coefficient=1-exp(-2*PI*180/info.sampleRate)
  val history=java.util.ArrayDeque<Block>();val result=ArrayList<Candidate>();var total=0L;var runStart= -1L;var runEnd=0L;var runPeak=0.0;var next=0L;var blocks=0L
  fun closeRun(){if(runStart>=0 && runEnd-runStart in 1..12){total++;if(result.size<50)result.add(Candidate(runStart*10,runEnd*10,20*log10(runPeak)))};runStart= -1;runPeak=0.0}
  fun evaluate(index:Long){
   val current=history.firstOrNull{it.number==index} ?: error("LF context missing")
   val neighbors=history.filter{abs(it.number-index)>3 && abs(it.number-index)<=40}.map{it.low}.sorted()
   val baseline=neighbors.getOrNull(neighbors.size/2) ?: current.low
   val candidate=neighbors.isNotEmpty() && current.low>maxOf(.10,baseline*3.5) && current.low>current.full*.78
   if(candidate){if(runStart<0)runStart=index;runEnd=index+1;runPeak=max(runPeak,current.low)}else closeRun()
  }
  RandomAccessFile(input,"r").use{source->source.seek(info.dataOffset);var remaining=info.dataSize
   while(remaining>0){if(cancelled())throw CancellationException("LF-burst search cancelled")
    val size=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,size);remaining-=size;val count=size/info.frameSize
    var lowEnergy=0.0;var fullEnergy=0.0
    repeat(info.channels){c->var low=0.0;var full=0.0;repeat(count){f->val o=f*info.frameSize+c*info.bits/8;val x=when(info.bits){16->buffer.getShort(o)/32768.0;24->((bytes[o].toInt() and 255) or ((bytes[o+1].toInt() and 255) shl 8) or (bytes[o+2].toInt() shl 16))/8388608.0;else->buffer.getFloat(o).toDouble()};require(x.isFinite());state[c]+=coefficient*(x-state[c]);low+=state[c]*state[c];full+=x*x};lowEnergy=max(lowEnergy,low/count);fullEnergy=max(fullEnergy,full/count)}
    history.add(Block(blocks,sqrt(lowEnergy),sqrt(fullEnergy)));blocks++
    if(blocks>40){evaluate(next);next++;while(history.isNotEmpty() && history.first.number<next-40)history.removeFirst()}
   }
  }
  if(blocks>=10)while(next<blocks){if(cancelled())throw CancellationException("LF-burst search cancelled");evaluate(next);next++;while(history.isNotEmpty() && history.first.number<next-40)history.removeFirst()}
  else {runStart= -1;result.clear();total=0}
  closeRun();check(DraftJournal.identity(input,cancelled)==identity){"LF-burst input changed"};if(cancelled())throw CancellationException("LF-burst search cancelled")
  val duration=info.dataSize/info.frameSize*1000/info.sampleRate
  return Report(result.map{it.copy(endMs=minOf(it.endMs,duration))},total)
 }
}
