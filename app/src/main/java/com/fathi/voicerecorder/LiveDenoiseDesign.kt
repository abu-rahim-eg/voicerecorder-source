package com.fathi.voicerecorder

/** Design-time preflight only. Never loads a model, changes saved settings or enables capture. */
internal object LiveDenoiseDesign {
 enum class Engine { SPEEX, WEBRTC_NSX, GTCRN, DEEP_FILTER }
 data class Contract(val rate:Int?,val frameSamples:Int?,val reason:String)
 data class Qualification(val androidExecution:Boolean=false,val measuredDelay:Boolean=false,
                          val boundedRealtime:Boolean=false,val pauseTailVerified:Boolean=false)
 data class Plan(val permitted:Boolean,val issues:List<String>,val contract:Contract)
 fun contract(engine:Engine)=when(engine) {
  Engine.SPEEX -> Contract(null,null,"Existing code retained, user-disabled")
  Engine.WEBRTC_NSX -> Contract(null,null,"Existing code retained, user-disabled")
  Engine.GTCRN -> Contract(16000,256,"Candidate streaming spectral hop, not connected to live capture")
  Engine.DEEP_FILTER -> Contract(48000,480,"Candidate thread-affine mono PCM16 JNI frame, not installed")
 }
 fun assess(engine:Engine,rate:Int,bits:Int,channels:Int,qualification:Qualification=Qualification()):Plan {
  require(rate in 8000..192000 && bits in listOf(16,24,32) && channels in 1..2)
  val c=contract(engine);val issues=mutableListOf<String>()
  when(engine) {
   Engine.SPEEX -> if(!DenoiseAvailability.SPEEX)issues.add("Speex is user-disabled; preserve its code and saved settings")
   Engine.WEBRTC_NSX -> if(!DenoiseAvailability.WEBRTC)issues.add("WebRTC NSx is user-disabled; preserve its code and saved settings")
   Engine.GTCRN,Engine.DEEP_FILTER -> {
    issues.add("Candidate has no approved live capture adapter; design cannot enable it")
    if(rate!=c.rate || bits!=16 || channels!=1)issues.add("Candidate requires matching mono PCM16 capture; no hidden rate/depth/channel conversion")
    if(!qualification.androidExecution)issues.add("Actual Android engine execution unverified")
    if(!qualification.measuredDelay)issues.add("Speech delay and aligned dry/wet timeline unverified")
    if(!qualification.boundedRealtime)issues.add("Bounded queue, sustained realtime speed, memory and thermal behavior unverified")
    if(!qualification.pauseTailVerified)issues.add("Manual/automatic pause, cancellation and single tail drain unverified")
   }
  }
  return Plan(issues.isEmpty(),issues,c)
 }
}
