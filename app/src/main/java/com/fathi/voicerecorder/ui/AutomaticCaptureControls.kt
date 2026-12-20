package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*

@Composable
internal fun AutomaticCaptureControls(settings:Settings,enabled:Boolean=true) {
 var configured by remember {mutableStateOf(settings.automaticCapture)}
 var active by remember {mutableStateOf(settings.automaticCaptureEnabled)}
 var threshold by remember {mutableIntStateOf(configured?.thresholdDb ?: -40)}
 var delay by remember {mutableIntStateOf(configured?.quietSeconds ?: 2)}
 var retain by remember {mutableIntStateOf(configured?.retainedSilenceSeconds ?: 2)}
 Column {
  Text("Automatic capture is off until explicitly enabled. Press Record to arm it. Raw combined-input RMS is checked every 20 ms before the microphone peak gate, capture range and EQ. Reaching the threshold keeps that window. Waiting does not save pre-roll; no background microphone starts from this setting.")
  Text("Manual pause always wins. Auto-pause resumes into the same file. This feature does not mute audio: capture range controls muting. Supported PCM capture paths: WAV, MP3 and FLAC.")
  if(configured!=null)BypassControl("Enable automatic capture",active,enabled){settings.automaticCaptureEnabled=it;active=it}
  else Text("Choose all values and save before enabling. The shown editor suggestions are not active defaults.")
  EffectValueControl("Automatic capture raw RMS threshold",threshold,-90..0," decibels",enabled){threshold=it}
  EffectValueControl("Automatic pause quiet delay",delay,1..60," seconds",enabled){delay=it}
  EffectValueControl("Maximum retained quiet audio per gap",retain,1..60," seconds",enabled){retain=it}
  Text("Pause delay changes the waiting state. Retention separately caps actual quiet audio kept in each gap, including quiet audio after the state pauses. It never adds artificial padding or lengthens a gap. If retention is shorter than the pause delay, later quiet audio is omitted while the detector keeps counting. The saved file can be shorter than wall-clock time.")
  TextButton(enabled=enabled,onClick={val p=AutomaticCaptureControl.Settings(threshold,delay,retain);settings.automaticCapture=p;configured=p}){Text("Save automatic capture settings, does not enable")}
  configured?.let{Text("Saved: "+it.thresholdDb+" decibels; pause after "+it.quietSeconds+" s; retain up to "+it.retainedSilenceSeconds+" s. Changes apply to the next recording.")}
 }
}
