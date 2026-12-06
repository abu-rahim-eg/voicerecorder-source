package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.*
/** Read-only per-frame linked-channel landmarks, no audio mutation or huge waveform array. */
internal object WaveformLandmarks {
 data class Settings(val silenceDb:Int=-60,val minimumSilenceMs:Int=200){init{require(silenceDb in -100..0 && minimumSilenceMs in 1..60000)}}
 data class Result(val nearestSilenceFrame:Long?,val loudestFrame:Long?,val peak:Double,val nearestClipFrame:Long?,val rate:Int,val channels:Int,val previousSilence:Long?=null,val nextSilence:Long?=null,val previousPeak:Long?=null,val nextPeak:Long?=null)
 fun scan(file:File,positionMs:Long,settings:Settings=Settings(),cancelled:()->Boolean={false}):Result {
  val source=VerifiedWavSource.capture(file,cancelled);val info=source.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Landmark analysis needs nonempty float WAV"}
  val total=info.dataSize/info.frameSize;val current=(positionMs.coerceAtLeast(0).toDouble()/1000*info.sampleRate).toLong().coerceIn(0,total-1)
  val threshold=10.0.pow(settings.silenceDb/20.0);val minimum=ceil(settings.minimumSilenceMs*info.sampleRate/1000.0).toLong()
  var nearest:Long?=null;var clip:Long?=null;var loudest:Long?=null;var maxPeak=0.0;var quietStart=-1L;var cursor=0L
  var previousSilence:Long?=null;var nextSilence:Long?=null;var previousPeak:Long?=null;var nextPeak:Long?=null
  fun silencePoint(frame:Long){if(frame<current && (previousSilence==null || frame>previousSilence!!))previousSilence=frame;if(frame>current && (nextSilence==null || frame<nextSilence!!))nextSilence=frame}
  fun peakPoint(frame:Long){if(frame<current && (previousPeak==null || frame>previousPeak!!))previousPeak=frame;if(frame>current && (nextPeak==null || frame<nextPeak!!))nextPeak=frame}
  val window=maxOf(1,info.sampleRate/50);var windowPeak=0.0;var windowPoint=0L;var windowFrames=0;var lastPeak=0.0;var lastPoint=0L;var rising=false
  fun finishWindow(){if(windowFrames==0)return;if(windowPeak<lastPeak && rising && lastPeak>threshold){peakPoint(lastPoint);rising=false}else if(windowPeak>lastPeak)rising=true;lastPeak=windowPeak;lastPoint=windowPoint;windowPeak=0.0;windowFrames=0}
  fun nearer(candidate:Long,existing:Long?)=existing==null || abs(candidate-current)<abs(existing-current) || (abs(candidate-current)==abs(existing-current) && candidate<existing)
  fun finishQuiet(end:Long){if(quietStart>=0 && end-quietStart>=minimum){val point=current.coerceIn(quietStart,end-1);if(nearer(point,nearest))nearest=point;silencePoint(quietStart)};quietStart=-1}
  RandomAccessFile(file,"r").use{input->input.seek(info.dataOffset);val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
   while(cursor<total){if(cancelled())throw CancellationException("Landmark scan cancelled");val frames=minOf(4096L,total-cursor).toInt();input.readFully(bytes,0,frames*info.frameSize)
    repeat(frames){f->var peak=0.0;repeat(info.channels){ch->val x=buffer.getFloat(f*info.frameSize+ch*4);require(x.isFinite()){ "Non-finite landmark input" };peak=max(peak,abs(x.toDouble()))};val frame=cursor+f
     if(peak>windowPeak){windowPeak=peak;windowPoint=frame};windowFrames++;if(windowFrames>=window)finishWindow()
     if(peak>maxPeak || (peak==maxPeak && peak>0 && nearer(frame,loudest))){maxPeak=peak;loudest=frame}
     if(peak>=1.0 && nearer(frame,clip))clip=frame
     if(peak<=threshold){if(quietStart<0)quietStart=frame}else finishQuiet(frame)
    };cursor+=frames
   }
  };finishQuiet(total);finishWindow();if(rising && lastPeak>threshold)peakPoint(lastPoint)
  check(DraftJournal.identity(file,cancelled)==source.identity){"Landmark input changed"}
  return Result(nearest,loudest,maxPeak,clip,info.sampleRate,info.channels,previousSilence,nextSilence,previousPeak,nextPeak)
 }
 fun measure(file:File,root:File,positionMs:Long,settings:Settings,cancelled:()->Boolean):Result {
  var session:PrivateAudioEditing.Session?=null
  try{val direct=runCatching{WavIO.read(file)}.isSuccess;val input=if(direct)file else PrivateAudioEditing.open(file,root,cancelled).also{session=it}.input
   val working=File.createTempFile("landmarks_", ".wav",root).also{check(it.delete())}
   try{EqWavRender.render(input,working,EqSnapshot.capture(EqEngine()),cancelled);val answer=scan(working,positionMs,settings,cancelled);session?.verify(cancelled);return answer}finally{working.delete()}
  }finally{session?.close()}
 }
}
