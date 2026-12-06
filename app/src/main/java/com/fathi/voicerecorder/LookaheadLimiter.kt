package com.fathi.voicerecorder

import java.io.*
import java.util.concurrent.CancellationException
import java.nio.file.Files
import kotlin.math.*

/** Offline linked limiter. Bounded look-ahead queue, compensated latency, explicit sample safety cap. */
internal object LookaheadLimiter {
 fun render(input: File,output: File,p: DynamicsAudio.Parameters,cancelled: ()->Boolean): DynamicsAudio.Report {
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.encoding==3 && info.bits==32 && info.dataSize>0);p.validate(info.sampleRate)
  val identity=snapshot.identity
  val count=info.dataSize/info.frameSize;val ahead=(p.lookaheadMs*info.sampleRate/1000).toInt();val capacity=ahead+2
  val frames=Array(capacity) {FloatArray(info.channels)};val peaks=DoubleArray(capacity)
  val dequeIndex=LongArray(capacity);val dequePeak=DoubleArray(capacity);var head=0;var tail=0
  val ceiling=10.0.pow(p.ceilingDb/20);val attack=if(p.attackMs==0.0)0.0 else exp(-1.0/(p.attackMs*info.sampleRate/1000));val release=exp(-1.0/(p.releaseMs*info.sampleRate/1000))
  var gain=1.0;var maxReduction=0.0;var samplePeak=0.0
  val temporary=File.createTempFile(".limiter_render_", ".wav.part",output.absoluteFile.parentFile)
  try {
   FileInputStream(input).use {file ->file.channel.position(info.dataOffset);DataInputStream(BufferedInputStream(file)).use {source ->
    RandomAccessFile(temporary,"rw").use {target ->target.write(ByteArray(44))
     // Buffered output shares the target descriptor, is flushed before final header write.
     val out=BufferedOutputStream(FileOutputStream(target.fd))
     var loaded=0L
     fun load() {
      val slot=(loaded%capacity).toInt();var peak=0.0
      for(c in 0 until info.channels) {val x=Float.fromBits(Integer.reverseBytes(source.readInt()));require(x.isFinite()) {"Non-finite limiter input"};frames[slot][c]=x;peak=max(peak,abs(x.toDouble()))}
      peaks[slot]=peak
      while(head!=tail) {val previous=(tail-1+capacity)%capacity;if(dequePeak[previous]>peak)break;tail=previous}
      dequeIndex[tail]=loaded;dequePeak[tail]=peak;tail=(tail+1)%capacity;loaded++
     }
     for(i in 0 until count) {
      if(i%512L==0L && cancelled())throw CancellationException("Lookahead limiter cancelled")
      while(loaded<count && loaded<=i+ahead)load()
      while(head!=tail && dequeIndex[head]<i)head=(head+1)%capacity
      val future=if(head==tail)0.0 else dequePeak[head]
      val desired=if(future>ceiling)ceiling/future else 1.0
      val coefficient=if(desired<gain)attack else release
      gain=coefficient*gain+(1-coefficient)*desired
      val slot=(i%capacity).toInt();val safe=if(peaks[slot]>ceiling)ceiling/peaks[slot] else 1.0
      val applied=min(gain,safe) // sample safety cap; attack changes anticipation, never disables ceiling
      if(applied>0)maxReduction=max(maxReduction,-20*log10(applied))
      for(c in 0 until info.channels) {
       val dry=frames[slot][c].toDouble();val wet=dry*applied;val value=(if(p.mix==0.0)dry else dry*(1-p.mix)+wet*p.mix).toFloat()
       require(value.isFinite());samplePeak=max(samplePeak,abs(value.toDouble()))
       val bits=value.toBits();repeat(4) {out.write(bits ushr(it*8))}
      }
     }
     out.flush();WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
    }
   }}
   check(DraftJournal.identity(input,cancelled)==identity) {"Limiter input changed"}
   if(cancelled())throw CancellationException("Lookahead limiter cancelled")
   Files.move(temporary.toPath(),output.toPath());return DynamicsAudio.Report(maxReduction,samplePeak)
  } finally {temporary.delete()}
 }
}
