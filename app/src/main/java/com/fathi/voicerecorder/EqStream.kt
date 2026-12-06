package com.fathi.voicerecorder

/** Fixed-snapshot streaming EQ and region mask. Output is delayed, never padded/dropped.
 * Caller must drain once at EOS, discard on seek/cancel, and rebuild for setting changes.
 * Dry audition is queued to the identical timeline, including the region-mask latency. */
internal class EqStream(snapshot:EqSnapshot,private val channels:Int,rate:Int){
 private val engine=EqEngine().also{EqSnapshot.decode(snapshot.encode()).applyTo(it)}
 private val eq=EqChain(engine,true).also{it.prepare(channels,rate)}
 private val mask=if(!engine.bypass && engine.bands.any{!it.regionAudible})EqRegionMask(channels,EqRegionMask.gains(engine.bands,rate))else null
 private var dry=FloatArray(8192*channels);private var read=0;private var count=0;private var closed=false
 private fun retain(samples:FloatArray){if(count+samples.size>dry.size){var capacity=dry.size;while(capacity<count+samples.size)capacity=Math.multiplyExact(capacity,2);val next=FloatArray(capacity);repeat(count){next[it]=dry[(read+it)%dry.size]};dry=next;read=0};for(value in samples){dry[(read+count)%dry.size]=value;count++}}
 private fun takeDry():Float{check(count>0);val value=dry[read];read=(read+1)%dry.size;count--;return value}
 private fun compare(wet:FloatArray,audition:EqAudition):FloatArray{require(wet.size<=count);return FloatArray(wet.size){i->audition.sample(takeDry(),wet[i]).also{require(it.isFinite())}}}
 fun process(samples:FloatArray,audition:EqAudition=EqAudition.RESULT):FloatArray{check(!closed);require(samples.size%channels==0 && samples.all{it.isFinite()});retain(samples);val wet=FloatArray(samples.size){i->eq.process(samples[i],i%channels)};return compare(mask?.process(wet) ?: wet,audition)}
 fun finish(audition:EqAudition=EqAudition.RESULT):FloatArray{if(closed)return FloatArray(0);closed=true;val out=compare(mask?.finish() ?: FloatArray(0),audition);check(count==0);return out}
}
