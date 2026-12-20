package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Offline adapter for the exact offline-normalized 58-epoch FullSubNet.
 * Four disk passes preserve global means and recurrent state, without full-utterance tensors.
 * Host learned-model waveform parity passed; Android device qualification remains open. */
internal object FullSubNetOffline {
 const val BINS=257
 const val FEATURES=32
 const val BLOCK=32
 interface Engine {
  /** Input [1,frames,257], output [1,frames,257]. Own persistent fullband h/c. */
  fun fullband(input:FloatArray,frames:Int):FloatArray
  /** Input [257,frames,32], output [257,frames,2]. Own persistent subband h/c. */
  fun subband(input:FloatArray,frames:Int):FloatArray
 }
 private val window=DoubleArray(512){.5-.5*cos(2*PI*it/512)}
 private fun reflectFrequency(f:Int):Int=when{f<0->-f;f>=BINS->2*(BINS-1)-f;else->f}
 /** Fresh engine state is required per call. No reset/retry after a failed frame. */
 fun render(input:File,output:File,engine:Engine,cancelled:()->Boolean={false}){
  val source=VerifiedWavSource.capture(input,cancelled);val info=source.info
  require(info.sampleRate==16000 && info.channels==1 && info.bits==32 && info.encoding==3 && info.dataSize>256*4){"FullSubNet qualification requires mono float WAV at 16 kilohertz, more than 256 samples"}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  require(info.dataSize<=0xffffffffL-36){"FullSubNet output exceeds WAV limit"}
  val frames=info.dataSize/4;val time=frames/256+1;val padded=time+2
  require(padded<=Long.MAX_VALUE/(BINS*FEATURES*4L))
  fun cancel(){if(cancelled())throw CancellationException("FullSubNet qualification cancelled")}
  val directory=Files.createTempDirectory(requireNotNull(output.absoluteFile.parentFile).toPath(),".fullsubnet_").toFile()
  val temporary=File(directory,"result.wav")
  try{
   RandomAccessFile(input,"r").use{audio->
   RandomAccessFile(File(directory,"spectrum.f32"),"rw").use{spectra->
   RandomAccessFile(File(directory,"magnitude.f32"),"rw").use{magnitudes->
   RandomAccessFile(File(directory,"fullband.f32"),"rw").use{fullband->
   RandomAccessFile(File(directory,"features.f32"),"rw").use{features->
   RandomAccessFile(File(directory,"masks.f32"),"rw").use{masks->
    val re=DoubleArray(512);val im=DoubleArray(512)
    val sampleBytes=ByteArray(8192*4);val sampleBuffer=ByteBuffer.wrap(sampleBytes).order(ByteOrder.LITTLE_ENDIAN);var cache=-1L;var cached=0
    fun sample(index:Long):Double{
     val k=RoomAudio.reflect(index,frames)
     if(k<cache || k>=cache+cached){cache=k;cached=minOf(8192L,frames-k).toInt();audio.seek(info.dataOffset+k*4);audio.readFully(sampleBytes,0,cached*4)}
     return sampleBuffer.getFloat(((k-cache)*4).toInt()).toDouble().also{require(it.isFinite())}
    }
    fun writeFloats(file:RandomAccessFile,data:FloatArray){val bytes=ByteArray(data.size*4);val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);data.forEachIndexed{i,v->require(v.isFinite());b.putFloat(i*4,v)};file.write(bytes)}
    fun readFloats(file:RandomAccessFile,position:Long,n:Int):FloatArray{val bytes=ByteArray(n*4);file.seek(position);file.readFully(bytes);val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);return FloatArray(n){b.getFloat(it*4).also{v->require(v.isFinite())}}}
    var magnitudeSum=0.0
    var t=0L
    while(t<padded){cancel();val mag=FloatArray(BINS);val spectrum=FloatArray(BINS*2)
     if(t<time){repeat(512){i->re[i]=sample(t*256+i-256)*window[i];im[i]=0.0};AudioFft.transform(re,im)
      repeat(BINS){f->spectrum[f*2]=re[f].toFloat();spectrum[f*2+1]=im[f].toFloat();mag[f]=hypot(spectrum[f*2].toDouble(),spectrum[f*2+1].toDouble()).toFloat();magnitudeSum+=mag[f]}
      writeFloats(spectra,spectrum)
     }
     writeFloats(magnitudes,mag);t++
    }
    val magnitudeMean=magnitudeSum/(padded*BINS)
    t=0
    while(t<padded){cancel();val n=minOf(BLOCK.toLong(),padded-t).toInt();val x=readFloats(magnitudes,t*BINS*4,BINS*n)
     for(i in x.indices)x[i]=(x[i]/(magnitudeMean+1e-5)).toFloat()
     val y=engine.fullband(x,n);require(y.size==n*BINS && y.all{it.isFinite()});writeFloats(fullband,y);t+=n
    }
    // Frame-major scratch enables bounded feature generation, then random batch-major reads.
    var featureSum=0.0;t=0
    while(t<padded){cancel();val mag=readFloats(magnitudes,t*BINS*4,BINS);val fb=readFloats(fullband,t*BINS*4,BINS);val x=FloatArray(BINS*FEATURES)
     repeat(BINS){f->repeat(31){k->x[f*FEATURES+k]=mag[reflectFrequency(f+k-15)]};x[f*FEATURES+31]=fb[f]}
     for(v in x)featureSum+=v;writeFloats(features,x);t++
    }
    val featureMean=featureSum/(padded*BINS*FEATURES)
    t=0
    while(t<padded){cancel();val n=minOf(BLOCK.toLong(),padded-t).toInt();val x=FloatArray(BINS*n*FEATURES)
     repeat(n){j->val frame=readFloats(features,(t+j)*BINS*FEATURES*4,BINS*FEATURES);repeat(BINS){f->repeat(FEATURES){k->x[(f*n+j)*FEATURES+k]=(frame[f*FEATURES+k]/(featureMean+1e-5)).toFloat()}}}
     val y=engine.subband(x,n);require(y.size==BINS*n*2 && y.all{it.isFinite()})
     repeat(n){j->val frame=FloatArray(BINS*2){i->y[(i/2*n+j)*2+i%2]};writeFloats(masks,frame)};t+=n
    }
    RandomAccessFile(temporary,"rw").use{out->
     out.write(ByteArray(44));val accumulation=DoubleArray(512);val weights=DoubleArray(512);var written=0L
     t=0
     while(t<time){cancel();val spectrum=readFloats(spectra,t*BINS*2*4,BINS*2);val mask=readFloats(masks,(t+2)*BINS*2*4,BINS*2)
      repeat(BINS){f->val a=mask[f*2].coerceIn(-9.9f,9.9f).toDouble();val b=mask[f*2+1].coerceIn(-9.9f,9.9f).toDouble();val mr=-10*ln((10-a)/(10+a));val mi=-10*ln((10-b)/(10+b));re[f]=spectrum[f*2]*mr-spectrum[f*2+1]*mi;im[f]=spectrum[f*2]*mi+spectrum[f*2+1]*mr}
      for(f in BINS until 512){re[f]=re[512-f];im[f]=-im[512-f]};AudioFft.transform(re,im,true)
      repeat(512){i->accumulation[i]+=re[i]*window[i];weights[i]+=window[i]*window[i]}
      val count=if(t==time-1)512 else 256
      val data=mutableListOf<Float>()
      repeat(count){i->val at=t*256+i-256;if(at in 0 until frames){check(weights[i]>1e-12);data+=(accumulation[i]/weights[i]).toFloat().also{require(it.isFinite())};written++}}
      writeFloats(out,data.toFloatArray())
      System.arraycopy(accumulation,256,accumulation,0,256);java.util.Arrays.fill(accumulation,256,512,0.0)
      System.arraycopy(weights,256,weights,0,256);java.util.Arrays.fill(weights,256,512,0.0);t++
     }
     check(written==frames);WavIO.header(out,frames*4,16000,1,32);out.fd.sync()
    }
   }}}}}}
   check(DraftJournal.identity(input,cancelled)==source.identity);cancel();Files.move(temporary.toPath(),output.toPath())
  }finally{DraftWorkspace.remove(directory)}
 }
}
