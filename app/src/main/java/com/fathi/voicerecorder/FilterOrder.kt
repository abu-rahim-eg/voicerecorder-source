package com.fathi.voicerecorder

/** Pure ordering helpers for a filter list. Numbers are 1-based positions and always follow the list order. */
internal object FilterOrder {
 /** Moves every selected filter one step up (direction -1) or down (+1), keeping their relative order.
  * Returns null when the move is not possible (a selected filter is already at that end, or nothing is selected). */
 fun moveSelected(chain:OrderedAudioEffects,selected:Set<String>,direction:Int):OrderedAudioEffects? {
  require(direction==-1 || direction==1)
  val items=chain.items
  if(selected.isEmpty() || selected.any{id->items.none{it.id==id}})return null
  val indices=items.indices.filter{items[it].id in selected}
  if(direction<0 && indices.first()==0)return null
  if(direction>0 && indices.last()==items.lastIndex)return null
  val out=items.toMutableList()
  val order=if(direction<0)indices else indices.reversed()
  for(i in order){val item=out.removeAt(i);out.add(i+direction,item)}
  return chain.copy(items=out)
 }
 /** Adds one filter right before or right after an existing one. */
 fun insertNextTo(chain:OrderedAudioEffects,anchorId:String,kind:OrderedAudioEffects.Kind,before:Boolean):OrderedAudioEffects {
  val at=chain.items.indexOfFirst{it.id==anchorId};require(at>=0){"Unknown filter"}
  val added=chain.add(listOf(kind));val item=added.items.last()
  val rest=added.items.dropLast(1).toMutableList();rest.add(if(before)at else at+1,item)
  return added.copy(items=rest)
 }
 fun numberOf(chain:OrderedAudioEffects,id:String):Int=chain.items.indexOfFirst{it.id==id}+1
 fun label(chain:OrderedAudioEffects,id:String):String{val n=numberOf(chain,id);require(n>0);return n.toString()+". "+chain.items[n-1].kind.label}
 /** "Equalizer" when it is the only one, "Equalizer 2" for the second copy of the same filter. The position is spoken separately. */
 fun copyLabel(chain:OrderedAudioEffects,id:String):String{
  val at=chain.items.indexOfFirst{it.id==id}
  require(at>=0){"Unknown filter"}
  val item=chain.items[at]
  if(chain.items.count{it.kind==item.kind}<2)return item.kind.label
  val copy=chain.items.take(at+1).count{it.kind==item.kind}
  return if(copy==1)item.kind.label else item.kind.label+" "+copy
 }
 /** Every filter in the order it logically runs, so the add list opens in that order and never in declaration order. */
 fun orderedKinds():List<OrderedAudioEffects.Kind> = OrderedAudioEffects.Kind.values().sortedBy{OrderedAudioEffects.rank(it)}
 /** One line per filter: position first, then the fixed copy name. */
 fun numbered(chain:OrderedAudioEffects):List<String> = chain.items.mapIndexed{i,it->(i+1).toString()+". "+copyLabel(chain,it.id)+if(it.bypass)", bypassed" else ""}
 /** Spoken result after a move, for example "Compressor is now number 2 of 5". */
 fun announceMove(chain:OrderedAudioEffects,ids:Set<String>):String {
  val total=chain.items.size
  val moved=chain.items.mapIndexedNotNull{i,it->if(it.id in ids)(i+1) to copyLabel(chain,it.id) else null}
  return if(moved.size==1)moved[0].second+" is now number "+moved[0].first+" of "+total
  else moved.size.toString()+" filters moved. Now numbers "+moved.joinToString(", "){it.first.toString()}+" of "+total
 }
}
