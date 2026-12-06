package com.fathi.voicerecorder

/** User-disabled engines. Code,models,notices and rollback remain intact. */
internal object DenoiseAvailability {
 const val SPEEX=false
 const val WEBRTC=false
 const val SPECTRAL_PROFILE=false
 val liveEnabled:Boolean get()=SPEEX || WEBRTC
 fun available(name:String):Boolean=when(name) {
  "SpeexDSP" -> SPEEX
  "WebRTC NSx" -> WEBRTC
  "Spectral profile" -> SPECTRAL_PROFILE
  "GTCRN" -> true
  else -> false
 }
 fun requireAvailable(name:String) {check(available(name)) {"This denoise engine is disabled"}}
 fun effectiveLive(value:LiveDenoise):LiveDenoise {
  val allowed=when(value.engine){LiveDenoise.Engine.SPEEX->SPEEX;LiveDenoise.Engine.WEBRTC_NSX->WEBRTC}
  return if(allowed)value else value.copy(enabled=false)
 }
}
