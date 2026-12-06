package com.fathi.voicerecorder

/** Pinned legacy NSx boundary. No file/live selection until renderer qualification. */
internal class WebrtcRuntime(rate:Int,policy:Int):AutoCloseable {
 private var state:Long
 private val frames=rate/100
 init {
  check(DenoiseAvailability.WEBRTC) {"Denoise engine disabled"}
  require(rate in listOf(8000,16000) && policy in 0..3)
  try {System.loadLibrary("vrwebrtc")}catch(e:LinkageError){throw IllegalStateException("Local WebRTC NSx component unavailable",e)}
  state=create(rate,policy);check(state!=0L){"WebRTC NSx initialization failed"}
 }
 private external fun create(rate:Int,policy:Int):Long
 private external fun process(handle:Long,samples:ShortArray):Int
 private external fun destroy(handle:Long)
 @Synchronized fun process(samples:ShortArray){check(state!=0L);require(samples.size==frames);try{check(process(state,samples)==0){"WebRTC NSx frame failed"}}catch(t:Throwable){val owned=state;state=0;destroy(owned);throw t}}
 @Synchronized override fun close(){if(state!=0L){val owned=state;state=0;destroy(owned)}}
}
