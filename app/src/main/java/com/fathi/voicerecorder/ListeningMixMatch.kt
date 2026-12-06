package com.fathi.voicerecorder
import java.io.File
import java.util.concurrent.CancellationException
import kotlin.math.sqrt
/** Listening only. Measures the actual mixed result, not just the fully wet engine output. */
internal object ListeningMixMatch {
 fun gains(original:File,processed:File,mix:Int,cancelled:()->Boolean={false}):Pair<Float,Float> {
  require(mix in 0..100)
  var a=0.0;var b=0.0
  AlignedPreviewPcm(original,processed).use {pair->
   var at=0L
   while(at<pair.frames){if(cancelled())throw CancellationException("Listening match cancelled");val count=minOf(2048L,pair.frames-at).toInt();val x=pair.read(at,count,AlignedPreviewPcm.Side.ORIGINAL,mix);val y=pair.read(at,count,AlignedPreviewPcm.Side.PROCESSED,mix);for(i in x.indices){a+=x[i].toDouble()*x[i];b+=y[i].toDouble()*y[i]};at+=count}
  }
  if(a==0.0 || b==0.0)return 1f to 1f
  val target=minOf(a,b)
  return sqrt(target/a).toFloat() to sqrt(target/b).toFloat()
 }
}
