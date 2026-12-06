package com.fathi.voicerecorder

/** Pinned BSD libFLAC, native verify enabled. One thread owns each encoder lifetime. */
internal class LibFlacRuntime(path:String,rate:Int,channels:Int,bits:Int,level:Int,frames:Long):AutoCloseable {
 private var handle:Long
 private val owner=Thread.currentThread()
 init{try{System.loadLibrary("vrflac")}catch(e:LinkageError){throw IllegalStateException("Lossless FLAC encoder is unavailable on this device",e)};handle=create(path,rate,channels,bits,level,frames);check(handle!=0L){"FLAC encoder rejected format or destination"}}
 private external fun create(path:String,rate:Int,channels:Int,bits:Int,level:Int,frames:Long):Long
 private external fun write(handle:Long,values:IntArray,frames:Int):Int
 private external fun finish(handle:Long):Int
 private external fun destroy(handle:Long)
 fun encode(values:IntArray,frames:Int){check(Thread.currentThread()===owner && handle!=0L);check(write(handle,values,frames)==0){"FLAC encoding or lossless verification failed"}}
 fun finish(){check(Thread.currentThread()===owner && handle!=0L);check(finish(handle)==0){"FLAC finish or lossless verification failed"}}
 override fun close(){check(Thread.currentThread()===owner);if(handle!=0L){destroy(handle);handle=0}}
}
