package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*
/** Linked peak gate, preserves every frame/channel. No silence deletion or speech model. */
internal object NoiseGateAudio {
 data class Parameters(val thresholdDb:Double=-30.0,val hysteresisDb:Double=6.0,val attackMs:Double=5.0,val holdMs:Double=80.0,val releaseMs:Double=120.0,val reductionDb:Double=80.0){
  fun validate(){require(listOf(thresholdDb,hysteresisDb,attackMs,holdMs,releaseMs,reductionDb).all{it.isFinite()});require(thresholdDb in -100.0..0.0 && hysteresisDb in 0.0..24.0 && attackMs in 0.0..1000.0 && holdMs in 0.0..5000.0 && releaseMs in 0.0..5000.0 && reductionDb in 0.0..120.0)}
  companion object {
   /** The values this tool shipped with. Measured on a real recording, they left the pauses unchanged, so they stay as the named gentle preset only. */
   val GENTLE=Parameters(thresholdDb=-40.0,hysteresisDb=6.0,attackMs=5.0,holdMs=100.0,releaseMs=150.0,reductionDb=40.0)
  }
 }
 /** Plain words for the screen and for reading aloud. */
 fun describe(p:Parameters):String=if(p.reductionDb<=0.0)"I will leave everything as it is, because the closed reduction is zero"
  else "I will quiet sound below minus "+(-p.thresholdDb).toInt()+" decibels by up to "+p.reductionDb.toInt()+" decibels, open within "+p.attackMs.toInt()+" milliseconds, and close "+p.releaseMs.toInt()+" milliseconds after the sound drops"
 internal class Processor(val p:Parameters,val rate:Int,val channels:Int){
  private val openThreshold=10.0.pow(p.thresholdDb/20);private val closeThreshold=10.0.pow((p.thresholdDb-p.hysteresisDb)/20)
  private val floor=10.0.pow(-p.reductionDb/20);private val holdFrames=ceil(p.holdMs*rate/1000).toLong()
  private val attack=if(p.attackMs==0.0)0.0 else exp(-1.0/(rate*p.attackMs/1000));private val release=if(p.releaseMs==0.0)0.0 else exp(-1.0/(rate*p.releaseMs/1000))
  private var open=false;private var hold=0L;private var gain=floor
  init{p.validate();require(rate in 8000..192000 && channels in 1..2)}
  fun process(frame:FloatArray){require(frame.size==channels && frame.all{it.isFinite()});val peak=frame.maxOf{abs(it.toDouble())}
   if(peak>=openThreshold){open=true;hold=holdFrames}else if(open){if(peak>=closeThreshold)hold=holdFrames else if(hold>0)hold-- else open=false}
   val target=if(open)1.0 else floor;val c=if(target>gain)attack else release;gain=target+c*(gain-target)
   if(p.reductionDb==0.0)return
   for(ch in frame.indices)frame[ch]=(frame[ch]*gain).toFloat()
  }
 }
 fun render(input:File,output:File,p:Parameters,cancelled:()->Boolean={false}){
  p.validate();require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0)
  val processor=Processor(p,info.sampleRate,info.channels);val temp=File.createTempFile(".gate_", ".part",output.absoluteFile.parentFile)
  try{RandomAccessFile(input,"r").use{source->RandomAccessFile(temp,"rw").use{target->source.seek(info.dataOffset);target.write(ByteArray(44));val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);val frame=FloatArray(info.channels);var left=info.dataSize
   while(left>0){if(cancelled())throw CancellationException("Noise gate cancelled");val n=minOf(left,bytes.size.toLong()).toInt();source.readFully(bytes,0,n);for(at in 0 until n step info.frameSize){for(ch in frame.indices)frame[ch]=buffer.getFloat(at+ch*4);processor.process(frame);for(ch in frame.indices)buffer.putFloat(at+ch*4,frame[ch])};target.write(bytes,0,n);left-=n}
   WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
  }};check(DraftJournal.identity(input,cancelled)==snapshot.identity){"Gate input changed"};if(cancelled())throw CancellationException("Noise gate cancelled");Files.move(temp.toPath(),output.toPath())}finally{temp.delete()}
 }
}
