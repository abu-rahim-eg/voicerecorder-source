package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
class WebrtcPcmStreamTest {
 private class Delay(n:Int):WebrtcPcmStream.Processor {val queue=ShortArray(n);var position=0;override fun process(samples:ShortArray){for(i in samples.indices){val old=queue[position];queue[position]=samples[i];samples[i]=old;position=(position+1)%queue.size}}}
 @Test fun fractionalBlockDelayDryAlignmentAndTailAcrossChunks(){
  for(rate in listOf(8000,16000))for(ch in 1..2)for(n in listOf(0,1,17,rate/100-1,rate/100,rate/100+1,rate+37))for(mix in listOf(0,50,100)) {
   val input=ByteArray(n*ch*2){((it*73+19)%251).toByte()};val s=WebrtcPcmStream(rate,ch,List(ch){Delay(rate*6/1000)},mix);val out=ByteArrayOutputStream();var i=0
   while(i<input.size){val end=minOf(input.size,i+14*ch);out.write(s.process(input.copyOfRange(i,end)));i=end};out.write(s.finish());assertArrayEquals("$rate/$ch/$n/$mix",input,out.toByteArray())
   try{s.finish();fail()}catch(_:IllegalStateException){}
   try{s.process(byteArrayOf());fail()}catch(_:IllegalStateException){}
  }
 }
 @Test fun malformedRefusedBeforeConsumptionAndFailureCannotRetry(){
  val s=WebrtcPcmStream(8000,1,listOf(Delay(48)),100);try{s.process(byteArrayOf(1));fail()}catch(_:IllegalArgumentException){};assertEquals(0,s.finish().size)
  var calls=0;val failed=WebrtcPcmStream(16000,1,listOf(WebrtcPcmStream.Processor{calls++;error("fault")}),100)
  try{failed.process(ByteArray(320));fail()}catch(_:IllegalStateException){}
  try{failed.finish();fail()}catch(_:IllegalStateException){}
  try{failed.process(ByteArray(320));fail()}catch(_:IllegalStateException){};assertEquals(1,calls)
 }
 @Test fun unsupportedConfigRefused(){for(rate in listOf(0,32000,44100,48000))try{WebrtcPcmStream(rate,1,listOf(Delay(48)),100);fail()}catch(_:IllegalArgumentException){};try{WebrtcPcmStream(8000,2,listOf(Delay(48)),50);fail()}catch(_:IllegalArgumentException){}}
}
