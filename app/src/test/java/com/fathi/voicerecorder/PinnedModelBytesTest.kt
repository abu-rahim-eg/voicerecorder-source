package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.concurrent.CancellationException

class PinnedModelBytesTest {
 private val bytes=ByteArray(150001) { (it%127).toByte() }
 private val hash get()=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
 @Test fun exactBytesReturnedOnlyAfterDigestAndEof() {
  assertArrayEquals(bytes,PinnedModelBytes.read(bytes.inputStream(),bytes.size,hash))
 }
 @Test fun truncatedExtendedOrWrongDigestRejected() {
  for(data in listOf(bytes.copyOf(bytes.size-1),bytes+byteArrayOf(1),bytes.copyOf().apply { this[0]=99 })) {
   try { PinnedModelBytes.read(data.inputStream(),bytes.size,hash);fail() } catch(_:IllegalStateException) {}
  }
 }
 @Test fun oversizedStreamReadsOnlyPinnedBytesPlusSingleProbe() {
  var supplied=0
  val input=object:java.io.InputStream() { override fun read(): Int { supplied++;return 0 } }
  try { PinnedModelBytes.read(input,10,"0".repeat(64));fail() } catch(_:IllegalStateException) {}
  assertEquals(11,supplied)
 }
 @Test fun zeroLengthBulkReadStillMakesBoundedProgress() {
  val input=object:ByteArrayInputStream(bytes) { var zero=true
   override fun read(b: ByteArray,off: Int,len: Int): Int { if(zero) { zero=false;return 0 };return super.read(b,off,len) }
  }
  assertArrayEquals(bytes,PinnedModelBytes.read(input,bytes.size,hash))
 }
 @Test fun cancellationPreventsFurtherReads() {
  var read=false
  val input=object:java.io.InputStream() { override fun read():Int { read=true;return 0 } }
  try { PinnedModelBytes.read(input,10,"0".repeat(64)) { true };fail() } catch(_:CancellationException) {}
  assertFalse(read)
  var checks=0
  try { PinnedModelBytes.read(bytes.inputStream(),bytes.size,hash) { ++checks>=3 };fail() } catch(_:CancellationException) {}
 }
 @Test fun invalidMetadataRejectedBeforeAllocationOrRead() {
  for(n in listOf(0,-1,64*1024*1024+1)) {
   try { PinnedModelBytes.read(bytes.inputStream(),n,hash);fail() } catch(_:IllegalArgumentException) {}
  }
  try { PinnedModelBytes.read(bytes.inputStream(),10,"bad");fail() } catch(_:IllegalArgumentException) {}
 }
 @Test fun cancellationDuringFinalEofProbeCannotReturnModelBytes(){
  var stop=false
  val input=object:ByteArrayInputStream(bytes){override fun read():Int{val result=super.read();if(result==-1)stop=true;return result}}
  try{PinnedModelBytes.read(input,bytes.size,hash){stop};fail()}catch(_:CancellationException){}
 }
 @Test fun cancellationAfterDigestCheckCannotReturnModelBytes(){
  var checks=0
  // Three bulk blocks, pre-read, pre-probe, post-probe, then final return gate.
  try{PinnedModelBytes.read(bytes.inputStream(),bytes.size,hash){++checks>=7};fail()}catch(_:CancellationException){}
  assertEquals(7,checks)
 }

}
