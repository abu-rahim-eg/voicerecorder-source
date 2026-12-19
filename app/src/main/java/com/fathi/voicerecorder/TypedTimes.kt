package com.fathi.voicerecorder

/** Typed times for exact nudges and selection by times. The four places come first, because that is the form the rest of
 * the program teaches: 00.01,02,50 is one minute, two seconds and fifty hundredths. The older forms still work: 1500ms,
 * 12.5 or 12.5s (seconds), 1:02.250 or 1:02:03.5. */
internal object TypedTimes {
 fun parseFrames(text:String,rate:Int,allowNegative:Boolean=false):Long {
  require(rate>0)
  val raw=text.trim()
  require(raw.isNotEmpty()){"Type a time"}
  val neg=raw.startsWith("-")
  if(neg)require(allowNegative){"Negative times are not allowed here"}
  val body=raw.removePrefix("-").removePrefix("+").trim()
  // Only when it is written as the four places. A colon string keeps the old grammar, which stops at three parts.
  val four=if(body.contains(',') || body.contains(' ') || body.contains('.')) ClockFields.parseTyped(body) else null
  if(four!=null){
   val ms=when(four){is ClockFields.Result.Ok->four.ms;is ClockFields.Result.Refused->throw IllegalArgumentException(four.sentence)}
   val f=msToFrames(ms.toDouble(),rate)
   return if(neg)-f else f
  }
  var t=body.lowercase(java.util.Locale.US).replace(" ","")
  val frames:Long = when{
   t.endsWith("ms")->msToFrames(num(t.dropLast(2)),rate)
   t.contains(':')->{
    val parts=t.split(':');require(parts.size in 2..3){"Use minutes:seconds or hours:minutes:seconds"}
    val secs=num(parts.last());val whole=parts.dropLast(1).map{require(it.matches(Regex("[0-9]{1,6}"))){"Bad time"};it.toLong()}
    val lead=if(whole.size==2)whole[0]*3600+whole[1]*60 else whole[0]*60
    if(parts.size>=2)require(secs<60.0){"Seconds must be under 60"}
    msToFrames(secs*1000.0+lead*1000.0,rate)
   }
   t.endsWith("s")->msToFrames(num(t.dropLast(1))*1000.0,rate)
   else->msToFrames(num(t)*1000.0,rate)
  }
  return if(neg)-frames else frames
 }
 /** Same as parseFrames. A bare number is seconds. Kept for the callers that used to accept a bare sample count. */
 fun parseFramesOrBare(text:String,rate:Int):Long=parseFrames(text,rate)
 /** Text-box value for a stored sample count: seconds with six decimals, so typing it back gives the same count. */
 fun exact(frames:Long,rate:Int):String=String.format(java.util.Locale.US,"%.6fs",frames.toDouble()/rate)
 private fun num(v:String):Double{require(v.matches(Regex("[0-9]{1,12}(\\.[0-9]{1,6})?"))){"Not a valid number: "+v};return v.toDouble()}
 private fun msToFrames(ms:Double,rate:Int):Long{val f=Math.round(ms*rate/1000.0);require(f in 0..4_000_000_000_000L){"Time is too large"};return f}

 /** Clips that overlap the range [start,end) on any track, as a selection. */
 fun selectOverlapping(p:MultitrackProject,start:Long,end:Long,onlyTracks:Set<String> = emptySet()):MultitrackEdits.Selection {
  require(start>=0 && end>start){"End must be after start"}
  val ids=p.tracks.filter{onlyTracks.isEmpty() || it.id in onlyTracks}.flatMap{t->t.clips.filter{it.position<end && it.position+it.frames>start}}.map{it.id}.toSet()
  require(ids.isNotEmpty()){"No clips in that time range"}
  return MultitrackEdits.Selection(clips=ids)
 }
}
