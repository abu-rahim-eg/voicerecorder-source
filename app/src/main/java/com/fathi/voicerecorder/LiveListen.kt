package com.fathi.voicerecorder

/** What the live player plays. Listening only: the saved project and every render or export are never changed by this. */
internal object LiveListen {
 /** Unchecked "Hear with filter effect" wins over any bypass: all filter lists are left out. Otherwise the chosen
  * filters are bypassed one by one. */
 fun effective(p:MultitrackProject,hearWithFilters:Boolean,bypassedItemIds:Set<String>):MultitrackProject {
  if(!hearWithFilters)return if(p.effects.isEmpty)p else p.copy(effects=MultitrackEffects())
  if(bypassedItemIds.isEmpty())return p
  fun f(c:OrderedAudioEffects)=c.copy(items=c.items.map{if(it.id in bypassedItemIds)it.copy(bypass=true) else it})
  val e=p.effects
  return p.copy(effects=e.copy(clips=e.clips.mapValues{f(it.value)},tracks=e.tracks.mapValues{f(it.value)},master=f(e.master)))
 }
}
