package com.fathi.voicerecorder

/** Supported app contract, not a claim all device encoders accept each combination. */
internal object PlatformExportContract {
 enum class Codec(val mime:String,val extension:String,val label:String){AAC("audio/mp4a-latm","m4a","AAC-LC in M4A"),OPUS("audio/opus","ogg","Opus in Ogg")}
 fun validate(codec:Codec,rate:Int,channels:Int,kbps:Int){
  require(channels in 1..2){"Mono/stereo only, no downmix"}
  require(kbps in listOf(32,48,64,96,128,160,192,256,320)){"Choose a supported bitrate"}
  require(if(codec==Codec.OPUS)rate==48000 else rate in listOf(8000,11025,12000,16000,22050,24000,32000,44100,48000)){"Codec needs a matching input rate; no automatic resampling"}
 }
 fun timestampUs(frames:Long,rate:Int):Long {
  require(frames>=0 && rate>0)
  return Math.addExact(Math.multiplyExact(frames/rate,1000000L),(frames%rate)*1000000L/rate)
 }
}
