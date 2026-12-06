package com.fathi.voicerecorder

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** One local playback worker. Settings take effect at bounded block boundaries without inference. */
internal class ContinuousPreview(private val original: File, private val processed: File,
                                 private val previewEq: EqEngine?=null,
                                 private val retired: (File) -> Unit={},
                                 private val released: ()->Unit={},
                                 private val failure: (Exception) -> Unit,initialOriginalGain: Float=1f,initialProcessedGain: Float=1f) : AutoCloseable {
    private val info=WavIO.read(original)
    private val frameCount=info.dataSize/info.frameSize
    private val executor=Executors.newSingleThreadExecutor()
    @Volatile private var active=true
    @Volatile var playing=false
    @Volatile var loop=false
    @Volatile var mix=100
    @Volatile var matchLevels=false
    @Volatile private var originalListenGain=initialOriginalGain
    @Volatile private var processedListenGain=initialProcessedGain
    @Volatile var side=AlignedPreviewPcm.Side.PROCESSED
    private val requestedFrame=AtomicLong(-1)
    @Volatile private var positionFrame=0L
    val durationMs: Long get()=frameCount*1000/info.sampleRate
    val positionMs: Long get()=positionFrame*1000/info.sampleRate
    fun setListeningGains(original:Float,processed:Float){require(original.isFinite() && processed.isFinite() && original in 0f..1f && processed in 0f..1f);originalListenGain=original;processedListenGain=processed}
    fun seekTo(ms: Long) { requestedFrame.set((ms.coerceIn(0,durationMs)*info.sampleRate/1000).coerceAtMost(frameCount)) }
    fun togglePlaying() {
        if (!playing && positionFrame >= frameCount) requestedFrame.set(0)
        playing = !playing
    }
    private data class Replacement(val original: File,val processed: File,val side: AlignedPreviewPcm.Side,val release: ()->Unit,val originalGain: Float,val processedGain: Float)
    private val replacement=PreviewReplacement<Replacement>()
    fun invalidateResult() { replacement.invalidate { side=AlignedPreviewPcm.Side.ORIGINAL }?.let { ResourceCleanup.all({retired(it.processed)},{it.release()}) } }
    fun replacePair(original: File,processed: File,side: AlignedPreviewPcm.Side,release: ()->Unit={},originalGain: Float=1f,processedGain: Float=1f) {
        val a=WavIO.read(original);val b=WavIO.read(processed)
        require(a.sampleRate==info.sampleRate && a.channels==info.channels && a.dataSize/a.frameSize==frameCount && b.sampleRate==a.sampleRate && b.channels==a.channels && b.dataSize/b.frameSize==frameCount) { "Replacement preview must remain aligned" }
        check(active);replacement.offer(Replacement(original,processed,side,release,originalGain,processedGain))?.let { ResourceCleanup.all({retired(it.processed)},{it.release()}) }
    }
    init { executor.execute { run() } }
    private fun run() {
        var track: AudioTrack?=null
        var currentPair: AlignedPreviewPcm?=null
        var currentFile=processed
        var currentRelease=released
        val liveEq=previewEq?.let {EqChain(it,false,true)}
        try {
            var pair=AlignedPreviewPcm(original,processed);currentPair=pair
            run {
                val channel=if(pair.channels==1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
                val block=(pair.rate/100).coerceAtLeast(1)
                val min=AudioTrack.getMinBufferSize(pair.rate,channel,AudioFormat.ENCODING_PCM_FLOAT)
                check(min>0) { "Float preview output is unavailable" }
                val audio=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(pair.rate).setChannelMask(channel).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
                    .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min,block*pair.channels*4*2)).build()
                track=audio;check(audio.state==AudioTrack.STATE_INITIALIZED)
                var cursor=0L;var running=false;var origin=0L;var head=0L
                while(active) {
                    replacement.adopt { update ->
                        val next=try {AlignedPreviewPcm(update.original,update.processed)} catch(e:Exception) {ResourceCleanup.afterFailure(e,{retired(update.processed)},{update.release()});throw e}
                        val old=pair;val oldFile=currentFile;val oldRelease=currentRelease;currentRelease=update.release;pair=next;currentPair=next;currentFile=update.processed;side=update.side;originalListenGain=update.originalGain;processedListenGain=update.processedGain;ResourceCleanup.all({old.close()},{if(oldFile!=currentFile) retired(oldFile)},{oldRelease()})
                    }
                    val seek=requestedFrame.getAndSet(-1)
                    if(seek>=0) { liveEq?.reset();audio.pause();audio.flush();cursor=seek;origin=seek;head=audio.playbackHeadPosition.toLong() and 0xffffffffL;positionFrame=seek;running=false }
                    if(!playing) {
                        if(running) { audio.pause();running=false }
                        Thread.sleep(10);continue
                    }
                    if(!running) { audio.play();running=true }
                    if(cursor>=pair.frames) {
                        positionFrame=(origin+((audio.playbackHeadPosition.toLong() and 0xffffffffL)-head)).coerceIn(0,pair.frames)
                        if(positionFrame>=pair.frames) { if(loop) seekTo(0) else { playing=false;audio.pause();running=false } }
                        Thread.sleep(5);continue
                    }
                    val count=minOf(block.toLong(),pair.frames-cursor).toInt()
                    val selectedSide=side
                    val samples=pair.read(cursor,count,if(liveEq==null)selectedSide else AlignedPreviewPcm.Side.ORIGINAL,mix,if(matchLevels)originalListenGain else 1f,if(matchLevels)processedListenGain else 1f)
                    if(liveEq!=null) {
                        liveEq.prepare(pair.channels,pair.rate)
                        for(i in samples.indices) {val dry=samples[i];val wet=liveEq.process(dry,i%pair.channels);samples[i]=PreviewSampleMix.sample(dry,wet,selectedSide,mix)}
                    }
                    // Hardware float PCM clamps overrange output. Masters remain unclipped float WAV.
                    for(i in samples.indices) samples[i]=samples[i].coerceIn(-1f,1f)
                    var offset=0
                    while(active && offset<samples.size) {
                        val written=audio.write(samples,offset,samples.size-offset,AudioTrack.WRITE_BLOCKING)
                        check(written>0) { "Preview audio write failed: $written" };offset+=written
                    }
                    cursor+=count
                    positionFrame=(origin+((audio.playbackHeadPosition.toLong() and 0xffffffffL)-head)).coerceIn(0,pair.frames)
                }
            }
        } catch(e: Exception) { if(active) { playing=false;failure(e) } }
        finally {
            active=false;playing=false
            val pending=replacement.close()
            ResourceCleanup.all(
                {executor.shutdown()},
                {currentPair?.close()},
                {retired(currentFile)},
                {currentRelease()},
                {pending?.let { ResourceCleanup.all({retired(it.processed)},{it.release()}) }},
                {track?.run {try {stop()} finally {release()}}}
            )
        }
    }
    fun awaitClosed() { check(executor.awaitTermination(30,TimeUnit.SECONDS)) { "Preview worker did not stop" } }
    override fun close() { active=false;playing=false;executor.shutdown() }
}
