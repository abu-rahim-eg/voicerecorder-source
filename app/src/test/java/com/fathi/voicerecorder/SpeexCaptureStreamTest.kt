package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
class SpeexCaptureStreamTest {
 private class Delay:SpeexAudio.Processor {private var prior:ShortArray?=null;override fun process(samples:ShortArray) {val saved=samples.copyOf();val old=prior;for(i in samples.indices)samples[i]=old?.get(i) ?: 0;prior=saved}}
 private fun input(frames:Int,channels:Int)=ByteArray(frames*channels*2).also {a ->for(i in 0 until frames*channels){val n=(i*73%50001)-25000;a[i*2]=n.toByte();a[i*2+1]=(n shr 8).toByte()}}
 @Test fun arbitraryChunksStereoShortTailAndDelayedDryRemainExact() {
  for(rate in SpeexAudio.rates)for(ch in 1..2)for(count in listOf(1,rate/50-1,rate/50,rate/50+1,rate/50*3+17))for(mix in listOf(0,50,100)) {
   val bytes=input(count,ch);val stream=SpeexCaptureStream(rate,ch,List(ch){Delay()},mix);val output=ByteArrayOutputStream();var cursor=0
   while(cursor<bytes.size){val end=minOf(bytes.size,cursor+14*ch);output.write(stream.process(bytes.copyOfRange(cursor,end)));cursor=end}
   output.write(stream.finish());assertArrayEquals("rate=$rate channels=$ch count=$count mix=$mix",bytes,output.toByteArray())
   try {stream.finish();fail()}catch(_:IllegalStateException){}
   try {stream.process(byteArrayOf());fail()}catch(_:IllegalStateException){}
  }
 }
 @Test fun emptyAndUnalignedInputAndIndependentStates() {
  val s=SpeexCaptureStream(16000,1,listOf(Delay()),100)
  try{s.process(byteArrayOf(1));fail()}catch(_:IllegalArgumentException){}
  assertEquals(0,s.finish().size)
  try{SpeexCaptureStream(16000,2,listOf(Delay()),100);fail()}catch(_:IllegalArgumentException){}
 }

 @Test fun failedProcessorPermanentlyClosesAdapterRatherThanRetryPartiallyConsumedBlock() {
  var calls=0
  val s=SpeexCaptureStream(16000,1,listOf(SpeexAudio.Processor {calls++;error("failed")}),100)
  try{s.process(input(320,1));fail()}catch(_:IllegalStateException){}
  try{s.process(input(320,1));fail()}catch(_:IllegalStateException){}
  try{s.finish();fail()}catch(_:IllegalStateException){}
  assertEquals(1,calls)
 }
}
