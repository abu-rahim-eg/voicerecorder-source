package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
class TimeSelectionEditTest {
 private fun fixture():File {
  val file=File(Files.createTempDirectory("time-edit").toFile(),"in.wav")
  RandomAccessFile(file,"rw").use {out ->out.write(ByteArray(44));repeat(16000) {val b=.25f.toBits();repeat(4) {out.write(b ushr(it*8))}};WavIO.header(out,64000,16000,1,32)};return file
 }
 private fun samples(f:File):FloatArray=RandomAccessFile(f,"r").use {source ->val info=WavIO.read(f);source.seek(info.dataOffset);FloatArray((info.dataSize/4).toInt()) {Float.fromBits(Integer.reverseBytes(source.readInt()))}}
 @Test fun silenceKeepsTimelineAndDeleteClosesOnlySelectedGap() {
  val input=fixture();val before=input.readBytes();val silence=File(input.parentFile,"silence.wav");val delete=File(input.parentFile,"delete.wav")
  assertEquals(16000L,TimeSelectionEdit.render(input,silence,250,500,TimeSelectionEdit.Mode.SILENCE))
  val data=samples(silence);assertEquals(16000,data.size);assertTrue(data.sliceArray(4000 until 8000).all {it==0f});assertTrue(data.sliceArray(0 until 4000).all {it==.25f});assertTrue(data.sliceArray(8000 until 16000).all {it==.25f})
  assertEquals(12000L,TimeSelectionEdit.render(input,delete,250,500,TimeSelectionEdit.Mode.DELETE));assertTrue(samples(delete).all {it==.25f});assertArrayEquals(before,input.readBytes())
 }
 @Test fun rejectsTotalDeletionAndCancellationLeavesNoOutput() {
  val input=fixture();val out=File(input.parentFile,"out.wav")
  try {TimeSelectionEdit.render(input,out,0,1000,TimeSelectionEdit.Mode.DELETE);fail()} catch(_:IllegalArgumentException) {};assertFalse(out.exists())
  try {TimeSelectionEdit.render(input,out,0,500,TimeSelectionEdit.Mode.SILENCE) {true};fail()} catch(_:CancellationException) {};assertFalse(out.exists())
 }
}
