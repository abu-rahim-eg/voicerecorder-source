package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*

@Composable
internal fun CaptureRangeControls(settings:Settings,enabled:Boolean=true) {
 var fadeEditor by remember {mutableStateOf(false)}
 var p by remember {mutableStateOf(settings.captureRange)}
 fun update(next:CaptureRange.Parameters){settings.captureRange=next;p=next}
 Column {
  Text("RMS capture range. On by default. The next recording uses these saved settings. Every 20 ms, the loudest channel RMS must be between both bounds. Outside the range becomes silence, without deleting time. Stereo channels stay linked. This is digital decibels, not room sound pressure.")
  Text("On mixed microphone/system capture this range acts on the combined signal, after the separate microphone peak gate and before recording EQ. WAV, MP3 and FLAC PCM paths only. Disable this range for direct AAC/AMR/Opus capture. Long exit fades delay writing and need more memory; unsafe settings are refused.")
  BypassControl("Enable RMS capture range",p.enabled,enabled){update(p.copy(enabled=it))}
  EffectValueControl("Capture range lower bound",p.lowerDb,-60..-1," decibels",enabled){update(p.copy(lowerDb=it,upperDb=maxOf(p.upperDb,it+1)))}
  EffectValueControl("Capture range upper bound",p.upperDb,-59..0," decibels",enabled){update(p.copy(upperDb=it,lowerDb=minOf(p.lowerDb,it-1)))}
  CaptureRangeCalibration(settings,enabled){update(p.copy(lowerDb=it.lower,upperDb=it.upper))}
  BypassControl("Enable capture range entry and exit fades",p.fadesEnabled,enabled){update(p.copy(fadesEnabled=it))}
  TextButton(enabled=enabled,onClick={fadeEditor=true}){Text("Edit range fades: in "+p.fadeInMs+" milliseconds, out "+p.fadeOutMs+" milliseconds")}
  Text("Disabling either switch keeps its values. Zero fade means no fade. Longer fades can soften or lose word beginnings. Listen before trusting them.")
 }
 if(fadeEditor)CaptureRangeFadeEditor(p,{fadeEditor=false}){update(it);fadeEditor=false}
}
