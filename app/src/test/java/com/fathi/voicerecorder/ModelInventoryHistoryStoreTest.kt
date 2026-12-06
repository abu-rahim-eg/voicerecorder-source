package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ModelInventoryHistoryStoreTest {
 private fun snapshot(at:Long=1)=ModelInventoryHistory.capture(at,listOf(ModelPlacementInventory.Observation("model.onnx","known location",true,ModelPlacementInventory.Status.VERIFIED)))
 private fun root(block:(File,ModelInventoryHistoryStore)->Unit){val parent=Files.createTempDirectory("inventory-history").toFile();val folder=File(parent,"private-history");try{block(folder,ModelInventoryHistoryStore(folder))}finally{parent.deleteRecursively()}}
 @Test fun missingLoadCreatesNothing()=root{folder,store->assertNull(store.load());assertFalse(folder.exists())}
 @Test fun explicitSaveRoundTripsAndAtomicallyReplaces()=root{folder,store->
  store.save(snapshot());assertEquals(snapshot().observations,store.load()!!.observations)
  store.save(snapshot(2));assertEquals(2L,store.load()!!.capturedAtMillis);assertEquals(listOf("inventory-baseline.vri"),folder.list()!!.toList())
 }
 @Test fun corruptionIsRefusedWithoutDeletingEvidence()=root{folder,store->
  store.save(snapshot());val file=File(folder,"inventory-baseline.vri");val bytes=file.readBytes();bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte();file.writeBytes(bytes)
  try{store.load();fail()}catch(_:IllegalArgumentException){};assertArrayEquals(bytes,file.readBytes())
 }
 @Test fun truncationOversizedLengthVersionAndTrailingDataFail()=root{folder,store->
  store.save(snapshot());val file=File(folder,"inventory-baseline.vri");val original=file.readBytes()
  val oversized=original.copyOf().also{it[4]=127;it[5]=-1;it[6]=-1;it[7]=-1}
  val version=original.copyOf().also{it[3]=0}
  for(data in listOf(original.copyOf(10),oversized,version,original+byteArrayOf(0))){file.writeBytes(data);try{store.load();fail()}catch(_:IllegalArgumentException){}catch(_:java.io.EOFException){}}
 }
 @Test fun foreignFilesAreNeverPruned()=root{folder,store->folder.mkdirs();val foreign=File(folder,"notes.txt").apply{writeText("keep")};store.save(snapshot());store.save(snapshot(2));assertEquals("keep",foreign.readText())}
 @Test fun symlinkBaselineIsNeverReadOrReplaced()=root{folder,store->
  folder.mkdirs();val outside=File(folder.parentFile,"outside").apply{writeText("keep")};val link=File(folder,"inventory-baseline.vri");Files.createSymbolicLink(link.toPath(),outside.toPath())
  try{store.load();fail()}catch(_:IllegalArgumentException){}
  try{store.save(snapshot());fail()}catch(_:IllegalArgumentException){}
  assertEquals("keep",outside.readText());Files.delete(link.toPath())
 }
 @Test fun destinationDirectoryFailureKeepsItsContents()=root{folder,store->
  folder.mkdirs();val target=File(folder,"inventory-baseline.vri").apply{mkdir()};val inside=File(target,"keep").apply{writeText("preserved")}
  try{store.save(snapshot());fail()}catch(_:java.io.IOException){}
  assertEquals("preserved",inside.readText());assertFalse(folder.list()!!.any{it.endsWith(".part")})
 }
 @Test fun preCancelledSaveCreatesNothing()=root{folder,store->
  try{store.save(snapshot()){true};fail()}catch(_:java.util.concurrent.CancellationException){}
  assertFalse(folder.exists())
 }
 @Test fun cancelBeforeCommitPreservesBaselineAndRemovesTemporary()=root{folder,store->
  store.save(snapshot(1))
  try{store.save(snapshot(2)){folder.list()!!.any{it.endsWith(".part")}};fail()}catch(_:java.util.concurrent.CancellationException){}
  assertEquals(1L,store.load()!!.capturedAtMillis)
  assertEquals(listOf("inventory-baseline.vri"),folder.list()!!.toList())
 }
 private fun encodedPayload(at:Long=1,count:Int=1,status:String="VERIFIED",duplicate:Boolean=false,trailing:Boolean=false):ByteArray {
  val buffer=java.io.ByteArrayOutputStream()
  java.io.DataOutputStream(buffer).use{out->
   out.writeLong(at);out.writeInt(count)
   if(count in 1..128)repeat(count){out.writeUTF("model.onnx");out.writeUTF(if(duplicate)"same" else "location$it");out.writeBoolean(true);out.writeUTF(status)}
   if(trailing)out.writeByte(0)
  }
  return buffer.toByteArray()
 }
 private fun writeEnvelope(folder:File,payload:ByteArray){
  java.io.DataOutputStream(File(folder,"inventory-baseline.vri").outputStream()).use{out->out.writeInt(0x56524931);out.writeInt(payload.size);out.write(java.security.MessageDigest.getInstance("SHA-256").digest(payload));out.write(payload)}
 }
 @Test fun checksummedButInvalidSchemaStillFails()=root{folder,store->
  folder.mkdirs()
  for(payload in listOf(encodedPayload(at=0),encodedPayload(count=129),encodedPayload(status="UNKNOWN"),encodedPayload(count=2,duplicate=true),encodedPayload(trailing=true))){
   writeEnvelope(folder,payload)
   val original=File(folder,"inventory-baseline.vri").readBytes()
   try{store.load();fail()}catch(_:IllegalArgumentException){}
   assertArrayEquals(original,File(folder,"inventory-baseline.vri").readBytes())
  }
 }
 @Test fun emptySnapshotIsValidHistoryNotMissingStore()=root{_,store->
  store.save(ModelInventoryHistory.capture(1,emptyList()))
  assertNotNull(store.load());assertTrue(store.load()!!.observations.isEmpty())
 }
 @Test fun rootSymlinkRefusedWithoutCreatingOutsideFiles()=root{folder,store->
  val outside=File(folder.parentFile,"outside").apply{mkdir()};Files.createSymbolicLink(folder.toPath(),outside.toPath())
  try{store.load();fail()}catch(_:IllegalArgumentException){}
  try{store.save(snapshot());fail()}catch(_:IllegalArgumentException){}
  assertTrue(outside.listFiles()!!.isEmpty());Files.delete(folder.toPath())
 }
}
