package com.fathi.voicerecorder

import java.io.File
import java.util.Locale

/** Helpers for the ducking window: strength words, percent heard, stepping, places report, saved presets. Pure except the preset files. */
internal object DuckHelp {
 val STRENGTHS=listOf("very light" to 6.0,"light" to 9.0,"medium" to 12.0,"strong" to 18.0,"very strong" to 24.0)
 fun strengthDb(word:String)=requireNotNull(STRENGTHS.firstOrNull{it.first==word}){"Unknown strength"}.second
 /** dB lowered so only this percent of the music is heard while speaking. Clamped to the allowed 3 to 30 dB. */
 fun percentToDb(percent:Double):Double{
  require(percent.isFinite() && percent>0.0 && percent<100.0){"Type a percent above 0 and below 100"}
  return (-20.0*Math.log10(percent/100.0)).coerceIn(3.0,30.0)
 }
 fun dbToPercent(db:Double)=100.0*Math.pow(10.0,-db/20.0)
 /** Step for each number field and its allowed range. */
 data class Field(val key:String,val step:Double,val min:Double,val max:Double,val whole:Boolean)
 val FIELDS=listOf(Field("amount",1.0,3.0,30.0,false),Field("threshold",1.0,-80.0,0.0,false),Field("attack",10.0,1.0,2000.0,true),Field("hold",50.0,0.0,5000.0,true),
  Field("release",50.0,1.0,5000.0,true),Field("look",10.0,0.0,500.0,true),Field("ignore",10.0,0.0,1000.0,true),Field("sentence",100.0,0.0,5000.0,true),
  Field("floor",1.0,-90.0,0.0,false),Field("ratio",0.5,1.5,20.0,false))
 fun field(key:String)=FIELDS.first{it.key==key}
 /** The value of a field as words, for the sentence after a step. The field keeps its own number, because he types in it
  * and the app parses it back; this is what he hears. */
 fun spokenField(key:String,text:String):String{
  val v=text.trim().toDoubleOrNull() ?: return "not a number"
  return when {
   key=="ratio" -> SpokenLevel.halfPhrase(v,"")+" to 1"
   field(key).whole -> SpokenTime.count(Math.round(v))
   else -> SpokenLevel.halfLevel(v)
  }
 }
 /** New text for a field after pressing plus or minus. */
 fun step(key:String,current:String,dir:Int):String{
  val f=field(key);val v=(current.trim().toDoubleOrNull() ?: f.min).let{(it+dir*f.step).coerceIn(f.min,f.max)}
  return if(f.whole)v.toInt().toString() else String.format(Locale.US,"%.1f",v)
 }
 private fun clock(sec:Double):String{val s=sec.toInt();return (s/60).toString()+":"+String.format(Locale.US,"%02d",s%60)}
 /** The first places where the music is lowered by at least one dB: start time and length. */
 fun places(reduction:DoubleArray,windowMs:Int,max:Int=10):List<Pair<Double,Double>>{
  val out=ArrayList<Pair<Double,Double>>();var start=-1
  for(i in 0..reduction.size){
   val on=i<reduction.size && reduction[i]>=1.0
   if(on && start<0)start=i
   if(!on && start>=0){out.add(start*windowMs/1000.0 to (i-start)*windowMs/1000.0);start=-1;if(out.size>=max)break}
  }
  return out
 }
 fun placesText(reduction:DoubleArray,windowMs:Int):String{
  val p=places(reduction,windowMs)
  if(p.isEmpty())return "Ducking never lowers the music by one decibel or more."
  return "First "+p.size+" places: "+p.joinToString(", "){"at "+clock(it.first)+" for "+SpokenTime.positionFromMilliseconds(Math.round(it.second*1000.0))}
 }
 /** Start of the first lowered place in seconds, or null. */
 fun firstSpeech(reduction:DoubleArray,windowMs:Int):Double?=places(reduction,windowMs,1).firstOrNull()?.first
 /** Auto mode values from a measured threshold. */
 fun auto(thresholdDb:Double,base:DuckingEngine.Params):DuckingEngine.Params=base.copy(thresholdDb=thresholdDb.coerceIn(-70.0,-20.0),amountDb=14.0,ratioMode=false,ratio=4.0)
 // ---- saved presets: one small text file per preset, shared by all projects ----
 fun presetDir(root:File)=File(root,"Filter")
 fun safeName(name:String):String{
  val n=name.trim().replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"),"_").take(60)
  require(n.isNotBlank() && n!="." && n!=".."){"Type a preset name"};return n
 }
 fun encode(p:DuckingEngine.Params):String=listOf("amountDb="+p.amountDb,"thresholdDb="+p.thresholdDb,"attackMs="+p.attackMs,"holdMs="+p.holdMs,"releaseMs="+p.releaseMs,
  "lookAheadMs="+p.lookAheadMs,"ignoreShortMs="+p.ignoreShortMs,"sentenceHoldMs="+p.sentenceHoldMs,"musicFloorDb="+p.musicFloorDb,"ratioMode="+p.ratioMode,"ratio="+p.ratio,"curve="+p.curve.name).joinToString("\n")+"\n"
 fun decode(text:String):DuckingEngine.Params{
  val m=text.lines().mapNotNull{l->l.indexOf('=').takeIf{it>0}?.let{l.substring(0,it).trim() to l.substring(it+1).trim()}}.toMap()
  val d=DuckingEngine.Params()
  fun dd(k:String,x:Double)=m[k]?.toDoubleOrNull() ?: x
  fun ii(k:String,x:Int)=m[k]?.toIntOrNull() ?: x
  return DuckingEngine.Params(dd("amountDb",d.amountDb),dd("thresholdDb",d.thresholdDb),ii("attackMs",d.attackMs),ii("holdMs",d.holdMs),ii("releaseMs",d.releaseMs),
   ii("lookAheadMs",d.lookAheadMs),ii("ignoreShortMs",d.ignoreShortMs),ii("sentenceHoldMs",d.sentenceHoldMs),dd("musicFloorDb",d.musicFloorDb),
   m["ratioMode"]?.toBooleanStrictOrNull() ?: d.ratioMode,dd("ratio",d.ratio),runCatching{DuckingEngine.Curve.valueOf(m["curve"] ?: "")}.getOrDefault(d.curve))
 }
 fun save(root:File,name:String,p:DuckingEngine.Params):File{
  val dir=presetDir(root);check(dir.isDirectory || dir.mkdirs()){"Could not create the Filter folder"}
  val f=File(dir,safeName(name)+".duck.txt");f.writeText(encode(p));return f
 }
 fun list(root:File):List<String> = presetDir(root).listFiles{f->f.isFile && f.name.endsWith(".duck.txt")}?.map{it.name.removeSuffix(".duck.txt")}?.sorted() ?: emptyList()
 fun load(root:File,name:String):DuckingEngine.Params{
  val f=File(presetDir(root),safeName(name)+".duck.txt");require(f.isFile){"No saved preset with that name"};return decode(f.readText())
 }
 fun delete(root:File,name:String):Boolean=File(presetDir(root),safeName(name)+".duck.txt").delete()
}
