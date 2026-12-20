package com.fathi.voicerecorder
import java.io.File
/** Read-only on-demand measurements, never a normalization request. */
internal object LoudnessSummary {
 fun text(r:LoudnessWavAnalysis.Result,seconds:Double):String {
  require(seconds.isFinite() && seconds>=0)
  fun value(x:Double,unit:String)=if(x.isFinite())SpokenLevel.db(x,unit)else "Unavailable, silence or insufficient duration"
  fun range(x:Double)=if(x.isFinite())SpokenLevel.halfPhrase(x,"loudness units")else "Unavailable, silence or insufficient duration"
  return listOf("Integrated: "+value(r.lufs,"loudness units"),"True peak: "+value(r.truePeakDb,"decibels"),
   "Momentary, final 400 ms: "+if(seconds>=.4)value(r.momentaryEnd,"loudness units")else "Unavailable, needs 400 ms",
   "Momentary maximum: "+if(seconds>=.4)value(r.momentaryMax,"loudness units")else "Unavailable, needs 400 ms",
   "Short-term, final 3 seconds: "+if(seconds>=3)value(r.shortTermEnd,"loudness units")else "Unavailable, needs 3 seconds",
   "Short-term maximum: "+if(seconds>=3)value(r.shortTermMax,"loudness units")else "Unavailable, needs 3 seconds",
   "Loudness range: "+if(seconds>=3 && r.lufs.isFinite())range(r.rangeLu)else "Unavailable, needs audible audio and 3 seconds").joinToString("\n")
 }
 fun measure(file:File,root:File,cancelled:()->Boolean):String {
  val direct=runCatching{WavIO.read(file)}.isSuccess
  var session:PrivateAudioEditing.Session?=null
  try {
   val input=if(direct)file else PrivateAudioEditing.open(file,root,cancelled).also{session=it}.input
   val working=File.createTempFile("loudness_", ".wav",root).also{check(it.delete())}
   try {
    EqWavRender.render(input,working,EqSnapshot.capture(EqEngine()),cancelled)
    val info=WavIO.read(working);val measured=LoudnessWavAnalysis.measure(working,cancelled)
    session?.verify(cancelled)
    return "Measured "+SpokenFormat.rate(info.sampleRate)+", "+SpokenFormat.channels(info.channels)+", private float32 analysis.\n"+text(measured,info.dataSize.toDouble()/info.frameSize/info.sampleRate)
   }finally{working.delete()}
  }finally{session?.close()}
 }
}
