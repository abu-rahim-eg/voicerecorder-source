package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.security.MessageDigest
class UriSaveAsNewExecutorTest{
 private val audio="memory-only fixture".toByteArray()
 private fun plan()=UriSaveAsNewPlan("content://source/a","Original.wav",audio.size.toLong(),MessageDigest.getInstance("SHA-256").digest(audio).joinToString(""){"%02x".format(it)},"content://new/tree","Separate.wav")
 private inner class Fake:UriSaveAsNewExecutor.Documents{
  var source=audio.copyOf();var target=ByteArrayOutputStream();var creates=0;var collision=false;var inventoryOverride:UriNewDocumentOwnership.Inventory?=null;var inventoryHook:()->Unit={};var wrongId=false;var corruptRead=false;val phases=mutableListOf<UriSaveAsNewExecutor.Phase>()
  override fun openSource(uri:String)=ByteArrayInputStream(source)
  override fun inventory(tree:String):UriNewDocumentOwnership.Inventory {inventoryHook();return inventoryOverride ?: UriNewDocumentOwnership.Inventory(emptySet(),if(collision)setOf(plan().destinationName)else emptySet())}
  override fun createOwnedNew(tree:String,name:String):UriNewDocumentOwnership.Created{creates++;return UriNewDocumentOwnership.Created(if(wrongId)plan().sourceUri else "content://new/owned","new-id",name,0)}
  override fun openNewOutput(uri:String):OutputStream=target
  override fun openNewInput(uri:String):InputStream=ByteArrayInputStream(if(corruptRead)byteArrayOf(0)else target.toByteArray())
  override fun journal(phase:UriSaveAsNewExecutor.Phase,uri:String?){phases.add(phase)}
 }
 @Test fun memoryOnlySuccessKeepsOriginalAndChecksDestination(){val f=Fake();val r=UriSaveAsNewExecutor.execute(plan(),f);assertEquals("content://new/owned",r.destinationUri);assertArrayEquals(audio,f.source);assertArrayEquals(audio,f.target.toByteArray());assertEquals(1,f.creates);assertEquals(UriSaveAsNewExecutor.Phase.VERIFIED,f.phases.last())}
 @Test fun durableAdapterRecordsMemoryOnlyTransaction(){val fake=Fake();val phases=UriTransactionJournal(java.nio.file.Files.createTempDirectory("uri-executor-journal").toFile(),plan());UriSaveAsNewExecutor.execute(plan(),JournaledUriDocuments(fake,phases));assertEquals(UriSaveAsNewExecutor.Phase.VERIFIED,phases.list().last().phase);assertArrayEquals(audio,fake.source);assertTrue(fake.phases.isEmpty())}
 @Test fun changedSourceRefusedBeforeCreate(){val f=Fake();f.source=byteArrayOf(0);try{UriSaveAsNewExecutor.execute(plan(),f);fail()}catch(_:IllegalStateException){};assertEquals(0,f.creates)}
 @Test fun collisionsAndReusedIdentityNeverWrite(){for(reuse in listOf(false,true)){val f=Fake();f.collision=!reuse;f.wrongId=reuse;try{UriSaveAsNewExecutor.execute(plan(),f);fail()}catch(_:Exception){};assertEquals(0,f.target.size());assertEquals(UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN,f.phases.last())}}
 @Test fun failedReadbackStaysUncertainWithoutDeleteOrRetry(){val f=Fake();f.corruptRead=true;try{UriSaveAsNewExecutor.execute(plan(),f);fail()}catch(_:IllegalStateException){};assertEquals(1,f.creates);assertArrayEquals(audio,f.source);assertEquals(UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN,f.phases.last())}
 @Test fun cancelledBeforeStartHasNoEffects(){val f=Fake();try{UriSaveAsNewExecutor.execute(plan(),f){true};fail()}catch(_:java.util.concurrent.CancellationException){};assertEquals(0,f.creates);assertTrue(f.phases.isEmpty())}
 @Test fun oversizedOrInvalidInventoryNeverCreatesDestination(){
  for(inventory in listOf(UriNewDocumentOwnership.Inventory((0..10000).map {"id$it"}.toSet(),emptySet()),UriNewDocumentOwnership.Inventory(setOf(""),emptySet()),UriNewDocumentOwnership.Inventory(emptySet(),setOf("bad\nname")))) {
   val f=Fake();f.inventoryOverride=inventory
   try {UriSaveAsNewExecutor.execute(plan(),f);fail()}catch(_:IllegalArgumentException){}
   assertEquals(0,f.creates);assertArrayEquals(audio,f.source);assertEquals(UriSaveAsNewExecutor.Phase.FAILED_UNCERTAIN,f.phases.last())
  }
 }
 @Test fun cancellationDuringInventoryIsCheckedBeforeCreate(){
  val f=Fake();var cancelled=false;f.inventoryHook={cancelled=true}
  try {UriSaveAsNewExecutor.execute(plan(),f){cancelled};fail()}catch(_:java.util.concurrent.CancellationException){}
  assertEquals(0,f.creates);assertEquals(0,f.target.size());assertArrayEquals(audio,f.source)
 }

}
