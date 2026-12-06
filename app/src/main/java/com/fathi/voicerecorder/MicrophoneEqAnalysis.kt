package com.fathi.voicerecorder

import kotlin.math.*

/** Actual A2 VoiceBandAnalysis-inspired energy layout, not corrective gain or identity.
 * Bounded streaming mono PCM analysis, 2048 Hann / 1024 hop, 96 logarithmic cells.
 * Proposed bands have zero gain and are never applied by this class. */
internal class MicrophoneEqAnalysis(val captureRate:Int,val targetRate:Int) {
 private val samples=FloatArray(2048);private var filled=0;private var frames=0L;private var windows=0
 private val cells=DoubleArray(96);private var clipped=false;private val maximum=minOf(20000.0,captureRate/2.0-1,targetRate/2.0-1)
 init {require(captureRate in 8000..192000 && targetRate in 8000..192000)}
 fun add(input:FloatArray){for(x in input){require(x.isFinite());clipped=clipped || abs(x)>=.9997f;samples[filled++]=x;frames++;if(filled==samples.size){analyze();samples.copyInto(samples,0,1024,2048);filled=1024}}}
 private fun analyze(){val re=DoubleArray(2048){samples[it]*(.5-.5*cos(2*PI*it/2048))};val im=DoubleArray(2048);AudioFft.transform(re,im)
  for(bin in 1 until 1024){val hz=bin*captureRate/2048.0;if(hz in 20.0..maximum){val cell=(ln(hz/20)/ln(maximum/20)*96).toInt().coerceIn(cells.indices);cells[cell]+=re[bin]*re[bin]+im[bin]*im[bin]}};windows++
 }
 data class Band(val frequencyHz:Double,val q:Double,val gainDb:Double=0.0)
 data class Proposal(val bands:List<Band>,val activeLowHz:Double,val activeHighHz:Double,val suggestedCount:Int,val clipped:Boolean,val analyzedFrames:Long)
 fun proposal(count:Int):Proposal {
  require(count in 1..256);require(frames>=captureRate/2 && windows>0){"Speak for at least half a second"}
  val total=cells.sum();require(total.isFinite() && total>1e-6){"No usable microphone spectrum"}
  fun quantile(fraction:Double):Double {var sum=0.0;for(i in cells.indices){sum+=cells[i];if(sum>=total*fraction)return 20*(maximum/20).pow((i+.5)/96)};return maximum}
  val low=max(20.0,quantile(.025)/1.25);val high=min(maximum,max(low*1.05,quantile(.975)*1.25))
  val smoothed=DoubleArray(96){i->val a=max(0,i-1);val b=min(95,i+1);(a..b).sumOf{cells[it]}/(b-a+1)}
  val peak=smoothed.maxOrNull()!!;val peaks=(1 until 95).count{smoothed[it]>=smoothed[it-1] && smoothed[it]>smoothed[it+1] && smoothed[it]>peak*.02}
  val suggested=(peaks*2+4).coerceIn(6,30);val ratio=if(count>1)(high/low).pow(1.0/(count-1))else 1.0
  val q=if(count>1)(sqrt(ratio)/(ratio-1)).coerceIn(.1,30.0)else 1.0
  val bands=(0 until count).map{Band(if(count==1)sqrt(low*high)else low*(high/low).pow(it.toDouble()/(count-1)),q)}
  return Proposal(bands,low,high,suggested,clipped,frames)
 }
}
