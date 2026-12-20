package com.fathi.voicerecorder

import java.io.File
import java.util.UUID

/** Format choices are real renderers; precision conversion is always explicit at the UI. */
internal object FrozenFileExport {
 enum class Format(val label:String,val extension:String,val precisionLoss:Boolean){
  WAV("WAV float32 frozen preview","wav",false),
  WAV24("WAV PCM24, no dither","wav",true),
  FLAC24("FLAC PCM24, equal PCM quality to WAV24","flac",true),
  WAV16("WAV PCM16, no dither","wav",true),
  FLAC16("FLAC PCM16, lossless after quantization","flac",true),
  AAC("AAC-LC in M4A, lossy PCM16 input","m4a",true),
  OPUS("Opus in Ogg, lossy PCM16 input","ogg",true),
  MP3("MP3 LAME, lossy PCM16 input","mp3",true)
 }
 fun renderAtRate(input:File,output:File,format:Format,quality:Int,root:File,targetRate:Int,cancelled:()->Boolean={false}){
  require(targetRate in listOf(0,16000,44100,48000)){"Choose keeping the original rate, 16 kilohertz, 44100 hertz or 48 kilohertz. Nothing was changed."}
  val rate=WavIO.read(input).sampleRate
  if(targetRate==0 || targetRate==rate){render(input,output,format,quality,root,cancelled);return}
  val prepared=File(root,"rate_"+UUID.randomUUID()+".wav")
  try{MonoPreparation.renderChannels(input,prepared,targetRate,true,cancelled);render(prepared,output,format,quality,root,cancelled)}finally{prepared.delete()}
 }
 fun render(input:File,output:File,format:Format,flacLevel:Int,root:File,cancelled:()->Boolean={false}){
  when(format){
   Format.WAV->VerifiedAudioCopy.save(input,DraftJournal.identity(input,cancelled),output,cancelled=cancelled)
   Format.WAV24->Pcm24Preparation.render(input,output,cancelled)
   Format.WAV16->Pcm16Preparation.render(input,output,0.0,cancelled)
   Format.MP3->{require(flacLevel in Mp3WavExport.bitrates(WavIO.read(input).sampleRate)){"Choose a supported MP3 bitrate for this rate"};CompressedEditExport.render(input,output,CompressedEditExport.Codec.MP3,flacLevel,root,cancelled)}
   Format.AAC,Format.OPUS->{
    val pcm=File(root,"platform_pcm_"+UUID.randomUUID()+".wav")
    try{Pcm16Preparation.render(input,pcm,0.0,cancelled);PlatformCompressedExport.render(pcm,output,if(format==Format.AAC)PlatformExportContract.Codec.AAC else PlatformExportContract.Codec.OPUS,flacLevel,cancelled)}finally{pcm.delete()}
   }
   Format.FLAC16,Format.FLAC24->{
    val pcm=File(root,"flac_pcm_"+UUID.randomUUID()+".wav")
    try{if(format==Format.FLAC24)Pcm24Preparation.render(input,pcm,cancelled)else Pcm16Preparation.render(input,pcm,0.0,cancelled);LosslessFlacExport.render(pcm,output,flacLevel,cancelled)}finally{pcm.delete()}
   }
  }
 }
}
