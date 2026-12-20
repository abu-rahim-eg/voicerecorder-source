package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Fixed public audiojs room model contract, independently implemented for this recorder. */
internal object RoomAudio {
 const val RATE=44100
 const val SEGMENT=384000
 const val STEP=192000
 const val FFT=2048
 const val HOP=512
 const val BINS=1025
 const val FRAMES=751
 const val TENSOR=2*BINS*FRAMES
 fun interface Engine { fun process(spectrum: FloatArray): FloatArray }
 fun reflect(index: Long,length: Long): Long {
  require(length>0);if(length==1L)return 0
  val period=2*(length-1);val k=((index%period)+period)%period
  return if(k<length)k else period-k
 }
 fun blend(dry: Float,wet: Float,amount: Int): Float {
  require(amount in 0..100 && dry.isFinite() && wet.isFinite())
  return when(amount) {0->dry;100->wet;else->(dry*(1-amount/100.0)+wet*(amount/100.0)).toFloat()}
 }
 private val window=DoubleArray(FFT) {.5-.5*cos(2*PI*it/FFT)}
 fun analyze(samples: FloatArray): FloatArray {
  require(samples.size==SEGMENT && samples.all(Float::isFinite))
  val out=FloatArray(TENSOR);val re=DoubleArray(FFT);val im=DoubleArray(FFT)
  repeat(FRAMES) {t ->
   repeat(FFT) {i ->re[i]=samples[reflect((t*HOP+i-FFT/2).toLong(),SEGMENT.toLong()).toInt()]*window[i];im[i]=0.0}
   AudioFft.transform(re,im)
   repeat(BINS) {f ->out[f*FRAMES+t]=re[f].toFloat();out[BINS*FRAMES+f*FRAMES+t]=im[f].toFloat()}
  }
  return out
 }
 fun synthesize(spectrum: FloatArray): FloatArray {
  require(spectrum.size==TENSOR && spectrum.all(Float::isFinite))
  val acc=DoubleArray(SEGMENT+FFT);val norm=DoubleArray(acc.size);val re=DoubleArray(FFT);val im=DoubleArray(FFT)
  repeat(FRAMES) {t ->
   repeat(BINS) {f ->re[f]=spectrum[f*FRAMES+t].toDouble();im[f]=spectrum[BINS*FRAMES+f*FRAMES+t].toDouble()}
   for(f in BINS until FFT) {re[f]=re[FFT-f];im[f]=-im[FFT-f]}
   AudioFft.transform(re,im,true)
   repeat(FFT) {i ->val at=t*HOP+i;if(at<acc.size){acc[at]+=re[i]*window[i];norm[at]+=window[i]*window[i]}}
  }
  return FloatArray(SEGMENT) {i ->(acc[i+FFT/2]/max(norm[i+FFT/2],1e-12)).toFloat().also {require(it.isFinite())}}
 }
 /** Float WAV input, unchanged rate/channels/duration. Scratch is on disk; RAM does not scale with file duration. */
 fun render(input: File,output: File,amount: Int,engine: Engine,cancelled: ()->Boolean={false}) {
  require(amount in 0..100 && !output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val sourceSnapshot=VerifiedWavSource.capture(input,cancelled);val info=sourceSnapshot.info;require(info.sampleRate==RATE && info.encoding==3 && info.bits==32 && info.dataSize>0) {"Room dereverb needs a float working WAV at 44100 hertz. Prepare a matching copy; nothing is resampled behind your back."}
  val frames=info.dataSize/info.frameSize;val identity=sourceSnapshot.identity
  if(amount==0) {LevelWavRender.render(input,output,1.0,cancelled);return}
  fun cancel() {if(cancelled())throw CancellationException("Room dereverb cancelled")}
  val temporary=File.createTempFile(".room_render_", ".wav.part",output.absoluteFile.parentFile)
  var scratch:File?=null
  try {
   scratch=File.createTempFile("room_acc_",".tmp",output.absoluteFile.parentFile)
   RandomAccessFile(input,"r").use {source ->RandomAccessFile(scratch,"rw").use {sum ->
    // Each frame: weight plus one accumulation per channel. Sparse zero initialization is not read as audio.
    val stride=(info.channels+1)*4;sum.setLength(frames*stride)
    val block=ByteArray(8192*info.frameSize);val readBuffer=ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN);var cached=-1L;var available=0
    fun sample(index: Long,ch: Int): Float {
     val k=reflect(index,frames)
     if(k<cached || k>=cached+available) {cached=k;available=minOf(8192L,frames-k).toInt();source.seek(info.dataOffset+k*info.frameSize);source.readFully(block,0,available*info.frameSize)}
     return readBuffer.getFloat(((k-cached)*info.channels+ch).toInt()*4).also {require(it.isFinite())}
    }
    val padded=frames+2*STEP;var start=0L;val fade=SEGMENT/10
    while(true) {
     cancel();val last=start+SEGMENT>=padded
     val wet=Array(info.channels) {ch ->cancel();val segment=FloatArray(SEGMENT) {i ->sample(reflect(start+i,padded)-STEP,ch)};synthesize(engine.process(analyze(segment)))}
     val first=maxOf(0L,start-STEP);val end=minOf(frames,start-STEP+SEGMENT)
     // Fixed-size disk accumulation blocks, avoiding one seek per sample.
     var at=first;val bytes=ByteArray(4096*stride);val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
     while(at<end) {
      cancel();val n=minOf(4096L,end-at).toInt();sum.seek(at*stride);sum.readFully(bytes,0,n*stride)
      repeat(n) {j ->val i=(at+j-start+STEP).toInt();var w=1.0
       if(start>0 && i<fade)w=i.toDouble()/(fade-1)
       if(!last && i>=SEGMENT-fade)w=min(w,(SEGMENT-1-i).toDouble()/(fade-1))
       val base=j*stride;b.putFloat(base,b.getFloat(base)+w.toFloat())
       repeat(info.channels) {ch ->val o=base+(ch+1)*4;b.putFloat(o,(b.getFloat(o)+wet[ch][i]*w).toFloat())}
      };sum.seek(at*stride);sum.write(bytes,0,n*stride);at+=n
     }
     if(last)break
     start+=STEP
    }
    RandomAccessFile(temporary,"rw").use {target ->target.write(ByteArray(44));var at=0L;val bytes=ByteArray(4096*stride);val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);val audio=ByteArray(4096*info.frameSize);val a=ByteBuffer.wrap(audio).order(ByteOrder.LITTLE_ENDIAN)
     while(at<frames) {cancel();val n=minOf(4096L,frames-at).toInt();sum.seek(at*stride);sum.readFully(bytes,0,n*stride)
      repeat(n) {j ->val weight=b.getFloat(j*stride);check(weight>0 && weight.isFinite()) {"Room overlap has an uncovered frame"};repeat(info.channels) {ch ->val value=blend(sample(at+j,ch),b.getFloat(j*stride+(ch+1)*4)/weight,amount);require(value.isFinite());a.putFloat((j*info.channels+ch)*4,value)}}
      target.write(audio,0,n*info.frameSize);at+=n
     };WavIO.header(target,info.dataSize,RATE,info.channels,32);target.fd.sync()
    }
   }}
   cancel();check(DraftJournal.identity(input,cancelled)==identity) {"Room source changed during processing"};Files.move(temporary.toPath(),output.toPath())
  } finally {scratch?.delete();temporary.delete()}
 }
}
