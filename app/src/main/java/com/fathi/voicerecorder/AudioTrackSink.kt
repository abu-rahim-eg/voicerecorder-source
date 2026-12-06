package com.fathi.voicerecorder

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Streaming stereo float output for [LiveMixEngine]. */
internal class AudioTrackSink(rate:Int,blockFrames:Int=2048):LiveMixEngine.Sink {
 private val track:AudioTrack
 init {
  val min=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_FLOAT)
  require(min>0){"This device cannot open float stereo output"}
  val size=maxOf(min,blockFrames*8*4)
  track=AudioTrack.Builder()
   .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
   .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
   .setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STREAM).build()
 }
 private var baseline=0L
 override fun write(samples:FloatArray){
  var at=0
  while(at<samples.size){
   val n=track.write(samples,at,samples.size-at,AudioTrack.WRITE_BLOCKING)
   if(n<0)throw IllegalStateException("Audio output write failed: "+n)
   at+=n
  }
 }
 override fun playedFrames():Long=(track.playbackHeadPosition.toLong() and 0xffffffffL)-baseline
 override fun start(){track.play()}
 override fun pause(){track.pause()}
 override fun flush(){track.flush();baseline=track.playbackHeadPosition.toLong() and 0xffffffffL}
 override fun release(){track.release()}
}
