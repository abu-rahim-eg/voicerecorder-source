package com.fathi.voicerecorder

internal class LameRuntime(rate: Int,channels: Int,bitrate: Int) : AutoCloseable, Mp3WavExport.Encoder {
    private var state: Long
    override val channelCount=channels
    override val sampleRate=rate
    init {
        try { System.loadLibrary("mp3lame");System.loadLibrary("vrlame") }
        catch(e: LinkageError) { throw IllegalStateException("MP3 native encoder could not load",e) }
        state=create(rate,channels,bitrate);check(state!=0L) { "Unsupported MP3 encoder configuration" }
    }
    private external fun create(rate: Int,channels: Int,bitrate: Int): Long
    private external fun encode(state: Long,samples: ShortArray,frames: Int,channels: Int,output: ByteArray): Int
    private external fun finish(state: Long,output: ByteArray,tag: Boolean): Int
    private external fun destroy(state: Long)
    override fun encode(samples: ShortArray,frames: Int,channels: Int,output: ByteArray): Int { check(state!=0L);require(frames in 1..65536 && channels==channelCount && samples.size>=frames*channels && output.isNotEmpty());return encode(state,samples,frames,channels,output) }
    override fun flush(output: ByteArray): Int { check(state!=0L);return finish(state,output,false) }
    override fun tag(output: ByteArray): Int { check(state!=0L);return finish(state,output,true) }
    override fun close() { if(state!=0L) { destroy(state);state=0L } }
}
