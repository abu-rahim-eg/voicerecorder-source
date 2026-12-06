package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class VerifiedWavSourceTest {
 private fun source():File {
  val file=Files.createTempFile("verified-wav", ".wav").toFile()
  RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(100){out.writeShort(0)};WavIO.header(out,200,16000,1,16)}
  return file
 }
 @Test fun stableSourceCapturesMatchingHeaderAndHash(){val file=source();try{
  val snapshot=VerifiedWavSource.capture(file);assertEquals(16000,snapshot.info.sampleRate);assertEquals(DraftJournal.identity(file),snapshot.identity)
 }finally{file.delete()}}
 @Test fun mutationAfterInitialIdentityCannotPinStaleHeader(){val file=source();var checks=0;var changed=false;try{
  try{VerifiedWavSource.capture(file){
   if(++checks==3){RandomAccessFile(file,"rw").use{it.seek(44);it.write(1)};changed=true};false
  };fail()}catch(_:IllegalStateException){}
  assertTrue(changed)
 }finally{file.delete()}}
 @Test fun preCancellationRefusesBeforeParsing(){val file=source();try{
  try{VerifiedWavSource.capture(file){true};fail()}catch(_:java.util.concurrent.CancellationException){}
 }finally{file.delete()}}
}
