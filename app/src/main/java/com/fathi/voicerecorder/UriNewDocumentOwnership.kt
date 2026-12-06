package com.fathi.voicerecorder

/** Evidence a real provider adapter must obtain before exposing a new write handle.
 * Data validation does not authenticate a provider or prove it told the truth. */
internal object UriNewDocumentOwnership{
 data class Inventory(val documentIds:Set<String>,val displayNames:Set<String>)
 data class Created(val uri:String,val documentId:String,val displayName:String?,val bytes:Long?)
 fun validateInventory(plan:UriSaveAsNewPlan,before:Inventory){
  plan.validate();require(before.documentIds.size<=10000 && before.displayNames.size<=10000)
  require(before.documentIds.all {it.isNotBlank() && it.length<=8192 && it.none {c->c.code<32}})
  require(before.displayNames.all {it.isNotBlank() && it.length<=1024 && it.none {c->c.code<32}})
  check(plan.destinationName !in before.displayNames){"Reviewed destination name already exists"}
 }
 fun validate(plan:UriSaveAsNewPlan,before:Inventory,created:Created){
  validateInventory(plan,before)
  check(created.uri.startsWith("content://") && created.uri!=plan.sourceUri && created.uri.length<=8192 && created.uri.none{it.code<32}){"Invalid or reused destination URI"}
  check(created.documentId.isNotBlank() && created.documentId.length<=8192 && created.documentId !in before.documentIds){"Provider returned an existing or invalid document identity"}
  check(created.displayName==plan.destinationName && created.bytes==0L){"Provider did not prove the exact new empty destination"}
 }
}
