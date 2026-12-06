package com.fathi.voicerecorder

import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class StoredDirectoryFilesTest {
 private fun inRoot(block:(File)->Unit) { val root=Files.createTempDirectory("stored-directory").toFile();try{block(root)}finally{root.deleteRecursively()} }
 private fun refused(block:()->Unit) { try{block();fail("Expected unavailable store")}catch(_:IOException){} }
 @Test fun neverCreatedStoreIsEmptyWithoutCreatingAnything()=inRoot{root->val dir=File(root,"missing");assertTrue(StoredDirectoryFiles.list(dir).isEmpty());assertFalse(dir.exists())}
 @Test fun emptyReadableStoreAndExistingContentsAreKept()=inRoot{root->assertTrue(StoredDirectoryFiles.list(root).isEmpty());val f=File(root,"keep").apply{writeText("keep")};assertEquals(listOf(f),StoredDirectoryFiles.list(root).toList());assertEquals("keep",f.readText())}
 @Test fun failedListingAndNonDirectoryAreNotEmpty()=inRoot{root->refused{StoredDirectoryFiles.list(root){null}};val f=File(root,"file").apply{writeText("keep")};refused{StoredDirectoryFiles.list(f)};assertEquals("keep",f.readText())}
 @Test fun linkedAndDanglingStoreDirectoriesAreRejected()=inRoot{root->val link=File(root,"link");Files.createSymbolicLink(link.toPath(),File(root,"missing").toPath());refused{StoredDirectoryFiles.list(link)};assertTrue(Files.isSymbolicLink(link.toPath()));link.delete();Files.createSymbolicLink(link.toPath(),root.toPath());refused{StoredDirectoryFiles.list(link)}}
 @Test fun journalHistoryAndPresetCallersSurfaceUnavailableStores()=inRoot{root->
  val file=File(root,"not-directory").apply{writeText("keep")}
  refused{PrimaryCaptureRegistry(file).list()};refused{PrimaryPublicationJournal(file).list()}
  val plan=UriSaveAsNewPlan("content://s/a","old.wav",1,"a".repeat(64),"content://t/a","new.wav")
  refused{UriTransactionJournal(file,plan).list()};refused{CaptureEvidenceHistory(file).list()};refused{EqPresets(file).list()}
  assertEquals("keep",file.readText())
 }
}
