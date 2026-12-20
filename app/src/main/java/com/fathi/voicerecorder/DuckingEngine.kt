package com.fathi.voicerecorder

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Ducking decision core: from the trigger track level to a gain reduction per 10 ms window. Pure, offline-exact. */
internal object DuckingEngine {
 const val WINDOW_MS=10
 enum class Curve{LINEAR,SMOOTH,EXPONENTIAL}
 data class Params(
  val amountDb:Double=12.0,val thresholdDb:Double=-40.0,val attackMs:Int=150,val holdMs:Int=400,val releaseMs:Int=700,
  val lookAheadMs:Int=50,val ignoreShortMs:Int=120,val sentenceHoldMs:Int=900,val musicFloorDb:Double=-40.0,
  val ratioMode:Boolean=false,val ratio:Double=4.0,val curve:Curve=Curve.SMOOTH
 ){
  init{
   require(amountDb in 3.0..30.0){"Amount must be 3 to 30 decibels"}
   require(thresholdDb in -80.0..0.0){"Threshold must be minus 80 to 0 decibels"}
   require(attackMs in 1..2000 && holdMs in 0..5000 && releaseMs in 1..5000){"Attack, hold or release is out of range"}
   require(lookAheadMs in 0..500 && ignoreShortMs in 0..1000 && sentenceHoldMs in 0..5000){"Look-ahead, short-noise or sentence time is out of range"}
   require(musicFloorDb in -90.0..0.0){"Music floor must be minus 90 to 0 decibels"}
   require(ratio in 1.5..20.0){"Ratio must be 1.5 to 20"}
  }
 }
 val PODCAST=Params()
 val VIDEO=Params(amountDb=15.0,attackMs=100,holdMs=300,releaseMs=900,sentenceHoldMs=1200)
 val GENTLE=Params(amountDb=6.0,attackMs=250,holdMs=500,releaseMs=1200,sentenceHoldMs=1000,curve=Curve.SMOOTH)

 /** Level per window in dB (null level shown as -120). Interleaved stereo or mono floats. */
 fun levels(samples:FloatArray,channels:Int,rate:Int):DoubleArray{
  require(channels in 1..2 && rate>0)
  val per=max(1,rate*WINDOW_MS/1000);val frames=samples.size/channels;val n=(frames+per-1)/per
  return DoubleArray(n){w->
   val a=w*per;val b=min(frames,a+per);var s=0.0
   for(i in a until b)for(c in 0 until channels){val v=samples[i*channels+c].toDouble();s+=v*v}
   val rms=sqrt(s/max(1,(b-a)*channels));if(rms<=1e-6)-120.0 else 20*log10(rms)
  }
 }
 private fun ms(w:Int)=w*WINDOW_MS
 private fun win(msValue:Int)=(msValue+WINDOW_MS-1)/WINDOW_MS

 /** Active windows after removing short noises and bridging sentence gaps; hold is applied after each run. */
 fun activity(triggerDb:DoubleArray,p:Params):BooleanArray{
  val n=triggerDb.size;var on=BooleanArray(n){triggerDb[it]>=p.thresholdDb}
  val minRun=win(p.ignoreShortMs)
  var i=0
  while(i<n){if(!on[i]){i++;continue};var j=i;while(j<n && on[j])j++;if(j-i<minRun)for(k in i until j)on[k]=false;i=j}
  val bridge=win(p.sentenceHoldMs);val hold=win(p.holdMs)
  val out=on.copyOf()
  i=0
  while(i<n){
   if(!on[i]){i++;continue}
   var j=i;while(j<n && on[j])j++
   // after the run: hold, then the quiet gap is bridged if the next run starts within the sentence time
   val holdEnd=min(n,j+max(hold,0))
   for(k in j until holdEnd)out[k]=true
   var next=j;while(next<n && !on[next])next++
   if(next<n && next-j<=bridge)for(k in j until next)out[k]=true
   i=j
  }
  return out
 }

 /** Reduction in dB (0 or positive) for each window. targetDb is the target track level per window, for the music floor; may be null. */
 fun reduction(triggerDb:DoubleArray,p:Params,targetDb:DoubleArray?=null):DoubleArray{
  val n=triggerDb.size;val act=activity(triggerDb,p)
  val want=DoubleArray(n){w->
   if(!act[w])0.0 else if(p.ratioMode){min(p.amountDb,max(0.0,(triggerDb[w]-p.thresholdDb)*(1-1/p.ratio)).coerceAtLeast(min(p.amountDb,3.0)))} else p.amountDb
  }
  val look=win(p.lookAheadMs)
  val shifted=DoubleArray(n){w->var m=0.0;for(k in w..min(n-1,w+look))m=max(m,want[k]);m}
  val up=p.amountDb*WINDOW_MS/p.attackMs;val down=p.amountDb*WINDOW_MS/p.releaseMs
  val out=DoubleArray(n);var cur=0.0
  for(w in 0 until n){
   cur=if(shifted[w]>cur)min(shifted[w],cur+up) else max(shifted[w],cur-down)
   var r=cur
   if(targetDb!=null && w<targetDb.size){r=min(r,max(0.0,targetDb[w]-p.musicFloorDb))}
   out[w]=r
  }
  return out
 }
 private fun shape(x:Double,c:Curve)=when(c){Curve.LINEAR->x;Curve.SMOOTH->x*x*(3-2*x);Curve.EXPONENTIAL->x*x}
 /** Linear gain multiplier at a frame from window reductions. Interpolates between window centres. */
 fun gainAt(reduction:DoubleArray,frame:Long,rate:Int,p:Params):Double{
  if(reduction.isEmpty())return 1.0
  val pos=frame*1000.0/rate/WINDOW_MS-0.5;val a=pos.toInt().coerceIn(0,reduction.size-1).let{if(pos<0)0 else it};val b=min(reduction.size-1,a+1)
  val t=(pos-a).coerceIn(0.0,1.0);val r=reduction[a]+(reduction[b]-reduction[a])*t
  val shaped=p.amountDb*shape((r/p.amountDb).coerceIn(0.0,1.0),p.curve)
  return 10.0.pow(-shaped/20)
 }
 /** Spoken report of what ducking did. */
 fun report(reduction:DoubleArray,p:Params):String{
  if(reduction.isEmpty())return "No audio to analyse."
  val active=reduction.count{it>0.5};val seconds=active*WINDOW_MS/1000.0
  if(active==0)return "Ducking never acted. The trigger stayed under "+SpokenLevel.db(p.thresholdDb,"decibels")+"."
  var events=0;var was=false;for(r in reduction){val on=r>0.5;if(on && !was)events++;was=on}
  return "Ducking acted "+events+(if(events==1)" time, " else " times, ")+SpokenTime.count(Math.round(seconds*1000.0))+" in total, up to "+SpokenLevel.db(reduction.max(),"decibels")+"."
 }
 /** Suggest the threshold from a stretch of the trigger voice: 12 dB under its average speech level, never above -20. */
 fun measureVoiceThreshold(triggerDb:DoubleArray):Double?{
  val voiced=triggerDb.filter{it>-70.0};if(voiced.size<20)return null
  val avg=20*log10(voiced.map{10.0.pow(it/20).pow(2)}.average().let{sqrt(it)})
  return (avg-12.0).coerceIn(-70.0,-20.0)
 }
}
