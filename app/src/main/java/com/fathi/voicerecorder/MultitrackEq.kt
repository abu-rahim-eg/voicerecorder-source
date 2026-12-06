package com.fathi.voicerecorder

/** Explicit render plan, persisted in project v3 and edited through project-only snapshots.
 * Stateful ordinary EQ only: region mute needs a latency-aware adapter and is refused here. */
internal data class MultitrackEq(val clips:Map<String,EqSnapshot> = emptyMap(),
 val tracks:Map<String,EqSnapshot> = emptyMap(),val master:EqSnapshot?=null) {
 fun validate(project:MultitrackProject) {
  require(clips.keys.all{id->project.tracks.any{t->t.clips.any{it.id==id}}} && tracks.keys.all{id->project.tracks.any{it.id==id}}) {"Unknown EQ routing target"}
  for(snapshot in clips.values+tracks.values+listOfNotNull(master)) {
   EqSnapshot.decode(snapshot.encode())
   require(snapshot.bypass || snapshot.bands.all{it.regionAudible}) {"Region mute needs a latency-aware multitrack adapter"}
  }
 }
 internal fun chain(snapshot:EqSnapshot?,channels:Int,rate:Int):EqChain?=snapshot?.let {
  val engine=EqEngine();EqSnapshot.decode(it.encode()).applyTo(engine)
  EqChain(engine).also{it.prepare(channels,rate)}
 }
}
