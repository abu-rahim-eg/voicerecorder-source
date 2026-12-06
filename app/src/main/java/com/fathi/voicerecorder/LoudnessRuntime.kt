package com.fathi.voicerecorder

/** Pinned libebur1281.2.6 + scalar SpeexDSP1.2.1 analysis-only resampling. No output DSP. */
internal class LoudnessRuntime(rate: Int,channels: Int): AutoCloseable {
 private var state=0L
 init {
  require(rate in 8000..192000 && channels in 1..2)
  try { System.loadLibrary("vrloudness") } catch(e:LinkageError) { throw IllegalStateException("Loudness measurement component could not load",e) }
  state=create(rate,channels);check(state!=0L)
 }
 private external fun create(rate: Int,channels: Int): Long
 private external fun add(state: Long,data: FloatArray,frames: Int)
 private external fun finish(state: Long): DoubleArray
 private external fun destroy(state: Long)
 @Synchronized fun add(data: FloatArray,frames: Int) {check(state!=0L);add(state,data,frames)}
 @Synchronized fun finish(): DoubleArray {check(state!=0L);return finish(state)}
 @Synchronized override fun close() {if(state!=0L){destroy(state);state=0}}
}
