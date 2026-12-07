package com.fathi.voicerecorder

import android.content.Context

/** The short list of favorite filters shown as quick buttons. Pure list logic, no UI. */
internal object QuickFilters {
 const val MAX=12
 /** No rate-locked neural filter here: a quick button must never refuse on a recording the app itself made. */
 val DEFAULT:List<OrderedAudioEffects.Kind> = listOf(
  OrderedAudioEffects.Kind.MULTIBAND,OrderedAudioEffects.Kind.NOISE_GATE,OrderedAudioEffects.Kind.NORMALIZE,OrderedAudioEffects.Kind.GAPS,
  OrderedAudioEffects.Kind.ROOM,OrderedAudioEffects.Kind.EQ,OrderedAudioEffects.Kind.SATURATION,OrderedAudioEffects.Kind.LIMITER)
 /** The same list trimmed to what the compatibility gate accepts for a file of this rate and channel count, so a quick button never refuses. Unknown size leaves the list unchanged. */
 fun usable(list:List<OrderedAudioEffects.Kind>,rate:Int?,channels:Int?):List<OrderedAudioEffects.Kind>{
  if(rate==null || channels==null || rate !in 8000..192000 || channels !in 1..2)return list
  val key=Triple(list,rate,channels);usableCache[key]?.let{return it}
  val kept=list.filter{kind->OrderedEffectsCompatibility.issues(OrderedAudioEffects(listOf(OrderedAudioEffects.Item("quick_"+kind.name.lowercase(),kind))),rate,channels).isEmpty()}
  if(usableCache.size>64)usableCache.clear()
  usableCache[key]=kept;return kept
 }
 private val usableCache=mutableMapOf<Triple<List<OrderedAudioEffects.Kind>,Int,Int>,List<OrderedAudioEffects.Kind>>()
 fun validate(list:List<OrderedAudioEffects.Kind>){require(list.size<=MAX){"At most "+MAX+" quick filters"};require(list.distinct().size==list.size){"A filter can be in the quick list once"}}
 fun add(list:List<OrderedAudioEffects.Kind>,kind:OrderedAudioEffects.Kind):List<OrderedAudioEffects.Kind>{require(kind !in list){kind.label+" is already in the quick list"};return (list+kind).also{validate(it)}}
 fun remove(list:List<OrderedAudioEffects.Kind>,kind:OrderedAudioEffects.Kind)=list.filterNot{it==kind}
 fun move(list:List<OrderedAudioEffects.Kind>,kind:OrderedAudioEffects.Kind,direction:Int):List<OrderedAudioEffects.Kind>{
  require(direction==-1 || direction==1);val at=list.indexOf(kind);require(at>=0);val to=at+direction;require(to in list.indices)
  val out=list.toMutableList();out.removeAt(at);out.add(to,kind);return out}
 fun encode(list:List<OrderedAudioEffects.Kind>):String=list.joinToString(","){it.name}
 /** Unknown names are skipped so a newer or damaged value never breaks the screen. Duplicates and overflow are dropped. */
 fun decode(text:String?):List<OrderedAudioEffects.Kind>{
  if(text==null)return DEFAULT
  val kinds=text.split(",").mapNotNull{n->OrderedAudioEffects.Kind.values().firstOrNull{it.name==n.trim()}}.distinct().take(MAX)
  return kinds
 }
 /** Words for search: label plus group name. */
 fun matches(kind:OrderedAudioEffects.Kind,query:String):Boolean{val q=query.trim().lowercase();return q.isEmpty() || q.split(" ").filter{it.isNotEmpty()}.all{(kind.label+" "+kind.category.label).lowercase().contains(it)}}
 /** Time-changing kinds. They are allowed on a track, but a clip with fades refuses them (MultitrackEffectsRender). */
 fun changesLength(kind:OrderedAudioEffects.Kind)=kind in setOf(OrderedAudioEffects.Kind.DELETE,OrderedAudioEffects.Kind.GAPS,OrderedAudioEffects.Kind.TRIM,OrderedAudioEffects.Kind.CROSSFADE,OrderedAudioEffects.Kind.TEMPO_PITCH)
}

/** Global default list used by tracks that have no list of their own. */
internal class QuickFiltersStore(context:Context){
 private val p=context.applicationContext.getSharedPreferences("quick_filters",Context.MODE_PRIVATE)
 fun load():List<OrderedAudioEffects.Kind> = QuickFilters.decode(p.getString("default",null))
 fun save(list:List<OrderedAudioEffects.Kind>){QuickFilters.validate(list);p.edit().putString("default",QuickFilters.encode(list)).apply()}
 fun resetToOriginalDefault(){p.edit().remove("default").apply()}
}
