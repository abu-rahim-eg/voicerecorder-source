package com.fathi.voicerecorder

/** Local metadata only. Never verifies a provider, creates/deletes a URI, or retries publication. */
internal object PrimaryRegistryReconciliation {
 data class Result(val registeredJournalIds:List<String>,val unresolved:List<String>)
 fun inspect(registry:PrimaryCaptureRegistry.Page,journal:PrimaryPublicationJournal.Page):Result{
  require(registry.unreadable==0 && journal.unreadable==0){"Unreadable primary metadata; reconciliation refused"}
  val byId=registry.entries.associateBy{it.id};require(byId.size==registry.entries.size)
  val repair=mutableListOf<String>();val unresolved=mutableListOf<String>()
  for(p in journal.entries){
   val r=byId[p.id]
   val matches=r!=null && r.uri==p.uri && r.name==p.name && r.bytes==p.bytes && r.sha256==p.sha && r.recoveryPath==p.source
   when(p.phase){
    PrimaryPublicationJournal.Phase.VERIFIED->if(matches)repair.add(p.id)else unresolved.add(p.id)
    PrimaryPublicationJournal.Phase.REGISTERED->if(!matches)unresolved.add(p.id)
    else->unresolved.add(p.id)
   }
  }
  val journalIds=journal.entries.map{it.id}.toSet();registry.entries.filter{it.id !in journalIds}.forEach{unresolved.add(it.id)}
  return Result(repair,unresolved.distinct())
 }
 /** Re-read exact records immediately before each local-only phase update. */
 fun repair(registry:PrimaryCaptureRegistry,journal:PrimaryPublicationJournal):Result{
  val initial=inspect(registry.list(),journal.list());val repaired=mutableListOf<String>()
  for(id in initial.registeredJournalIds){val current=inspect(registry.list(),journal.list());if(id !in current.registeredJournalIds)continue
   val p=journal.list().entries.single{it.id==id};journal.advance(id,PrimaryPublicationJournal.Phase.REGISTERED,p.uri);repaired.add(id)
  }
  val after=inspect(registry.list(),journal.list());return Result(repaired,after.unresolved)
 }
}
