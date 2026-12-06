package com.fathi.voicerecorder

internal object WebrtcControls {
 val policies=listOf("0 Mild","1 Moderate","2 Aggressive","3 Very aggressive")
 const val DEFAULT_POLICY=2
 fun resetLive(current:LiveDenoise)=current.copy(policy=DEFAULT_POLICY,amount=100,bypass=false)
}
