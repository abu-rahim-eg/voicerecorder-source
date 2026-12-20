package com.fathi.voicerecorder.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import kotlinx.coroutines.*
import com.fathi.voicerecorder.*

/** Explicit foreground-only measurement. No file creation and no automatic application. */
@Composable
internal fun CaptureRangeCalibration(settings:Settings,enabled:Boolean,onResult:(CaptureRangeMeasurement.Result)->Unit) {
 val context=LocalContext.current;val scope=rememberCoroutineScope();val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
 var job by remember {mutableStateOf<Job?>(null)};val latest=rememberUpdatedState(job)
 var message by remember {mutableStateOf<String?>(null)}
 var result by remember {mutableStateOf<CaptureRangeMeasurement.Result?>(null)}
 DisposableEffect(owner){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE)latest.value?.cancel()};owner.lifecycle.addObserver(observer);onDispose{latest.value?.cancel();owner.lifecycle.removeObserver(observer)}}
 Text("Measure a speaking interval for up to 10 seconds. No recording is saved. All windows, including silence, affect the suggestion. Microphone only; mixed/system capture cannot be calibrated here. Stop, inspect the suggestion, then choose Apply. Uses the selected microphone request, rate and channels.")
 TextButton(enabled=enabled || job!=null,onClick={
  if(job!=null){job?.cancel();return@TextButton}
  if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){message="Microphone permission is needed. Grant it from recording first.";return@TextButton}
  val config=settings.captureConfig()
  if(config.needsSystemAudio){message="Select a microphone-only source for calibration.";return@TextButton}
  if(RecorderService.isRecording || !CaptureCalibrationLease.claim()){message="Capture or another calibration is active.";return@TextButton}
  result=null;message="Speak now. Stop ends the measurement without saving audio."
  job=scope.launch {
   var measured:CaptureRangeMeasurement.Result?=null
   try {withContext(Dispatchers.IO){
    val status=checkSourceAvailable(context,config.source);check(status.first){status.second}
    val bits=if(config.format==Format.WAV)config.bitDepth else 16;val channels=if(config.stereo)2 else 1
    val encoding=when(bits){24->if(android.os.Build.VERSION.SDK_INT>=31)AudioFormat.ENCODING_PCM_24BIT_PACKED else error("24-bit calibration requires Android 12 or later");32->AudioFormat.ENCODING_PCM_FLOAT;else->AudioFormat.ENCODING_PCM_16BIT}
    val mask=if(channels==2)AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
    val minimum=AudioRecord.getMinBufferSize(config.sampleRate,mask,encoding);check(minimum>0){"Calibration format is not supported"}
    val source=when(config.source){Source.MIC_TOP->MediaRecorder.AudioSource.CAMCORDER;Source.RAW_MIC->MediaRecorder.AudioSource.UNPROCESSED;else->MediaRecorder.AudioSource.MIC}
    val recorder=AudioRecord(source,config.sampleRate,mask,encoding,minimum*2)
    val meter=CaptureRangeMeasurement(config.sampleRate,channels,bits)
    try {check(recorder.state==AudioRecord.STATE_INITIALIZED){"Microphone unavailable"};recorder.startRecording();check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING)
     val frame=channels*bits/8;val buffer=java.nio.ByteBuffer.allocateDirect(maxOf(frame,minimum/frame*frame));val bytes=ByteArray(buffer.capacity());val until=android.os.SystemClock.elapsedRealtime()+10000
     try {while(android.os.SystemClock.elapsedRealtime()<until){ensureActive();buffer.clear();val n=recorder.read(buffer,buffer.capacity(),AudioRecord.READ_NON_BLOCKING);check(n>=0 && n%frame==0){"Calibration read failed"};if(n>0){buffer.position(0);buffer.get(bytes,0,n);meter.add(bytes,n)}else delay(10)}}finally{measured=meter.finish()}
    }finally{runCatching{recorder.stop()};recorder.release()}
   };result=measured;message=if(measured==null)"No usable interval. Speak for at least one second and retry." else "Measurement complete. Inspect before applying."
   }catch(e:CancellationException){result=measured;message=if(measured==null)"Measurement cancelled; settings unchanged." else "Measurement stopped. Inspect before applying."}
   catch(e:Exception){message=e.message ?: "Calibration failed; settings unchanged"}
   finally{CaptureCalibrationLease.release();job=null}
  }
 }){Text(if(job==null)"Measure voice for range suggestion" else "Stop range measurement")}
 SpokenNotice(message)
 result?.let{r->Text("Suggested bounds: "+r.lower+" to "+r.upper+" decibels, measured low/high "+r.measuredLow.toInt()+" / "+r.measuredHigh.toInt()+" decibels, expanded by 3 dB and clamped.");TextButton(enabled=enabled && job==null,onClick={onResult(r);result=null}){Text("Apply suggested range")}}
}
