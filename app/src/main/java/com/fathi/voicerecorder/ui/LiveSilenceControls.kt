package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*

@Composable
internal fun LiveSilenceControls(settings:Settings) {
 var config by remember{mutableStateOf(settings.liveSilence)}
 var enabled by remember{mutableStateOf(settings.liveSilenceEnabled)}
 var threshold by remember{mutableIntStateOf(config?.thresholdDb ?: -40)}
 var retain by remember{mutableIntStateOf(config?.retainedSeconds ?: 2)}
 Column {
  Text("Live silence shortening removes excess quiet time while recording. Off until explicitly enabled. It does not mute sound or add padding. Raw linked-channel RMS is measured in 20 ms windows; retained bytes stay unchanged before the capture range/EQ. Suggestions shown here are not active until saved and enabled. Next recording only.")
  if(config!=null)BypassControl("Enable live silence shortening",enabled){settings.liveSilenceEnabled=it;enabled=it}
  EffectValueControl("Live silence raw RMS threshold",threshold,-90..-10," decibels",true){threshold=it}
  EffectValueControl("Maximum quiet time retained per gap",retain,1..60," seconds",true){retain=it}
  TextButton(onClick={val p=LiveSilenceShortener.Settings(threshold,retain);settings.liveSilence=p;config=p}){Text("Save live silence settings, does not enable")}
  config?.let{Text("Saved: "+it.thresholdDb+" decibels; retain up to "+it.retainedSeconds+" seconds per quiet gap.")}
  Text("With automatic capture, each mode applies its own time budget; neither can restore audio removed by the other. Pause boundaries reset live-silence history. Hard cuts can click. WAV/MP3/FLAC PCM paths only; unsupported direct compressed capture is refused. Compare a sample before using this on important audio.")
 }
}
