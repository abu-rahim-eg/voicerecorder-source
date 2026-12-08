package com.fathi.voicerecorder

/** Inventory proposal from explicit read-only observations, never a migration executor. */
internal object ModelPlacementInventory {
 enum class Status{VERIFIED,MISSING,CORRUPT,UNAVAILABLE}
 /** The placement state said in words, so no enum name reaches the user. */
 fun spoken(status:Status):String=when(status){Status.VERIFIED->"verified";Status.MISSING->"missing";Status.CORRUPT->"damaged";Status.UNAVAILABLE->"cannot be read"}
 data class Observation(val artifact:String,val location:String,val authoritative:Boolean,val status:Status)
 data class Report(val rows:List<String>,val actions:List<String>)
 fun report(observations:List<Observation>):Report {
  require(observations.size<=128 && observations.all{it.artifact.isNotBlank() && it.location.isNotBlank()})
  val known=ModelStoragePolicy.installed.associateBy{it.name}
  val rows=observations.map{item->
   val pin=known[item.artifact]
   item.artifact+" at "+item.location+": "+spoken(item.status)+". "+when{
    pin==null->"Unknown artifact. Preserve for manual review."
    item.authoritative->"Authoritative observation."
    else->"Legacy or alternate observation, not an inference fallback."
   }
  }
  val actions=mutableListOf("Inventory only. No files are copied, moved, deleted, replaced or downloaded.")
  for((name,items) in observations.groupBy{it.artifact}){
   if(name !in known){actions+="Keep unknown artifact $name unchanged.";continue}
   val authority=items.filter{it.authoritative}
   if(authority.size!=1){actions+="Resolve authoritative location for $name before any migration.";continue}
   if(authority.single().status!=Status.VERIFIED)actions+="Verify or explicitly restore the authoritative $name first. Do not use alternate bytes silently."
   else {
    if(items.any{!it.authoritative && it.status in listOf(Status.VERIFIED,Status.CORRUPT)})actions+="Possible legacy duplicates for $name. Preserve them until backup, exact-byte verification and explicit cleanup approval."
    if(items.any{!it.authoritative && it.status==Status.UNAVAILABLE})actions+="Alternate location unavailable for $name. Duplicate presence is unknown; do not infer absence or approve cleanup."
   }
  }
  return Report(rows,actions)
 }
}
