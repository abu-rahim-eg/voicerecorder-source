package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.fathi.voicerecorder.LiveDenoise
import com.fathi.voicerecorder.Settings
import com.fathi.voicerecorder.WebrtcControls
@Composable
internal fun LiveDenoiseControls(settings:Settings) {
 if(!com.fathi.voicerecorder.DenoiseAvailability.liveEnabled)return
 var p by remember {mutableStateOf(settings.liveDenoise)}
 fun update(next:LiveDenoise){settings.liveDenoise=next;p=next}
 Column {
  if(p.engine!=LiveDenoise.Engine.WEBRTC_NSX)Text("Live denoise, off by default. Next recording only. PCM16 mono/stereo: Speex takes 8 kilohertz, 16 kilohertz, 32 kilohertz, 44100 hertz or 48 kilohertz; the WebRTC noise suppressor takes only 8 kilohertz or 16 kilohertz. No automatic conversion. Processes retained mixed capture after raw automatic/silence decisions and range, before EQ, including system sound if mixed. Pauses flush/reset state. Phone realtime speed/listening not accepted.")
  BypassControl("Enable live denoise",p.enabled) {update(p.copy(enabled=it))}
  BypassControl(if(p.engine==LiveDenoise.Engine.WEBRTC_NSX)"Bypass WebRTC NSx" else "Bypass live denoise",p.bypass) {update(p.copy(bypass=it))}
  Text("Engine")
  for(engine in LiveDenoise.Engine.values())TextButton(onClick={update(p.copy(engine=engine))}) {Text((if(p.engine==engine)"Selected: " else "")+if(engine==LiveDenoise.Engine.SPEEX)"SpeexDSP" else "WebRTC NSx")}
  if(p.engine==LiveDenoise.Engine.SPEEX)EffectValueControl("Live Speex suppression",p.suppressionDb,-100..0," dB",true) {update(p.copy(suppressionDb=it))}
  else {WebrtcPolicyControls(p.policy){update(p.copy(policy=it))};TextButton(onClick={update(WebrtcControls.resetLive(p))}){Text("Reset WebRTC settings")}}

  EffectValueControl("Wet mix percent",p.amount,0..100,"%",true) {update(p.copy(amount=it))}
 }
}
