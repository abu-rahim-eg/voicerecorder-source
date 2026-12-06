package com.fathi.voicerecorder

import android.media.MediaExtractor
import java.io.File
import java.util.UUID

/** Container and MIME both constrain same-format export. No extension-only codec guesses. */
internal object CompressedEditExport {
 enum class Codec(val extension:String,val label:String){MP3("mp3","MP3"),FLAC("flac","FLAC PCM16"),VORBIS("ogg","Ogg Vorbis")}
 data class Support(val codec:Codec?,val reason:String)
 fun inspect(input:File):Support {
  val extractor=MediaExtractor()
  return try{
   extractor.setDataSource(input.absolutePath)
   val mime=(0 until extractor.trackCount).map{extractor.getTrackFormat(it).getString("mime")}.firstOrNull{it?.startsWith("audio/")==true}
   val ext=input.extension.lowercase(java.util.Locale.ROOT)
   when{
    mime=="audio/mpeg" && ext=="mp3"->Support(Codec.MP3,"Lossy re-encode. Original bitrate is not automatically preserved.")
    mime=="audio/vorbis" && ext=="ogg"->Support(Codec.VORBIS,"Lossy Vorbis re-encode, not Opus. Original bitrate is not automatically preserved.")
    mime=="audio/flac" && ext=="flac"->Support(null,"Use the explicit FLAC16 or FLAC24 format controls below. Choose integer depth and compression after reviewing float-to-integer conversion; source bit depth is not inferred.")
    else->Support(null,"Same-format edited export is not available for this codec/container yet. Original stays unchanged. You can explicitly choose a separate WAV result.")
   }
  }catch(e:Exception){Support(null,"Cannot verify input codec/container: "+(e.message ?: "inspection failed"))}finally{extractor.release()}
 }
 fun render(input:File,output:File,codec:Codec,bitrate:Int,root:File,cancelled:()->Boolean={false}){
  val pcm=File(root,"encode_pcm16_"+UUID.randomUUID()+".wav")
  try{
   Pcm16Preparation.render(input,pcm,0.0,cancelled)
   val info=WavIO.read(pcm)
   when(codec){
    Codec.MP3->LameRuntime(info.sampleRate,info.channels,bitrate).use{Mp3WavExport.render(pcm,output,it,cancelled)}
    Codec.VORBIS->VorbisWavExport.render(pcm,output,bitrate,cancelled)
    Codec.FLAC->error("Bit-depth-preserving FLAC editing is not yet supported")
   }
  }finally{pcm.delete()}
 }
}
