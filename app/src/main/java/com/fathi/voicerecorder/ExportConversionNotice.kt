package com.fathi.voicerecorder

/** Readable conversion contract. Names/settings shown before the commit and after it. */
internal object ExportConversionNotice {
 fun describe(format:FrozenFileExport.Format,inputRate:Int,outputRate:Int,channels:Int,quality:Int):String{
  require(inputRate in 8000..192000 && outputRate in 8000..192000 && channels in 1..2)
  val inText=SettingsNormalization.rateText(inputRate);val outText=SettingsNormalization.rateText(outputRate)
  val rate=if(inputRate==outputRate)"Sample rate stays $inText." else "Sample rate changes from $inText to $outText using low-pass resampling. This changes sample values."
  val channel=if(channels==2)"Stereo stays stereo, 2 channels. No downmix." else "Mono stays mono, 1 channel."
  val precision=when(format){
   FrozenFileExport.Format.WAV->"32-bit float WAV."
   FrozenFileExport.Format.WAV24,FrozenFileExport.Format.FLAC24->"Float editing output is quantized to 24-bit integer, no dither."
   FrozenFileExport.Format.WAV16,FrozenFileExport.Format.FLAC16->"Float editing output is quantized to 16-bit integer, no dither."
   else->"Lossy re-encoding at $quality kilobits a second from 16-bit integer preparation. It may lose detail."
  }
  val flac=if(format in setOf(FrozenFileExport.Format.FLAC16,FrozenFileExport.Format.FLAC24))" FLAC compression level $quality, lossless relative to the quantized integer samples." else ""
  return format.label+". "+rate+" "+channel+" "+precision+flac+" Separate output, original unchanged."
 }
}
