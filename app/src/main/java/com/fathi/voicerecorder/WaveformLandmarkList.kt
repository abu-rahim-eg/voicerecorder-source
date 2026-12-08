package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.*
/** Whole-file landmark list over the same float WAV source rules as WaveformLandmarks. Read-only, amplitude based, not speech recognition. */
internal object WaveformLandmarkList {
 enum class Type{SILENCE,PEAK}
 data class Landmark(val frame:Long,val type:Type,val silenceFrames:Long=0)
 data class Settings(val silenceDb:Int=-60,val minimumSilenceMs:Int=200,val peakWindowMs:Int=20,val peakAboveSilenceDb:Int=0,val types:Set<Type> = setOf(Type.SILENCE,Type.PEAK)){init{require(silenceDb in -100..0 && minimumSilenceMs in 1..60000 && peakWindowMs in 1..1000 && peakAboveSilenceDb in 0..80 && types.isNotEmpty())}}
 enum class Preset(val label:String,val settings:Settings){
  SPEECH("Speech starting values",Settings(silenceDb=-45,minimumSilenceMs=300,peakWindowMs=30,peakAboveSilenceDb=10)),
  MUSIC("Music starting values",Settings(silenceDb=-60,minimumSilenceMs=500,peakWindowMs=20,peakAboveSilenceDb=0))}
 data class Index(val landmarks:List<Landmark>,val rate:Int,val totalFrames:Long)
 fun scan(file:File,settings:Settings=Settings(),cancelled:()->Boolean={false}):Index {
  val source=VerifiedWavSource.capture(file,cancelled);val info=source.info
  require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Landmark analysis needs nonempty float WAV"}
  val total=info.dataSize/info.frameSize;val silence=10.0.pow(settings.silenceDb/20.0);val peakFloor=10.0.pow((settings.silenceDb+settings.peakAboveSilenceDb)/20.0)
  val minimum=ceil(settings.minimumSilenceMs*info.sampleRate/1000.0).toLong();val window=max(1,(settings.peakWindowMs*info.sampleRate/1000.0).toInt())
  val out=ArrayList<Landmark>();var quietStart=-1L;var cursor=0L
  var windowPeak=0.0;var windowPoint=0L;var windowFrames=0;var lastPeak=0.0;var lastPoint=0L;var rising=false
  fun finishWindow(){if(windowFrames==0)return;if(windowPeak<lastPeak && rising && lastPeak>peakFloor){if(Type.PEAK in settings.types)out+=Landmark(lastPoint,Type.PEAK);rising=false}else if(windowPeak>lastPeak)rising=true;lastPeak=windowPeak;lastPoint=windowPoint;windowPeak=0.0;windowFrames=0}
  fun finishQuiet(end:Long){if(quietStart>=0 && end-quietStart>=minimum && Type.SILENCE in settings.types)out+=Landmark(quietStart,Type.SILENCE,end-quietStart);quietStart=-1}
  RandomAccessFile(file,"r").use{input->input.seek(info.dataOffset);val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
   while(cursor<total){if(cancelled())throw CancellationException("Landmark scan cancelled");val frames=minOf(4096L,total-cursor).toInt();input.readFully(bytes,0,frames*info.frameSize)
    repeat(frames){f->var peak=0.0;repeat(info.channels){ch->val x=buffer.getFloat(f*info.frameSize+ch*4);require(x.isFinite()){"Non-finite landmark input"};peak=max(peak,abs(x.toDouble()))};val frame=cursor+f
     if(peak>windowPeak){windowPeak=peak;windowPoint=frame};windowFrames++;if(windowFrames>=window)finishWindow()
     if(peak<=silence){if(quietStart<0)quietStart=frame}else finishQuiet(frame)
    };cursor+=frames}
  };finishQuiet(total);finishWindow();if(rising && lastPeak>peakFloor && Type.PEAK in settings.types)out+=Landmark(lastPoint,Type.PEAK)
  check(DraftJournal.identity(file,cancelled)==source.identity){"Landmark input changed"}
  return Index(out.sortedWith(compareBy({it.frame},{it.type})),info.sampleRate,total)
 }
 /** Navigation over an already built list. Numbers are 1-based. */
 fun first(list:List<Landmark>)=list.firstOrNull()
 fun last(list:List<Landmark>)=list.lastOrNull()
 fun byNumber(list:List<Landmark>,number:Int):Landmark?=list.getOrNull(number-1)
 fun describe(index:Index,number:Int):String{val l=byNumber(index.landmarks,number)?:return "No landmark number $number";val ms=l.frame*1000/index.rate
  val t=GoToTime.format(ms);return if(l.type==Type.SILENCE)"Landmark $number of ${index.landmarks.size}, silence at $t lasting "+SpokenTime.position(l.silenceFrames,index.rate) else "Landmark $number of ${index.landmarks.size}, loud peak at $t"}
 /** Selection bounds between two numbered landmarks, order-independent, sample frames [start,end). */
 fun selectionBetween(index:Index,a:Int,b:Int):Pair<Long,Long>?{val x=byNumber(index.landmarks,a)?:return null;val y=byNumber(index.landmarks,b)?:return null;if(x.frame==y.frame)return null;return minOf(x.frame,y.frame) to maxOf(x.frame,y.frame)}
 /** Moves to the nearest sign change of the channel-sum within +-searchMs; null when none. Does not edit audio. */
 fun snapToZeroCrossing(file:File,frame:Long,searchMs:Int=10,cancelled:()->Boolean={false}):Long?{
  val source=VerifiedWavSource.capture(file,cancelled);val info=source.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0)
  val total=info.dataSize/info.frameSize;val span=max(1L,searchMs.toLong()*info.sampleRate/1000);val lo=max(0L,frame-span);val hi=min(total-1,frame+span);if(frame !in 0 until total)return null
  val n=(hi-lo+1).toInt();val sums=DoubleArray(n)
  RandomAccessFile(file,"r").use{input->input.seek(info.dataOffset+lo*info.frameSize);val bytes=ByteArray(n*info.frameSize);input.readFully(bytes);val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
   for(i in 0 until n){var s=0.0;repeat(info.channels){ch->s+=b.getFloat(i*info.frameSize+ch*4)};sums[i]=s}}
  var best:Long?=null
  for(i in 1 until n){if((sums[i-1]<0&&sums[i]>=0)||(sums[i-1]>0&&sums[i]<=0)){val f=lo+i;if(best==null||abs(f-frame)<abs(best-frame))best=f}}
  check(DraftJournal.identity(file,cancelled)==source.identity){"Landmark input changed"};return best}
}
