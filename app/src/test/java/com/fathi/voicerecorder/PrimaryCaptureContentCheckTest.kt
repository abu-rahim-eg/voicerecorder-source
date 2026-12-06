package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.UUID
class PrimaryCaptureContentCheckTest{
 private val bytes="private audio fixture".toByteArray()
 private fun entry()=PrimaryCaptureRegistry.Entry(UUID.randomUUID().toString(),"content://primary/a","اسم.wav",bytes.size.toLong(),MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)},1,"/private/new.wav")
 @Test fun exactContentsPass(){PrimaryCaptureContentCheck.verify(entry(),ByteArrayInputStream(bytes))}
 @Test fun sameLengthChangeTruncationAndGrowthRefused(){for(data in listOf(bytes.copyOf().apply{this[0]=0},bytes.copyOf(bytes.size-1),bytes+byteArrayOf(0))){try{PrimaryCaptureContentCheck.verify(entry(),ByteArrayInputStream(data));fail()}catch(_:IllegalStateException){}}}
 @Test fun repeatedZeroLengthReadsRefused(){val stalled=object:java.io.InputStream(){override fun read()=0;override fun read(b:ByteArray,o:Int,n:Int)=0};try{PrimaryCaptureContentCheck.verify(entry(),stalled);fail()}catch(_:IllegalStateException){}}
 @Test fun cancelledReadNeverClaimsMatch(){try{PrimaryCaptureContentCheck.verify(entry(),ByteArrayInputStream(bytes)){true};fail()}catch(_:java.util.concurrent.CancellationException){}}
 @Test fun cancellationDuringEofProbeCannotClaimMatch(){var stop=false;val input=object:ByteArrayInputStream(bytes){override fun read(b:ByteArray,o:Int,n:Int):Int {val result=super.read(b,o,n);if(result<0)stop=true;return result}}
  try{PrimaryCaptureContentCheck.verify(entry(),input){stop};fail()}catch(_:java.util.concurrent.CancellationException){};assertTrue(stop)
 }
}
