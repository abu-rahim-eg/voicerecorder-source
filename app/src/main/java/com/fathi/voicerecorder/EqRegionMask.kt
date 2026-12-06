package com.fathi.voicerecorder

import kotlin.math.*

/** Independent finite-resolution mask for persistent EQ regions, after ordinary EQ gain.
 * A2 region semantics: digital half-gain boundaries, one-bin cosine shoulders.
 * Enable controls the EQ filter, not region muting. Mute remains independent of gain.
 * Streaming overlap-add is zero-primed, keeps exact frame count and flushes the tail.
 */
internal class EqRegionMask(val channels:Int,val gains:DoubleArray) {
 companion object {
  const val SIZE=4096
  fun gains(bands:List<EqBand>,rate:Int):DoubleArray {
   require(rate in 8000..192000)
   val regions=bands.filter{!it.regionAudible}.map{b->
    require(b.freqHz.isFinite() && b.freqHz>0 && b.freqHz<rate/2 && b.q.isFinite() && b.q>0)
    val t=tan(PI*b.freqHz/rate);val w=1.0/b.q
    val low=rate/PI*atan(t*(sqrt(w*w+4)-w)/2);val high=rate/PI*atan(t*(sqrt(w*w+4)+w)/2)
    require((0..SIZE/2).any{it*rate.toDouble()/SIZE in low..high}){"Muted region is narrower than FFT resolution. Widen Q or move its center."}
    low to high
   }
   val step=rate.toDouble()/SIZE
   return DoubleArray(SIZE){k->val hz=min(k,SIZE-k)*step;var gain=1.0
    for((low,high) in regions){val member=when{hz in low..high->1.0;hz>low-step && hz<low->.5-.5*cos(PI*(hz-low+step)/step);hz>high && hz<high+step->.5+.5*cos(PI*(hz-high)/step);else->0.0};gain*=1-member};gain}
  }
 }
 private val hop=SIZE/2
 private val window=DoubleArray(SIZE){.5-.5*cos(2*PI*it/SIZE)}
 private val input=Array(channels){DoubleArray(SIZE)}
 private val accum=Array(channels){DoubleArray(SIZE)}
 private var filled=hop;private var skip=hop;private var fed=0L;private var emitted=0L;private var closed=false
 init {require(channels in 1..2 && gains.size==SIZE && gains.all{it.isFinite() && it in 0.0..1.0})}
 private val transformed=Array(channels){DoubleArray(SIZE)}
 private val imaginary=Array(channels){DoubleArray(SIZE)}
 private class Output{private var data=FloatArray(4096);private var size=0;fun add(value:Float){if(size==data.size)data=data.copyOf(data.size*2);data[size++]=value};fun toFloatArray()=data.copyOf(size)}
 private fun window(out:Output){
  for(c in 0 until channels){val re=transformed[c];val im=imaginary[c];for(i in 0 until SIZE){re[i]=input[c][i]*window[i];im[i]=0.0};AudioFft.transform(re,im);for(k in re.indices){re[k]*=gains[k];im[k]*=gains[k]};AudioFft.transform(re,im,true)}
  for(f in 0 until SIZE)for(c in 0 until channels)accum[c][f]+=transformed[c][f]
  for(f in 0 until hop){if(skip>0)skip-- else if(emitted<fed){for(c in 0 until channels)out.add(accum[c][f].toFloat());emitted++}}
  for(c in 0 until channels){accum[c].copyInto(accum[c],0,hop,SIZE);accum[c].fill(0.0,hop,SIZE);input[c].copyInto(input[c],0,hop,SIZE)}
  filled=hop
 }
 fun process(samples:FloatArray):FloatArray {check(!closed);require(samples.size%channels==0 && samples.all{it.isFinite()});fed+=samples.size/channels;val out=Output();var at=0
  while(at<samples.size){repeat(channels){c->input[c][filled]=samples[at++] .toDouble()};filled++;if(filled==SIZE)window(out)};return out.toFloatArray()}
 fun finish():FloatArray {if(closed)return FloatArray(0);closed=true;val out=Output();while(emitted<fed){for(c in 0 until channels)input[c].fill(0.0,filled,SIZE);filled=SIZE;window(out)};return out.toFloatArray()}
}
