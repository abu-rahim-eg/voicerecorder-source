package com.fathi.voicerecorder

/** Local SpeexDSP1.2.1 floating-point preprocessor. AGC off, no unsupported dereverb/VAD controls. */
internal class SpeexRuntime(rate: Int, suppressionDb: Int) : AutoCloseable, SpeexAudio.Processor {
    private var state: Long
    init {
  check(DenoiseAvailability.SPEEX) {"Denoise engine disabled"}
        require(rate in SpeexAudio.rates && suppressionDb in -100..0)
        try { synchronized(SpeexRuntime::class.java) { System.loadLibrary("vrspeex") } }
        catch(e: LinkageError) { throw IllegalStateException("Speex native component could not load on this device",e) }
        state=create(rate,rate/50,suppressionDb)
        check(state!=0L) { "Could not create Speex processor" }
    }
    private external fun create(rate: Int,frames: Int,suppressionDb: Int): Long
    private external fun process(state: Long,samples: ShortArray): Int
    private external fun destroy(state: Long)
    override fun process(samples: ShortArray) { check(state!=0L);check(process(state,samples)==0) { "Speex frame failed" } }
    override fun close() { if(state!=0L) { destroy(state);state=0 } }
}
