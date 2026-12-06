package com.fathi.voicerecorder

/** Owns all channel states. Fixed settings per session, explicit engine, no fallback. */
internal class DenoiseCaptureSession(rate:Int,channels:Int,settings:LiveDenoise):AutoCloseable {
 private var closed=false
 private val owned=mutableListOf<AutoCloseable>()
 private val processBlock:(ByteArray)->ByteArray
 private val finishBlock:()->ByteArray
 init {
  check(DenoiseAvailability.effectiveLive(settings).enabled) {"Live denoise engine is disabled"}
  settings.requireFormat(rate,16,channels)
  try {
   if(settings.engine==LiveDenoise.Engine.WEBRTC_NSX) {
    val states=List(channels){WebrtcRuntime(rate,settings.policy).also{owned.add(it)}}
    val stream=WebrtcPcmStream(rate,channels,states.map{state->WebrtcPcmStream.Processor{state.process(it)}},settings.amount)
    processBlock=stream::process;finishBlock=stream::finish
   }else {
    val states=List(channels){SpeexRuntime(rate,settings.suppressionDb).also{owned.add(it)}}
    val stream=SpeexCaptureStream(rate,channels,states,settings.amount)
    processBlock=stream::process;finishBlock=stream::finish
   }
  }catch(t:Throwable){close();throw t}
 }
 fun process(bytes:ByteArray):ByteArray {check(!closed);return try{processBlock(bytes)}catch(t:Throwable){close();throw t}}
 fun finish():ByteArray {check(!closed);return try{finishBlock()}finally{close()}}
 override fun close(){if(closed)return;closed=true;owned.forEach{runCatching{it.close()}};owned.clear()}
}
