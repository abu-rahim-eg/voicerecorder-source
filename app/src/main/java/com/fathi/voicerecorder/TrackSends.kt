package com.fathi.voicerecorder

import kotlin.math.pow

/** REAPER-style sends. Any track can receive sends and so acts as a bus. A sending track keeps its own clips, gain, pan and EQ,
 * and the send takes the signal after those (post-fader), at its own level in dB. A bus cannot send onward, and a sender cannot be a bus.
 * Up to 16 buses. The sender may also keep playing to the master (default yes). Project decisions only, no audio is changed. */
internal object TrackSends {
 const val MAX_BUSES=16
 const val MIN_DB=-60.0
 const val MAX_DB=12.0
 data class Send(val targetId:String,val levelDb:Double=0.0)

 fun busIds(p:MultitrackProject):Set<String> = p.tracks.flatMap{t->t.sends.map{it.targetId}}.toSet()

 fun validateAll(p:MultitrackProject){
  val ids=p.tracks.map{it.id}.toSet();val buses=busIds(p)
  require(buses.size<=MAX_BUSES){"At most $MAX_BUSES buses"}
  for(t in p.tracks){
   require(t.sends.map{it.targetId}.distinct().size==t.sends.size){"Duplicate send on a track"}
   for(s in t.sends){
    require(s.targetId in ids){"Send target is missing"}
    require(s.targetId!=t.id){"A track cannot send to itself"}
    require(s.levelDb.isFinite() && s.levelDb in MIN_DB..MAX_DB){"Send level must be between -60 and 12 dB"}
   }
   if(t.sends.isNotEmpty())require(t.id !in buses){"A bus cannot send to another bus"}
  }
 }

 /** Senders first, buses after, original order inside each group. */
 fun processingOrder(p:MultitrackProject):List<MultitrackProject.Track>{
  val buses=busIds(p);return p.tracks.filter{it.id !in buses}+p.tracks.filter{it.id in buses}
 }

 /** Audible tracks, plus every unmuted bus that an audible sender feeds, so soloing a sender still lets you hear its bus. */
 fun audibleWithBuses(p:MultitrackProject):Set<String>{
  val base=p.audibleTrackIds();val byId=p.tracks.associateBy{it.id}
  val fed=p.tracks.filter{it.id in base}.flatMap{it.sends}.map{it.targetId}.filter{byId[it]?.muted==false}
  val soloed=p.tracks.any{it.solo}
  return if(soloed)base+fed else base
 }

 private fun track(p:MultitrackProject,id:String)=requireNotNull(p.tracks.firstOrNull{it.id==id}){"Unknown track"}
 private fun name(p:MultitrackProject,id:String)=track(p,id).name
 private fun edit(p:MultitrackProject,id:String,f:(MultitrackProject.Track)->MultitrackProject.Track):MultitrackProject{
  track(p,id);return p.copy(tracks=p.tracks.map{if(it.id==id)f(it) else it})
 }
 /** Tracks that may receive a send from [fromId] right now: not itself, not already a destination, not a track that sends,
  * nothing at all when [fromId] is itself a bus, and only existing buses once all 16 are in use. */
 fun validDestinations(p:MultitrackProject,fromId:String):List<MultitrackProject.Track>{
  val from=track(p,fromId);val buses=busIds(p)
  if(fromId in buses)return emptyList()
  return p.tracks.filter{t->t.id!=fromId && from.sends.none{it.targetId==t.id} && t.sends.isEmpty() && (t.id in buses || buses.size<MAX_BUSES)}
 }
 fun whyNoDestinations(p:MultitrackProject,fromId:String):String{
  val from=track(p,fromId)
  return if(fromId in busIds(p))from.name+" is a bus, and a bus cannot send to another bus"
  else if(p.tracks.size<2)"Add another track first"
  else "No other track can receive from "+from.name+" right now: each is either already a destination, sends to something itself, or all $MAX_BUSES buses are used"
 }
 fun addSend(p:MultitrackProject,fromId:String,toId:String,levelDb:Double=0.0):MultitrackProject{
  val from=track(p,fromId);track(p,toId)
  require(fromId!=toId){"A track cannot send to itself"}
  require(from.sends.none{it.targetId==toId}){name(p,fromId)+" already sends to "+name(p,toId)}
  require(fromId !in busIds(p)){name(p,fromId)+" is a bus, and a bus cannot send to another bus"}
  require(track(p,toId).sends.isEmpty()){name(p,toId)+" already sends to other tracks, so it cannot be a bus"}
  require(toId in busIds(p) || busIds(p).size<MAX_BUSES){"All $MAX_BUSES buses are in use"}
  return edit(p,fromId){it.copy(sends=it.sends+Send(toId,levelDb))}.also{it.validate()}
 }
 fun removeSend(p:MultitrackProject,fromId:String,toId:String):MultitrackProject{
  require(track(p,fromId).sends.any{it.targetId==toId}){"No such send"}
  return edit(p,fromId){it.copy(sends=it.sends.filterNot{s->s.targetId==toId})}
 }
 fun setLevel(p:MultitrackProject,fromId:String,toId:String,levelDb:Double):MultitrackProject{
  require(levelDb.isFinite() && levelDb in MIN_DB..MAX_DB){"Send level must be between -60 and 12 dB"}
  require(track(p,fromId).sends.any{it.targetId==toId}){"No such send"}
  return edit(p,fromId){it.copy(sends=it.sends.map{s->if(s.targetId==toId)s.copy(levelDb=levelDb) else s})}
 }
 fun setToMaster(p:MultitrackProject,fromId:String,on:Boolean)=edit(p,fromId){it.copy(toMaster=on)}

 fun describe(p:MultitrackProject,id:String):String{
  val t=track(p,id);val parts=ArrayList<String>()
  if(t.sends.isNotEmpty())parts+="sends to "+t.sends.joinToString(", "){name(p,it.targetId)+" at "+String.format(java.util.Locale.US,"%.1f",it.levelDb)+" decibels"}
  val feeders=p.tracks.filter{f->f.sends.any{it.targetId==id}}
  if(feeders.isNotEmpty())parts+="is a bus fed by "+feeders.joinToString(", "){it.name}
  if(parts.isEmpty())parts+="has no sends and is not a bus"
  if(t.sends.isNotEmpty())parts+=if(t.toMaster)"also plays to the master" else "does not play to the master"
  return t.name+" "+parts.joinToString(". ")
 }
 fun summary(p:MultitrackProject):String{
  val buses=busIds(p)
  return if(buses.isEmpty())"No buses. ${MAX_BUSES} available." else buses.size.toString()+" of $MAX_BUSES buses: "+p.tracks.filter{it.id in buses}.joinToString(". "){describe(p,it.id)}
 }
 fun dbToGain(db:Double)=10.0.pow(db/20)
}
