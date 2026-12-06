package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

class VorbisWavExportTest {
 private fun source(root:File):File=File(root,"source.wav").also{f->RandomAccessFile(f,"rw").use{out->out.write(ByteArray(44));repeat(5001){out.write(0);out.write(16)};WavIO.header(out,10002,48000,1,16)}}
 @Test fun cancelAfterFinalEncodeSkipsNativeFinishAndDeletesStaging(){
  val root=Files.createTempDirectory("vorbis-final-cancel").toFile()
  try {
   val input=source(root);val before=input.readBytes();val output=File(root,"out.ogg")
   var stop=false;var finished=false;var closed=false;var encoded=0
   try{VorbisWavExport.renderWithEncoder(input,output,128,{file,rate,channels,kbps->
    assertEquals(48000,rate);assertEquals(1,channels);assertEquals(128,kbps);file.writeBytes(byteArrayOf(1,2,3))
    object:VorbisWavExport.Encoder{
     override fun encode(samples:ShortArray,frames:Int){encoded+=frames;if(encoded==5001)stop=true}
     override fun finish(){finished=true}
     override fun close(){closed=true}
    }
   }){stop};fail()}catch(_:CancellationException){}
   assertEquals(5001,encoded);assertFalse(finished);assertTrue(closed);assertFalse(output.exists());assertArrayEquals(before,input.readBytes());assertEquals(listOf("source.wav"),root.list()!!.toList())
  }finally{root.deleteRecursively()}
 }
 @Test fun initialCancellationNeverAcquiresEncoderOrCreatesStaging(){
  val root=Files.createTempDirectory("vorbis-initial-cancel").toFile()
  try{
   val input=source(root);var acquired=false
   try{VorbisWavExport.renderWithEncoder(input,File(root,"out.ogg"),128,{_,_,_,_->acquired=true;error("unexpected encoder")}){true};fail()}catch(_:CancellationException){}
   assertFalse(acquired);assertEquals(listOf("source.wav"),root.list()!!.toList())
  }finally{root.deleteRecursively()}
 }
 @Test fun cancelDuringFinishClosesEncoderAndNeverVerifiesOrPublishes(){
  val root=Files.createTempDirectory("vorbis-finish-cancel").toFile()
  try{
   val input=source(root);val output=File(root,"out.ogg");var stop=false;var closed=false
   try{VorbisWavExport.renderWithEncoder(input,output,128,{file,_,_,_->file.writeBytes(byteArrayOf(1));object:VorbisWavExport.Encoder{
    override fun encode(samples:ShortArray,frames:Int){}
    override fun finish(){stop=true}
    override fun close(){closed=true}
   }}){stop};fail()}catch(_:CancellationException){}
   assertTrue(closed);assertFalse(output.exists());assertEquals(listOf("source.wav"),root.list()!!.toList())
  }finally{root.deleteRecursively()}
 }
 @Test fun encoderAcquisitionFailureDeletesOwnedDirectory(){
  val root=Files.createTempDirectory("vorbis-create-failure").toFile()
  try{
   val input=source(root);val output=File(root,"out.ogg")
   try{VorbisWavExport.renderWithEncoder(input,output,128,{file,_,_,_->file.writeBytes(byteArrayOf(1));throw java.io.IOException("create failed")});fail()}catch(_:java.io.IOException){}
   assertFalse(output.exists());assertEquals(listOf("source.wav"),root.list()!!.toList())
  }finally{root.deleteRecursively()}
 }
 @Test fun primaryEncodeFailureSurvivesCloseFailureAndDeletesStaging(){
  val root=Files.createTempDirectory("vorbis-encode-failure").toFile()
  try{
   val input=source(root);val before=input.readBytes();val output=File(root,"out.ogg")
   val primary=java.io.IOException("encode failed");val cleanup=java.io.IOException("close failed")
   try{VorbisWavExport.renderWithEncoder(input,output,128,{file,_,_,_->file.writeBytes(byteArrayOf(1));object:VorbisWavExport.Encoder{
    override fun encode(samples:ShortArray,frames:Int){throw primary}
    override fun finish(){error("finish not expected")}
    override fun close(){throw cleanup}
   }});fail()}catch(e:java.io.IOException){assertSame(primary,e);assertEquals(listOf(cleanup),e.suppressed.toList())}
   assertFalse(output.exists());assertArrayEquals(before,input.readBytes());assertEquals(listOf("source.wav"),root.list()!!.toList())
  }finally{root.deleteRecursively()}
 }

}
