package com.fathi.voicerecorder

import kotlin.math.roundToInt
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/** Media3 streaming EQ. Region masks delay samples, not the timeline or dry audition.
 * A setting change drains the previous fixed snapshot before starting the next one.
 * Flush/seek discards buffered samples; EOS drains once. */
@UnstableApi
class EqAudioProcessor(private val engine: EqEngine) : BaseAudioProcessor() {
    private var stream: EqStream?=null
    private var signature:EqSnapshot?=null
    @Volatile internal var audition = EqAudition.RESULT
    private fun clear(){stream=null;signature=null}
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        clear()
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET
    }
    override fun onFlush(){clear()}
    override fun onReset(){clear()}
    private fun emit(samples:FloatArray){
        val floating=inputAudioFormat.encoding==C.ENCODING_PCM_FLOAT
        val out=replaceOutputBuffer(samples.size*if(floating)4 else 2)
        for(y in samples){require(y.isFinite());if(floating)out.putFloat(y.coerceIn(-1f,1f))else out.putShort((y*32768f).roundToInt().coerceIn(-32768,32767).toShort())};out.flip()
    }
    override fun queueInput(inputBuffer:ByteBuffer){
        val channels=inputAudioFormat.channelCount;val floating=inputAudioFormat.encoding==C.ENCODING_PCM_FLOAT;val bytes=if(floating)4 else 2
        require(channels>0 && inputBuffer.remaining()%(bytes*channels)==0){"Unaligned EQ audio block"}
        if(!inputBuffer.hasRemaining())return
        val snapshot=EqSnapshot.capture(engine);val selected=audition
        var tail=FloatArray(0)
        if(signature!=snapshot){
            // Validate next settings before draining the existing timeline.
            val replacement=EqStream(snapshot,channels,inputAudioFormat.sampleRate)
            tail=stream?.finish(selected) ?: FloatArray(0);stream=replacement;signature=snapshot
        }
        val samples=FloatArray(inputBuffer.remaining()/bytes){if(floating)inputBuffer.float else inputBuffer.short/32768f}
        val processed=stream!!.process(samples,selected)
        emit(if(tail.isEmpty())processed else tail+processed)
    }
    override fun onQueueEndOfStream(){emit(stream?.finish(audition) ?: FloatArray(0))}
}
