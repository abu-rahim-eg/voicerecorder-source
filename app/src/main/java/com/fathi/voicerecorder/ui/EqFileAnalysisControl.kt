package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun EqFileAnalysisControl(engine: EqEngine,file: File,onApplied: ()->Unit) {
 val scope=rememberCoroutineScope();var threshold by remember {mutableStateOf(-60)}
 var report by remember {mutableStateOf<EqFileAnalysis.Report?>(null)};var busy by remember {mutableStateOf(false)};var issue by remember {mutableStateOf<String?>(null)}
 var signature by remember {mutableStateOf<List<Pair<Int,Float>>?>(null)}
 Column {
  Text("Analyze current file spectrum without moving bands. Suggestions use FFT frequency regions, not a voice detector. Quiet speech may be missed. Apply only after reviewing. Disable means skip the EQ filter, NOT spectral silence.")
  EffectValueControl("File analysis activity threshold",threshold,-120..0," dBFS",!busy) {threshold=it;report=null}
  TextButton(enabled=!busy,onClick={
   val snapshot=engine.bands.map {it.copy()};val value=threshold.toDouble();busy=true;report=null;issue=null
   scope.launch {try {val result=withContext(Dispatchers.IO) {val coroutine=kotlin.coroutines.coroutineContext;EqFileAnalysis.analyze(file,snapshot,value) {!coroutine.isActive}};report=result;signature=snapshot.map {it.id to it.freqHz}}
   catch(e: CancellationException) {throw e} catch(e: Exception) {AppLog.error("EQ file analysis failed",e);issue=e.message ?: "File analysis failed"} finally {busy=false}}
  }) {Text(if(busy)"Analyzing current file" else "Analyze current file frequency regions")}
  report?.let {result ->
   Text("Analysis leaves band count and frequencies unchanged. Resolution is approximately file sample rate divided by "+result.fftSize+". Each channel analyzed separately; strongest bin per region wins.")
   result.bands.forEach {b ->Text("Band "+b.id+", "+b.frequencyHz.toInt()+" Hz: "+(if(b.detected)"signal detected" else "below threshold")+", "+(if(b.levelDb.isFinite())String.format(java.util.Locale.US,"%.1f dBFS",b.levelDb) else "silence"))}
   TextButton(enabled=!busy,onClick={
    if(signature!=engine.bands.map {it.id to it.freqHz})issue="Bands changed after analysis. Analyze again before applying."
    else {val enabled=result.bands.associate {it.id to it.detected};engine.bands.forEach {it.enabled=enabled[it.id] ?: it.enabled};onApplied();report=null}
   }) {Text("Apply detected EQ bands, bypass other EQ bands")}
  }
  issue?.let {Text(it)}
 }
}
