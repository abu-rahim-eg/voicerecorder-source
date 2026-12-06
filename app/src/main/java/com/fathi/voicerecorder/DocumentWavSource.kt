package com.fathi.voicerecorder

import android.content.ContentResolver
import android.net.Uri
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/** Provider-native read-only WAV access. Never stages audio or resolves a fake filesystem path.
 * Nonseekable pipes are refused. Caller owns close and must reverify identity before committing. */
internal class DocumentWavSource(private val channel:SeekableByteChannel,private val release:()->Unit={channel.close()}):AutoCloseable {
 val info=WavIO.read(channel)
 fun identity(cancelled:()->Boolean={false}):MultitrackProject.ContentIdentity {
  check(WavIO.read(channel)==info){"Document WAV format changed since opening"}
  val position=channel.position();val size=channel.size();val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteBuffer.allocate(65536);var count=0L;var empty=0
  var primary:Throwable?=null
  try {
   channel.position(0)
   while(true) {
    if(cancelled())throw CancellationException("Document verification cancelled")
    buffer.clear();val n=channel.read(buffer);if(n<0)break
    if(n==0){check(++empty<=16) {"Document read made no progress"};continue};empty=0
    check(n.toLong()<=size-count) {"Document grew during verification"};digest.update(buffer.array(),0,n);count+=n
   }
   if(cancelled())throw CancellationException("Document verification cancelled")
   check(count==size && channel.size()==size && WavIO.read(channel)==info) {"Document changed during verification"}
   if(cancelled())throw CancellationException("Document verification cancelled")
   return MultitrackProject.ContentIdentity(size,digest.digest().joinToString(""){"%02x".format(it)})
  } catch(t:Throwable) {primary=t;throw t}
  finally {
   val failure=primary
   if(failure!=null)ResourceCleanup.afterFailure(failure,{channel.position(position)})
   else channel.position(position)
  }
 }
 fun read(start:Long,count:Int):FloatArray {
  val frames=info.dataSize/info.frameSize
  require(start in 0..frames && count in 0..8192 && count.toLong()<=frames-start)
  val bytes=ByteArray(count*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);channel.position(info.dataOffset+start*info.frameSize);var empty=0
  while(buffer.hasRemaining()) {val n=channel.read(buffer);if(n<0)throw java.io.EOFException("Truncated document audio");if(n==0)check(++empty<=16) {"Document audio read made no progress"}else empty=0}
  return FloatArray(count*info.channels){i->val o=i*(info.bits/8);val x=when(info.bits){16->buffer.getShort(o)/32768f;24->((bytes[o].toInt() and 255) or ((bytes[o+1].toInt() and 255) shl 8) or (bytes[o+2].toInt() shl 16))/8388608f;else->buffer.getFloat(o)};require(x.isFinite()) {"Non-finite document audio"};x}
 }
 override fun close()=release()
 companion object {
  fun open(resolver:ContentResolver,uri:Uri):DocumentWavSource {
   require(uri.scheme=="content") {"Choose a system document"}
   val descriptor=requireNotNull(resolver.openFileDescriptor(uri,"r")) {"Document unavailable"}
   var input:FileInputStream?=null
   try {
    val stream=android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor);input=stream
    return DocumentWavSource(stream.channel) {stream.close()}
   } catch(e:Exception) {ResourceCleanup.afterFailure(e,{if(input!=null)input.close()else descriptor.close()});throw e}
  }
 }
}
