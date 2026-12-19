package com.fathi.voicerecorder.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import android.Manifest
import android.content.pm.PackageManager
import android.media.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import kotlinx.coroutines.*
import com.fathi.voicerecorder.*

@Composable
internal fun MicrophoneEqControl(engine:EqEngine,onApplied:()->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope();val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
 var job by remember{mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job)
 var analysis by remember{mutableStateOf<MicrophoneEqAnalysis?>(null)};var report by remember{mutableStateOf<MicrophoneEqAnalysis.Proposal?>(null)}
 var count by remember{mutableIntStateOf(engine.bands.size.coerceIn(1,256))};var message by remember{mutableStateOf<String?>(null)}
 DisposableEffect(owner){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE)latest.value?.cancel()};owner.lifecycle.addObserver(observer);onDispose{latest.value?.cancel();owner.lifecycle.removeObserver(observer)}}
 Column {
  Text("Microphone EQ layout suggestion. Explicit foreground microphone analysis for up to 10 seconds, no saved audio. Energy range and zero-gain band layout only, not corrective EQ, speaker identity or voice diagnosis. Uses a mono 16-bit microphone request at the selected rate. Does not replace file analysis.")
  TextButton(onClick={if(job!=null){job?.cancel();return@TextButton}
   if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){message="Grant microphone permission from recording first.";return@TextButton}
   val config=Settings(context).captureConfig()
   if(config.needsSystemAudio){message="Select a microphone-only source first.";return@TextButton}
   if(!CaptureCalibrationLease.claim()){message="Recording or calibration is active.";return@TextButton}
   analysis=null;report=null;message="Speak now. Stop ends analysis without saving audio."
   job=scope.launch{var meter:MicrophoneEqAnalysis?=null
    try{withContext(Dispatchers.IO){val status=checkSourceAvailable(context,config.source);check(status.first){status.second};val rate=config.sampleRate;val minimum=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);check(minimum>0){"Microphone format unavailable"}
     val source=when(config.source){Source.MIC_TOP->MediaRecorder.AudioSource.CAMCORDER;Source.RAW_MIC->MediaRecorder.AudioSource.UNPROCESSED;else->MediaRecorder.AudioSource.MIC}
     val recorder=AudioRecord(source,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,minimum*2);val measured=MicrophoneEqAnalysis(rate,rate);meter=measured
     try{check(recorder.state==AudioRecord.STATE_INITIALIZED);recorder.startRecording();val data=ShortArray(maxOf(1,minimum/2));val end=android.os.SystemClock.elapsedRealtime()+10000
      while(android.os.SystemClock.elapsedRealtime()<end){ensureActive();val n=recorder.read(data,0,data.size,AudioRecord.READ_NON_BLOCKING);check(n>=0){"Microphone read failed"};if(n>0)measured.add(FloatArray(n){data[it]/32768f})else delay(10)}
     }finally{runCatching{recorder.stop()};recorder.release()}
    };analysis=meter;report=meter?.proposal(count);message="Analysis complete. Inspect before applying."}
    catch(e:CancellationException){analysis=meter;report=runCatching{meter?.proposal(count)}.getOrNull();message=if(report==null)"Analysis cancelled; EQ unchanged." else "Analysis stopped. Inspect before applying."}
    catch(e:Exception){message=e.message ?: "Microphone analysis failed; EQ unchanged"}
    finally{CaptureCalibrationLease.release();job=null}
   }
  }){Text(if(job==null)"Analyze microphone EQ layout" else "Stop microphone EQ analysis")}
  EffectValueControl("Proposed microphone EQ band count",count,1..256," bands",job==null){count=it;report=runCatching{analysis?.proposal(it)}.getOrNull()}
  message?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  report?.let{p->
   Text("Active energy range: "+p.activeLowHz.toInt()+" to "+p.activeHighHz.toInt()+" Hz. Suggested count: "+p.suggestedCount+". Selected count: "+p.bands.size+". Clipping observed: "+p.clipped+". All gains zero. Q is clamped to this EQ's supported 0.1 to 10 range. Applying replaces the current band layout, not output gain or bypass; save a named preset first if needed.")
   TextButton(enabled=job==null,onClick={count=p.suggestedCount;report=analysis?.proposal(count)}){Text("Use suggested band count")}
   TextButton(enabled=job==null,onClick={engine.replaceLayout(p.bands.mapIndexed{i,b->EqBand(i+1,freqHz=b.frequencyHz.toFloat(),gainDb=0f,q=b.q.toFloat().coerceIn(.1f,10f))});report=null;onApplied()}){Text("Replace current EQ draft with reviewed zero-gain layout")}
   TextButton(onClick={report=null;analysis=null}){Text("Discard microphone EQ suggestion")}
  }
 }
}
