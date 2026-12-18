package com.fathi.voicerecorder

/** Romi time arithmetic with explicitly requested live-seek transaction. */
internal object GoToTime {
 class Session(position:Long,val duration:Long){
  val opening=position.coerceIn(0,duration)
  var current=opening;private set
  var resolved=false;private set
  init{require(duration>0)}
  fun change(value:Long):Long?{check(!resolved);val next=value.coerceIn(0,duration);if(next==current)return null;current=next;return next}
  fun commit():Long{check(!resolved);resolved=true;return current}
  fun cancel():Long?{if(resolved)return null;resolved=true;return opening}
 }
 enum class Unit(val label:String,val milliseconds:Long){HOURS("Hours",3600000),MINUTES("Minutes",60000),SECONDS("Seconds",1000),HUNDREDTHS("Hundredths",10)}
 fun shift(position:Long,duration:Long,unit:Unit,increase:Boolean):Long {
  require(duration>=0)
  val p=position.coerceIn(0,duration)
  return if(increase)if(duration-p<unit.milliseconds)duration else p+unit.milliseconds else if(p<unit.milliseconds)0 else p-unit.milliseconds
 }
 /** The same written form every other window uses: hours, minutes, seconds and hundredths. */
 fun format(ms:Long):String = ClockFields.written(ms.coerceAtLeast(0))
 fun value(ms:Long,unit:Unit):String {val m=ms.coerceAtLeast(0);return String.format(java.util.Locale.US,"%02d",when(unit){Unit.HOURS->m/3600000;Unit.MINUTES->m/60000%60;Unit.SECONDS->m/1000%60;Unit.HUNDREDTHS->(m%1000)/10})}
}
