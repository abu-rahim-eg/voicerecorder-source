package com.fathi.voicerecorder

/** Explicit live engine choice. Existing saved settings retain Speex. */
data class LiveDenoise(val enabled:Boolean=false,val bypass:Boolean=false,val amount:Int=100,val suppressionDb:Int=-15,val engine:Engine=Engine.SPEEX,val policy:Int=2) {
 enum class Engine {SPEEX,WEBRTC_NSX}
 val active:Boolean get()=enabled && !bypass && amount>0
 fun validate(){require(amount in 0..100 && suppressionDb in -100..0 && policy in 0..3)}
 fun requireFormat(rate:Int,bits:Int,channels:Int){validate();if(active)require(rate in (if(engine==Engine.SPEEX)setOf(8000,16000,32000,44100,48000) else setOf(8000,16000)) && bits==16 && channels in 1..2) {"Live denoise requires PCM16 mono/stereo. Speex:8/16/32/44.1/48kHz. WebRTC NSx:8/16kHz only. No automatic conversion."}}
}
