package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
class UriTransactionJournalTest{
 private fun plan()=UriSaveAsNewPlan("content://s/a","old.wav",1,"a".repeat(64),"content://t/a","new.wav")
 @Test fun phasesPersistForSamePlan(){val dir=Files.createTempDirectory("uri-transaction").toFile();val j=UriTransactionJournal(dir,plan());j.append(UriSaveAsNewExecutor.Phase.PREPARED,null);j.append(UriSaveAsNewExecutor.Phase.CREATED,"content://new");j.append(UriSaveAsNewExecutor.Phase.WRITTEN,"content://new");j.append(UriSaveAsNewExecutor.Phase.VERIFIED,"content://new");assertEquals(4,UriTransactionJournal(dir,plan()).list().size)}
 @Test fun changedPlanUriAndSkippedPhaseRefused(){val dir=Files.createTempDirectory("uri-journal-refuse").toFile();val j=UriTransactionJournal(dir,plan());j.append(UriSaveAsNewExecutor.Phase.PREPARED,null);try{j.append(UriSaveAsNewExecutor.Phase.WRITTEN,"content://new");fail()}catch(_:IllegalStateException){};j.append(UriSaveAsNewExecutor.Phase.CREATED,"content://new");try{j.append(UriSaveAsNewExecutor.Phase.WRITTEN,"content://other");fail()}catch(_:IllegalArgumentException){};try{UriTransactionJournal(dir,plan().copy(destinationName="other.wav")).list();fail()}catch(_:IllegalArgumentException){};assertEquals(2,j.list().size)}
 @Test fun failedTransactionIsTerminalAndRetainsBreadcrumb(){val j=UriTransactionJournal(Files.createTempDirectory("uri-failed").toFile(),plan());j.append(UriSaveAsNewExecutor.Phase.PREPARED,null);j.append(UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN,"content://unknown-new");try{j.append(UriSaveAsNewExecutor.Phase.CREATED,"content://again");fail()}catch(_:IllegalStateException){};assertEquals(UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN,j.list().last().phase)}
}
