package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class UriNewDocumentOwnershipTest{
 private fun plan()=UriSaveAsNewPlan("content://source/a","old.wav",1,"a".repeat(64),"content://tree/a","new.wav")
 @Test fun exactNewEmptyIdentityAccepted(){UriNewDocumentOwnership.validate(plan(),UriNewDocumentOwnership.Inventory(setOf("old"),setOf("old.wav")),UriNewDocumentOwnership.Created("content://tree/new","new","new.wav",0))}
 @Test fun reusedIdRenameUnknownSizeAndCollisionRejected(){val before=UriNewDocumentOwnership.Inventory(setOf("old"),setOf("old.wav"));val good=UriNewDocumentOwnership.Created("content://tree/new","new","new.wav",0);for(c in listOf(good.copy(documentId="old"),good.copy(displayName="new (1).wav"),good.copy(bytes=null),good.copy(bytes=1),good.copy(uri=plan().sourceUri))){try{UriNewDocumentOwnership.validate(plan(),before,c);fail()}catch(_:IllegalStateException){}};try{UriNewDocumentOwnership.validate(plan(),before.copy(displayNames=setOf("new.wav")),good);fail()}catch(_:IllegalStateException){}}
}
