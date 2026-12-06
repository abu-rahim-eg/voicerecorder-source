package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class AlignedPreviewPcmTest {
    private fun wav(root: File,name: String, values: List<Float>, channels: Int=1): File {
        val f=File(root,name)
        RandomAccessFile(f,"rw").use { out ->
            out.write(ByteArray(44))
            for(v in values) { val b=v.toBits(); repeat(4) { out.write(b ushr (it*8)) } }
            WavIO.header(out,values.size*4L,16000,channels,32)
        };return f
    }
    @Test fun mixSwitchAndSeekUseSameAlignedSamples() {
        val root=Files.createTempDirectory("pair").toFile()
        val a=wav(root,"a",listOf(.5f,-.5f,1f));val b=wav(root,"b",listOf(0f,.5f,-1f))
        AlignedPreviewPcm(a,b).use {
            assertArrayEquals(floatArrayOf(.25f,0f,.0f),it.read(0,3,AlignedPreviewPcm.Side.PROCESSED,50),0f)
            assertArrayEquals(floatArrayOf(.25f,-.5f,1f),it.read(0,3,AlignedPreviewPcm.Side.REMOVED,50),0f)
            assertArrayEquals(floatArrayOf(-.5f,1f),it.read(1,2,AlignedPreviewPcm.Side.PROCESSED,0),0f)
            assertArrayEquals(floatArrayOf(.5f,-.5f,1f),it.read(0,3,AlignedPreviewPcm.Side.ORIGINAL,100),0f)
            assertArrayEquals(floatArrayOf(0f,.5f,-1f),it.read(0,3,AlignedPreviewPcm.Side.PROCESSED,100),0f)
        }
    }
    @Test fun separateSaveMatchesLiveMixAndDoesNotClipMaster() {
        val root=Files.createTempDirectory("pair-save").toFile()
        val a=wav(root,"a",List(10001) { .5f });val b=wav(root,"b",List(10001) { 2.5f })
        val ah=a.readBytes();val bh=b.readBytes();val dest=File(root,"out")
        AlignedPreviewPcm.save(a,b,dest,75)
        AlignedPreviewPcm(a,dest).use { assertTrue(it.read(0,10001,AlignedPreviewPcm.Side.PROCESSED,100).all { v -> v==2f }) }
        assertArrayEquals(ah,a.readBytes());assertArrayEquals(bh,b.readBytes())
    }
    @Test fun stereoChannelsAndOddBlockBoundaryStayAligned() {
        val root=Files.createTempDirectory("pair-stereo").toFile()
        val a=wav(root,"a",List(10002) { if(it%2==0) .5f else -.5f },2)
        val b=wav(root,"b",List(10002) { if(it%2==0) 1f else -1f },2)
        AlignedPreviewPcm(a,b).use { assertArrayEquals(floatArrayOf(.75f,-.75f,.75f,-.75f),it.read(4095,2,AlignedPreviewPcm.Side.PROCESSED,50),0f) }
    }
    @Test fun mismatchedLengthsRejectedAndCancelledSaveRemoved() {
        val root=Files.createTempDirectory("pair-cancel").toFile()
        val a=wav(root,"a",List(10001) { .5f });val b=wav(root,"b",List(10001) { .25f });val short=wav(root,"short",listOf(0f))
        try { AlignedPreviewPcm(a,short);fail() } catch(_: IllegalArgumentException) {}
        val out=File(root,"out");var checks=0
        try { AlignedPreviewPcm.save(a,b,out,50) { ++checks>=5 };fail() } catch(_: java.util.concurrent.CancellationException) {}
        assertFalse(out.exists());assertTrue(a.exists());assertTrue(b.exists())
    }
 @Test fun destinationAppearingDuringMixIsNotTruncatedOrDeleted() {
  val root=Files.createTempDirectory("mix-race").toFile();val a=wav(root,"a",listOf(.5f));val b=wav(root,"b",listOf(.25f));val beforeA=a.readBytes();val beforeB=b.readBytes();val out=File(root,"out")
  var created=false
  try {AlignedPreviewPcm.save(a,b,out,50) {
   if(!created&&root.list()!!.any {it.startsWith(".mix_save_")}) {out.writeText("external destination");created=true};false
  };fail()} catch(_:java.nio.file.FileAlreadyExistsException) {}
  assertTrue(created);assertEquals("external destination",out.readText());assertArrayEquals(beforeA,a.readBytes());assertArrayEquals(beforeB,b.readBytes())
  assertFalse(root.list()!!.any {it.startsWith(".mix_save_")})
 }
 @Test fun fullWetEndpointPreservesSmallProcessedSampleExactly() {
  val root=Files.createTempDirectory("mix-endpoint").toFile()
  val a=wav(root,"a",listOf(.8f,-.8f));val b=wav(root,"b",listOf(1e-8f,-1e-8f))
  AlignedPreviewPcm(a,b).use {
   assertArrayEquals(floatArrayOf(1e-8f,-1e-8f),it.read(0,2,AlignedPreviewPcm.Side.PROCESSED,100),0f)
  }
  val out=File(root,"saved");AlignedPreviewPcm.save(a,b,out,100)
  AlignedPreviewPcm(b,out).use {
   assertArrayEquals(floatArrayOf(1e-8f,-1e-8f),it.read(0,2,AlignedPreviewPcm.Side.PROCESSED,100),0f)
  }
 }
 @Test fun finiteMixDoesNotOverflowIntermediateDifference() {
  val root=Files.createTempDirectory("mix-headroom").toFile()
  val a=wav(root,"a",listOf(Float.MAX_VALUE));val b=wav(root,"b",listOf(-Float.MAX_VALUE))
  AlignedPreviewPcm(a,b).use {
   assertArrayEquals(floatArrayOf(-Float.MAX_VALUE/2),it.read(0,1,AlignedPreviewPcm.Side.PROCESSED,75),0f)
   assertArrayEquals(floatArrayOf(0f),it.read(0,1,AlignedPreviewPcm.Side.PROCESSED,50),0f)
   assertArrayEquals(floatArrayOf(-Float.MAX_VALUE),it.read(0,1,AlignedPreviewPcm.Side.PROCESSED,100),0f)
  }
 }
 @Test fun failedSecondOpenClosesFirstHandleAndPreservesOriginalFailure() {
  val root=Files.createTempDirectory("pair-open-failure").toFile()
  val a=wav(root,"a",listOf(.5f));val b=wav(root,"b",listOf(.25f));var closed=false;var opens=0
  val failure=java.io.IOException("Processed open failed")
  try {
   AlignedPreviewPcm(a,b) { file ->
    if(++opens==2) throw failure
    object:RandomAccessFile(file,"r") {
     override fun close() {closed=true;super.close();throw java.io.IOException("Close failure")}
    }
   };fail()
  } catch(e:java.io.IOException) {
   assertSame(failure,e);assertEquals(1,e.suppressed.size)
  }
  assertTrue(closed);assertEquals(2,opens)
 }
 @Test fun overflowingAndOutOfBoundsRangesFailBeforeSeeking() {
  val root=Files.createTempDirectory("pair-range").toFile()
  val a=wav(root,"a",listOf(.5f));val b=wav(root,"b",listOf(.25f))
  AlignedPreviewPcm(a,b).use { pair ->
   for((start,count) in listOf(Long.MAX_VALUE to 1,Long.MAX_VALUE to Int.MAX_VALUE,-1L to 1,0L to -1,1L to 1)) {
    try {pair.read(start,count,AlignedPreviewPcm.Side.PROCESSED,50);fail()} catch(_:IllegalArgumentException) {}
   }
   assertEquals(0,pair.read(1,0,AlignedPreviewPcm.Side.PROCESSED,50).size)
   assertArrayEquals(floatArrayOf(.375f),pair.read(0,1,AlignedPreviewPcm.Side.PROCESSED,50),0f)
  }
 }
 @Test fun emptyPairCannotBypassSaveMixValidation() {
  val root=Files.createTempDirectory("pair-empty-mix").toFile()
  val a=wav(root,"a",emptyList());val b=wav(root,"b",emptyList());val out=File(root,"out")
  for(mix in listOf(-1,101)) {
   try {AlignedPreviewPcm.save(a,b,out,mix);fail()} catch(_:IllegalArgumentException) {}
   assertFalse(out.exists());assertFalse(root.list()!!.any {it.startsWith(".mix_save_")})
  }
 }
 @Test fun alignmentFailureRetainsCauseAndAttemptsBothCloses() {
  val root=Files.createTempDirectory("pair-alignment-cleanup").toFile()
  val a=wav(root,"a",listOf(.5f));val b=wav(root,"b",listOf(.25f,.5f));var closes=0
  try{AlignedPreviewPcm(a,b){file->object:RandomAccessFile(file,"r"){
   override fun close(){closes++;super.close();throw java.io.IOException("cleanup failure")}
  }};fail()}catch(e:IllegalArgumentException){assertTrue(e.message!!.contains("not aligned"));assertEquals(1,e.suppressed.size);assertEquals(1,e.suppressed[0].suppressed.size)}
  assertEquals(2,closes)
 }
 @Test fun closeRetainsBothDistinctFailures() {
  val root=Files.createTempDirectory("pair-two-close-failures").toFile()
  val a=wav(root,"a",listOf(.5f));val b=wav(root,"b",listOf(.25f));var closes=0
  val pair=AlignedPreviewPcm(a,b){file->object:RandomAccessFile(file,"r"){
   override fun close(){closes++;super.close();throw java.io.IOException(file.name)}
  }}
  try{pair.close();fail()}catch(e:java.io.IOException){assertEquals(a.name,e.message);assertEquals(b.name,e.suppressed.single().message)}
  assertEquals(2,closes)
 }

}
