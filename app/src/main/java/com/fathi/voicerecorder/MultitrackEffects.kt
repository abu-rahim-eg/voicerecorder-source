package com.fathi.voicerecorder

/** Each target owns a separate ordered list. Empty lists are omitted when saved. */
internal data class MultitrackEffects(val clips:Map<String,OrderedAudioEffects> = emptyMap(),val tracks:Map<String,OrderedAudioEffects> = emptyMap(),val master:OrderedAudioEffects=OrderedAudioEffects()) {
 fun validate(p:MultitrackProject){
  require(clips.size<=10000 && tracks.size<=256)
  require(clips.keys.all{id->p.tracks.any{t->t.clips.any{it.id==id}}} && tracks.keys.all{id->p.tracks.any{it.id==id}}){"Unknown filter target"}
 }
 val isEmpty:Boolean get()=clips.values.all{it.items.isEmpty()} && tracks.values.all{it.items.isEmpty()} && master.items.isEmpty()
}
