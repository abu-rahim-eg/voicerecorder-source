package com.fathi.voicerecorder

import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CancellationException

/** Session-owned exact PCM block reuse for stateless fixed gain only. Never model/stateful reuse. */
internal class AudioRegionalGainCache(ownerRoot:File,private val maxEntries:Int=256,private val maxBytes:Long=64L*1024*1024){
 private val owner=ownerRoot.canonicalFile
 private val directory=File(owner,"regional_gain_cache").apply{require(!Files.isSymbolicLink(toPath()));check(isDirectory || mkdirs())}
 private data class Entry(val file:File,val hash:String,val bytes:Int)
 private val entries=linkedMapOf<String,Entry>()
 private var used=0L
 data class Report(val reused:Int,val rendered:Int,val retained:Int)
 init{require(maxEntries>0 && maxBytes>0)}
 private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private fun key(bytes:ByteArray,rate:Int,channels:Int,factor:Double):String {
  val digest=MessageDigest.getInstance("SHA-256")
  digest.update(ByteBuffer.allocate(24).putInt(1).putInt(rate).putInt(channels).putInt(bytes.size).putLong(factor.toBits()).array());digest.update(bytes)
  return digest.digest().joinToString(""){"%02x".format(it)}
 }
 @Synchronized fun renderGain(input:File,output:File,factor:Double,requestRoot:File,cancelled:()->Boolean={false}):Report {
  require(requestRoot.canonicalFile==owner){"Regional cache belongs to another session"}
  require(factor.isFinite() && factor>=0)
  require(!Files.isSymbolicLink(directory.toPath()) && directory.isDirectory)
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val source=VerifiedWavSource.capture(input,cancelled);val info=source.info
  require(info.encoding==3 && info.bits==32 && info.dataSize>0)
  AudioStorageBudget.requireFree(output.absoluteFile.parentFile!!.usableSpace,info.dataSize+44)
  val temporary=File.createTempFile(".regional_gain_",".part",output.absoluteFile.parentFile)
  var reused=0;var rendered=0
  fun cancel(){if(cancelled())throw CancellationException("Regional gain render cancelled")}
  try{
   RandomAccessFile(input,"r").use{audio->RandomAccessFile(temporary,"rw").use{out->
    out.write(ByteArray(44));audio.seek(info.dataOffset);var left=info.dataSize
    while(left>0){cancel();val n=minOf(left,65536L*info.frameSize).toInt();val bytes=ByteArray(n);audio.readFully(bytes)
     val key=key(bytes,info.sampleRate,info.channels,factor)
     val found=entries[key]
     val cached=found?.let{e->try{require(e.file.isFile && !Files.isSymbolicLink(e.file.toPath()) && e.file.length()==e.bytes.toLong());e.file.readBytes().also{require(it.size==n && hash(it)==e.hash)}}catch(_:Exception){entries.remove(key);used-=e.bytes;check(!e.file.exists() || e.file.delete()){"Corrupt regional cache could not be removed"};null}}
     val result=if(cached!=null){reused++;cached}else{
      rendered++;val data=bytes.copyOf();val buffer=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
      for(i in data.indices step 4){val x=buffer.getFloat(i);val v=x.toDouble()*factor;require(x.isFinite() && v.isFinite() && v.toFloat().isFinite()){"Level produced non-finite samples; lower gain"};buffer.putFloat(i,v.toFloat())}
      if(entries.size<maxEntries && n<=maxBytes-used){
       cancel();AudioStorageBudget.requireFree(directory.usableSpace,n.toLong())
       val file=File(directory,UUID.randomUUID().toString()+".pcm")
       try{FileOutputStream(file).use{it.write(data);it.fd.sync()};entries[key]=Entry(file,hash(data),n);used+=n}catch(t:Throwable){file.delete();throw t}
      };data
     }
     out.write(result);left-=n
    };WavIO.header(out,info.dataSize,info.sampleRate,info.channels,32);out.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==source.identity){"Regional gain input changed"};cancel()
   Files.move(temporary.toPath(),output.toPath());return Report(reused,rendered,entries.size)
  }finally{temporary.delete()}
 }
}
