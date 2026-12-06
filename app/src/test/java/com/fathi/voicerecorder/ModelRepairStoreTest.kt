package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class ModelRepairStoreTest {
 private val bytes=byteArrayOf(1,2,3,4)
 private val sha=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private fun root(block:(File)->Unit){val d=Files.createTempDirectory("model-repair").toFile();try{block(d)}finally{d.deleteRecursively()}}
 @Test fun missingRestoredAndValidBytesNeverFetchAgain()=root{d->var calls=0;val store=ModelRepairStore(d);repeat(2){assertArrayEquals(bytes,store.restore("model.onnx",4,sha,{calls++;bytes.inputStream()}).bytes)};assertEquals(1,calls);assertEquals(1,d.listFiles()!!.size)}
 @Test fun invalidRegularFilePreservedExactlyBeforeReplacement()=root{d->val target=File(d,"model.onnx").apply{writeText("old custom bytes")};val r=ModelRepairStore(d).restore("model.onnx",4,sha,{bytes.inputStream()});assertEquals("old custom bytes",r.preserved!!.readText());assertArrayEquals(bytes,target.readBytes());assertEquals(2,d.listFiles()!!.size)}
 @Test fun corruptSeedCannotTouchPriorFile()=root{d->val target=File(d,"model.onnx").apply{writeText("old")};try{ModelRepairStore(d).restore("model.onnx",4,sha,{byteArrayOf(9).inputStream()});fail()}catch(_:IllegalStateException){};assertEquals("old",target.readText());assertEquals(1,d.listFiles()!!.size)}
 @Test fun linksAndDirectoriesAreNotRepairedOrFollowed()=root{d->val target=File(d,"model.onnx").apply{mkdir()};var calls=0;try{ModelRepairStore(d).restore("model.onnx",4,sha,{calls++;bytes.inputStream()});fail()}catch(_:IllegalStateException){};target.delete();val outside=File(d,"outside").apply{writeText("keep")};Files.createSymbolicLink(target.toPath(),outside.toPath());try{ModelRepairStore(d).restore("model.onnx",4,sha,{calls++;bytes.inputStream()});fail()}catch(_:IllegalStateException){};assertEquals(0,calls);assertEquals("keep",outside.readText())}
 @Test fun cancellationBeforeFetchPreservesOldBytes()=root{d->val target=File(d,"model.onnx").apply{writeText("old")};try{ModelRepairStore(d).restore("model.onnx",4,sha,{fail();bytes.inputStream()}){true};fail()}catch(_:java.util.concurrent.CancellationException){};assertEquals("old",target.readText());assertEquals(1,d.listFiles()!!.size)}
 @Test fun changedFileDuringFetchIsNotReplaced()=root{d->val target=File(d,"model.onnx").apply{writeText("old")};try{ModelRepairStore(d).restore("model.onnx",4,sha,{target.writeText("changed by owner");bytes.inputStream()});fail()}catch(_:IllegalStateException){};assertEquals("changed by owner",target.readText());assertEquals(1,d.listFiles()!!.size)}
 @Test fun exactLegacySeedIsCopiedWithoutMovingLegacy()=root{d->val legacy=File(d,"legacy.onnx").apply{writeBytes(bytes)};val destination=File(d,"new");ModelRepairStore(destination).restore("model.onnx",4,sha,{legacy.inputStream()});assertArrayEquals(bytes,legacy.readBytes());assertArrayEquals(bytes,File(destination,"model.onnx").readBytes())}
 @Test fun cancellationAfterPreservationKeepsBackupWithoutPartialModel()=root{d->val target=File(d,"model.onnx").apply{writeText("old")};var backup:File?=null
  try{ModelRepairStore(d).restore("model.onnx",4,sha,{bytes.inputStream()}){backup=d.listFiles()?.firstOrNull{it.name.contains(".preserved_")};backup!=null};fail()}catch(_:java.util.concurrent.CancellationException){}
  assertNotNull(backup);assertEquals("old",backup!!.readText());assertFalse(target.exists());assertFalse(d.listFiles()!!.any{it.name.endsWith(".part")})
 }
 @Test fun emptyCorruptModelIsPreserved()=root{d->File(d,"model.onnx").writeBytes(byteArrayOf());val r=ModelRepairStore(d).restore("model.onnx",4,sha,{bytes.inputStream()});assertEquals(0L,r.preserved!!.length());assertArrayEquals(bytes,File(d,"model.onnx").readBytes())}
 @Test fun linkedParentDirectoryCannotRedirectRepair()=root{d->val actual=File(d,"actual").apply{mkdir()};val parent=File(d,"linked");Files.createSymbolicLink(parent.toPath(),actual.toPath());try{ModelRepairStore(File(parent,"models")).restore("model.onnx",4,sha,{fail();bytes.inputStream()});fail()}catch(_:IllegalStateException){};assertTrue(actual.listFiles()!!.isEmpty())}
}
