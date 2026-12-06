package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
class CaptureWavFinalizationTest {
 @Test fun truncatesUncommittedPartialWriteAndProducesReadableWav(){for(bits in listOf(16,24,32)){val file=File(Files.createTempDirectory("capture-final").toFile(),"a.wav");val committed=bits/8*7L;RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(committed.toInt()){out.write(0)};out.write(byteArrayOf(1,2,3,4,5));CaptureWavFinalization.finish(out,committed,16000,1,bits)};val info=WavIO.read(file);assertEquals(committed,info.dataSize);assertEquals(44+committed+(committed and 1),file.length())}}
 @Test fun neverFabricatesMissingCommittedAudio(){val file=File.createTempFile("capture-short",".wav");RandomAccessFile(file,"rw").use{out->out.write(ByteArray(46));try{CaptureWavFinalization.finish(out,8,16000,1,16);fail()}catch(_:IllegalArgumentException){};assertEquals(46L,out.length())}}
 @Test fun unalignedCommitIsRefusedWithoutTruncating(){val file=File.createTempFile("capture-unaligned",".wav");RandomAccessFile(file,"rw").use{out->out.write(ByteArray(64));try{CaptureWavFinalization.finish(out,3,16000,2,16);fail()}catch(_:IllegalArgumentException){};assertEquals(64L,out.length())}}
 @Test fun invalidRateCannotTruncateOrRewriteCapture() {
  val file=File.createTempFile("capture-bad-rate",".wav");val before=ByteArray(80){it.toByte()};file.writeBytes(before)
  RandomAccessFile(file,"rw").use {out->for(rate in listOf(0,7999,192001,Int.MAX_VALUE)) {
   try {CaptureWavFinalization.finish(out,8,rate,1,16);fail()} catch(_:IllegalArgumentException) {}
   assertArrayEquals(before,file.readBytes())
  }}
 }
 @Test fun overflowAndBeyondRiffCommitsCannotMutateCapture() {
  val file=File.createTempFile("capture-bad-length",".wav");val before=ByteArray(80){it.toByte()};file.writeBytes(before)
  RandomAccessFile(file,"rw").use {out->for(length in listOf(0x100000000L,Long.MAX_VALUE-1)) {
   try {CaptureWavFinalization.finish(out,length,16000,1,16);fail()} catch(_:IllegalArgumentException) {}
   assertArrayEquals(before,file.readBytes())
  }}
 }
}
