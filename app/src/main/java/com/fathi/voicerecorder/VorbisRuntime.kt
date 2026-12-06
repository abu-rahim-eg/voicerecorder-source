package com.fathi.voicerecorder

import java.io.File

/** Instance-owned Xiph Vorbis encoder. Not Opus, no cloud/device encoder substitution. */
internal class VorbisRuntime(output:File,rate:Int,private val channels:Int,kbps:Int):VorbisWavExport.Encoder {
 private var state:Long
 init {require(!output.exists() && channels in 1..2);try{System.loadLibrary("vrvorbis")}catch(e:LinkageError){throw IllegalStateException("Local Vorbis encoder unavailable",e)};state=create(output.absolutePath,rate,channels,kbps,java.security.SecureRandom().nextInt());check(state!=0L){"Unsupported local Vorbis configuration"}}
 private external fun create(path:String,rate:Int,channels:Int,kbps:Int,serial:Int):Long
 private external fun write(handle:Long,samples:ShortArray,frames:Int):Int
 private external fun finish(handle:Long):Int
 private external fun destroy(handle:Long)
 @Synchronized override fun encode(samples:ShortArray,frames:Int){check(state!=0L);require(frames in 1..65536 && samples.size>=frames*channels);check(write(state,samples,frames)==0){"Vorbis encoding failed"}}
 @Synchronized override fun finish(){check(state!=0L);check(finish(state)==0){"Vorbis finalization failed"}}
 @Synchronized override fun close(){if(state!=0L){destroy(state);state=0}}
}
