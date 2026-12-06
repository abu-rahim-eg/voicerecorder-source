package com.fathi.voicerecorder

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/** Source-only transaction coordinator. No Android/provider adapter or UI call site exists.
 * Tests use in-memory fake documents only. The caller must separately establish user authority.
 * A failed transaction never deletes an uncertain object or retries creation automatically. */
internal object UriSaveAsNewExecutor {
 interface Documents {
  fun openSource(uri:String):InputStream
  /** Must inventory collision, create exactly one new object, prove new ID/exact name/zero
   * length and persist its identity before returning. Refuse provider renaming/reuse. */
  fun inventory(tree:String):UriNewDocumentOwnership.Inventory
  fun createOwnedNew(tree:String,name:String):UriNewDocumentOwnership.Created
  fun openNewOutput(uri:String):OutputStream
  fun openNewInput(uri:String):InputStream
  /** Persist phase/URI durably. Must not mutate source or provider objects. */
  fun journal(phase:Phase,uri:String?)
 }
 enum class Phase{PREPARED,CREATED,WRITTEN,VERIFIED,FAILED_UNCERTAIN}
 data class Result(val destinationUri:String,val bytes:Long,val sha256:String)
 fun execute(plan:UriSaveAsNewPlan,documents:Documents,cancelled:()->Boolean={false}):Result{
  plan.validate();fun checkCancel(){if(cancelled())throw CancellationException("Save-as-new cancelled")}
  fun checkStream(input:InputStream,output:OutputStream?=null){
   input.use{source->val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(65536);var bytes=0L;var empty=0
    while(true){checkCancel();val n=source.read(buffer);if(n<0)break;if(n==0){check(++empty<=16){"Document read made no progress"};continue};empty=0;check(n.toLong()<=plan.sourceBytes-bytes){"Document exceeds reviewed size"};digest.update(buffer,0,n);output?.write(buffer,0,n);bytes+=n}
    check(bytes==plan.sourceBytes && digest.digest().joinToString(""){"%02x".format(it)}==plan.sourceSha){"Document does not match reviewed source"}
   }
  }
  checkCancel();checkStream(documents.openSource(plan.sourceUri));documents.journal(Phase.PREPARED,null);var made:String?=null
  try{
   checkCancel();val inventory=documents.inventory(plan.destinationTree);UriNewDocumentOwnership.validateInventory(plan,inventory);checkCancel();val candidate=documents.createOwnedNew(plan.destinationTree,plan.destinationName);made=candidate.uri;UriNewDocumentOwnership.validate(plan,inventory,candidate);val created=candidate.uri;documents.journal(Phase.CREATED,created)
   checkCancel();documents.openNewOutput(created).use{out->checkStream(documents.openSource(plan.sourceUri),out);out.flush()};documents.journal(Phase.WRITTEN,created)
   checkStream(documents.openNewInput(created));checkStream(documents.openSource(plan.sourceUri));checkCancel();documents.journal(Phase.VERIFIED,created)
   return Result(created,plan.sourceBytes,plan.sourceSha)
  }catch(t:Throwable){try{documents.journal(Phase.FAILED_UNCERTAIN,made)}catch(journalFailure:Throwable){t.addSuppressed(journalFailure)};throw t}
 }
}
