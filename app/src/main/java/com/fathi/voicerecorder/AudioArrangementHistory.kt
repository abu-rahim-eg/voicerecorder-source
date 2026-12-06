package com.fathi.voicerecorder

/** Bounded session history with exact selection restoration. Not persistent or unlimited. */
internal class AudioArrangementHistory(initial:AudioEditList,selection:Int=0,private val capacity:Int=100) {
 data class State(val plan:AudioEditList,val selected:Int){init{require(selected in plan.segments.indices)}}
 init{require(capacity in 1..100)}
 private var present=State(initial,selection)
 private val past=java.util.ArrayDeque<State>()
 private val future=java.util.ArrayDeque<State>()
 val current:State get()=present
 val canUndo:Boolean get()=past.isNotEmpty()
 val canRedo:Boolean get()=future.isNotEmpty()
 data class Snapshot(val current:State,val past:List<State>,val future:List<State>,val capacity:Int)
 fun snapshot()=Snapshot(present,past.toList(),future.toList(),capacity)
 companion object {
  fun restore(value:Snapshot):AudioArrangementHistory {
   require(value.past.size<=value.capacity && value.future.size<=value.capacity && value.past.size+value.future.size<=value.capacity)
   val sourceFrames=value.current.plan.sourceFrames
   require((value.past+value.future).all{it.plan.sourceFrames==sourceFrames})
   return AudioArrangementHistory(value.current.plan,value.current.selected,value.capacity).also{it.past.addAll(value.past);it.future.addAll(value.future)}
  }
 }
 fun select(index:Int){present=State(present.plan,index)}
 fun commit(next:AudioEditList,index:Int):Boolean {
  val value=State(next,index)
  if(next==present.plan){present=value;return false}
  past.addLast(present);while(past.size>capacity)past.removeFirst()
  present=value;future.clear();return true
 }
 fun undo():State {check(canUndo){"No arrangement change to undo"};future.addLast(present);present=past.removeLast();return present}
 fun redo():State {check(canRedo){"No arrangement change to redo"};past.addLast(present);present=future.removeLast();return present}
}
