package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.util.UUID
class PrimaryRegistryReconciliationTest{
 private val id=UUID.randomUUID().toString()
 private fun p(phase:PrimaryPublicationJournal.Phase)=PrimaryPublicationJournal.Entry(id,phase,"content://tree","/private/new.wav","new.wav",100,"a".repeat(64),1,if(phase==PrimaryPublicationJournal.Phase.PENDING)"" else "content://new")
 private fun r()=PrimaryCaptureRegistry.Entry(id,"content://new","new.wav",100,"a".repeat(64),2,"/private/new.wav")
 @Test fun exactVerifiedRegistryCommitCanRepairJournalOnly(){val registry=PrimaryCaptureRegistry(Files.createTempDirectory("primary-r").toFile());val journal=PrimaryPublicationJournal(Files.createTempDirectory("primary-j").toFile());journal.start(p(PrimaryPublicationJournal.Phase.PENDING));journal.advance(id,PrimaryPublicationJournal.Phase.CREATED,"content://new");journal.advance(id,PrimaryPublicationJournal.Phase.VERIFIED,"content://new");registry.append(r());assertEquals(listOf(id),PrimaryRegistryReconciliation.repair(registry,journal).registeredJournalIds);assertEquals(PrimaryPublicationJournal.Phase.REGISTERED,journal.list().entries.single().phase);assertTrue(PrimaryRegistryReconciliation.repair(registry,journal).registeredJournalIds.isEmpty())}
 @Test fun missingOrConflictingRegistryNeverInventsRegistration(){for(entries in listOf(emptyList(),listOf(r().copy(sha256="b".repeat(64))))){val result=PrimaryRegistryReconciliation.inspect(PrimaryCaptureRegistry.Page(entries,0),PrimaryPublicationJournal.Page(listOf(p(PrimaryPublicationJournal.Phase.VERIFIED)),0));assertTrue(result.registeredJournalIds.isEmpty());assertEquals(listOf(id),result.unresolved)}}
 @Test fun createdAndPendingStayUnresolvedEvenWithRegistry(){for(phase in listOf(PrimaryPublicationJournal.Phase.PENDING,PrimaryPublicationJournal.Phase.CREATED)){val result=PrimaryRegistryReconciliation.inspect(PrimaryCaptureRegistry.Page(listOf(r()),0),PrimaryPublicationJournal.Page(listOf(p(phase)),0));assertTrue(result.registeredJournalIds.isEmpty());assertEquals(listOf(id),result.unresolved)}}
 @Test fun unreadableMetadataRefusesReconciliation(){try{PrimaryRegistryReconciliation.inspect(PrimaryCaptureRegistry.Page(listOf(r()),1),PrimaryPublicationJournal.Page(emptyList(),0));fail()}catch(_:IllegalArgumentException){}}
}
