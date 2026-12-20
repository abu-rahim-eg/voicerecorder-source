package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Synchronous per-render native ownership. Same calling thread owns create/process/destroy.
 * Host-qualified standard delay1440samples, including STFT and two lookahead frames. */
internal object DeepFilterAudio {
 const val DELAY=1440
 fun render(input:File,output:File,settings:DeepFilterSettings=DeepFilterSettings(),cancelled:()->Boolean={false}){
  settings.validate()
  val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info
  require(info.sampleRate==48000 && info.channels==1 && info.bits==32 && info.encoding==3){"DeepFilter needs a mono float workspace at 48 kilohertz. Nothing is resampled for you."}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  if(settings.attenuationDb<.01f){VerifiedAudioCopy.save(input,snapshot.identity,output,cancelled=cancelled);return}
  // First use installs the fixed standard model itself, once; he never places a model file by hand.
  val model=try{DeepFilterModel.open()}catch(e:Exception){AppLog.log("DeepFilter model not installed yet; installing the fixed standard model once");DeepFilterModel.download(cancelled)}
  val total=info.dataSize/4;require(total>0)
  val temp=File.createTempFile(".dfn_",".wav",output.absoluteFile.parentFile)
  var handle=0L
  try{
   handle=DeepFilterNative.create(model.absolutePath);check(handle>0)
   DeepFilterNative.configure(handle,settings.attenuationDb,settings.postFilter,settings.beta,settings.minimumSnr,settings.maximumErbSnr,settings.maximumDfSnr)
   val block=ByteArray(480*4);val buffer=ByteBuffer.allocateDirect(1920).order(ByteOrder.LITTLE_ENDIAN)
   val frames=(total+DELAY+479)/480;var at=0L;var written=0L
   RandomAccessFile(input,"r").use{source->RandomAccessFile(temp,"rw").use{out->source.seek(info.dataOffset);out.write(ByteArray(44))
    var frame=0L
    while(frame<frames){if(cancelled())throw CancellationException("DeepFilter cancelled")
     block.fill(0);val count=minOf(480L,total-at).coerceAtLeast(0).toInt();if(count>0){source.readFully(block,0,count*4);at+=count}
     buffer.clear();buffer.put(block);buffer.rewind();check(DeepFilterNative.processFloat(handle,buffer).isFinite());buffer.rewind();buffer.get(block)
     val start=frame*480;val from=maxOf(start,DELAY.toLong());val to=minOf(start+480,DELAY+total)
     if(to>from){out.write(block,((from-start)*4).toInt(),((to-from)*4).toInt());written+=to-from};frame++
    }
    check(written==total && at==total);WavIO.header(out,written*4,48000,1,32);out.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==snapshot.identity);WavIO.read(temp)
   if(cancelled())throw CancellationException("DeepFilter cancelled")
   val closing=handle;handle=0;check(DeepFilterNative.destroy(closing)){"DeepFilter close failed; output not published"}
   Files.move(temp.toPath(),output.toPath())
  }finally{try{if(handle>0)check(DeepFilterNative.destroy(handle))}finally{temp.delete()}}
 }
}
