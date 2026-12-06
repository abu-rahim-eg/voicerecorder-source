package com.fathi.voicerecorder

import java.io.Closeable
import java.io.File
import java.util.UUID

/** Ordered denoise -> EQ draft. A render transaction is never a saved recording. */
internal class EnhancementDraft(private val original: File,root: File,
    private val cancelled: () -> Boolean={false},
    private val measureLoudness:(File,()->Boolean)->LoudnessWavAnalysis.Result=LoudnessWavAnalysis::measure): Closeable {
    private val identity=DraftJournal.identity(original,cancelled)
    private val directory=File(root,"enhancement_"+UUID.randomUUID())
    private val base=File(directory,"base.wav")
    private val pairs=sortedMapOf<Int,Pair<File,File>>()
    private val draft: EditDraft
    init {
        check(directory.mkdirs()) { "Enhancement workspace unavailable" }
        try {
            // Explicit float working copy at unchanged rate/channels; never a replacement recording.
            // The end he set in the preview window bounds the whole chain: every stage after this one works on this copy.
            EqWavRender.renderForPreview(original,base,EqSnapshot.capture(EqEngine()),cancelled)
            draft=EditDraft(base,directory)
        } catch(e: Exception) { DraftWorkspace.remove(directory);throw e }
    }
    fun renderDenoise(stage: Int=0,renderer: (File,File)->Unit) {
        val job=draft.begin(stage)
        try { renderer(job.input,job.output);check(draft.accept(job,cancelled)) { "Denoise draft became stale" };pairs.keys.filter { it>=stage }.forEach { pairs.remove(it) };pairs[stage]=job.input to draft.latest() }
        catch(e: Exception) { runCatching { draft.discard(job) };throw e }
    }
    /** First-stage codec may require the exact original PCM rather than the float workspace. */
    fun renderOriginalDenoise(mix: Int,stage: Int=0,renderer: (File,File)->Unit) {
        require(mix in 0..100)
        renderDenoise(stage) { input,output ->
            require(input==base) { "Original-PCM denoise (Speex or WebRTC NSx) must precede float normalization. Move Normalize after denoise; original remains unchanged." }
            check(DraftJournal.identity(original,cancelled)==identity) { "Original changed before denoise" }
            val wet=File(directory,"original_denoise_"+UUID.randomUUID()+".wav")
            try {
                renderer(original,wet)
                AlignedPreviewPcm.save(input,wet,output,mix,cancelled)
                check(DraftJournal.identity(original,cancelled)==identity) { "Original changed during denoise" }
            } finally { wet.delete() }
        }
    }
    fun renderGaps(parameters:GapShortening.Parameters,stage:Int=975):GapShortening.Report {
        val job=draft.begin(stage)
        try {
            val report=GapShortening.render(job.input,job.output,parameters,cancelled)
            check(draft.accept(job,cancelled)) {"Gap draft became stale"}
            pairs.keys.filter {it>=stage}.forEach {pairs.remove(it)};pairs[stage]=job.input to draft.latest()
            return report
        } catch(e:Exception) {runCatching {draft.discard(job)};throw e}
    }
    fun renderEq(snapshot: EqSnapshot,mix: Int,stage: Int=1) {
        require(mix in 0..100)
        val job=draft.begin(stage);val wet=File(directory,"eq_"+UUID.randomUUID()+".wav")
        try {
            EqWavRender.render(job.input,wet,snapshot,cancelled)
            AlignedPreviewPcm.save(job.input,wet,job.output,mix,cancelled)
            check(draft.accept(job,cancelled)) { "EQ draft became stale" };pairs.keys.filter { it>=stage }.forEach { pairs.remove(it) };pairs[stage]=job.input to draft.latest()
        } catch(e: Exception) { runCatching { draft.discard(job) };throw e }
        finally { wet.delete() }
    }
    fun renderDynamics(stage: Int,parameters: DynamicsAudio.Parameters): DynamicsAudio.Report {
        val job=draft.begin(stage)
        try {
            val report=if(parameters.kind==DynamicsAudio.Kind.LIMITER && parameters.truePeakGuard) {
                require(parameters.mix==1.0) { "True-peak guard requires 100% wet mix. Choose sample mode for parallel mix." }
                val limited=File(directory,"limited_"+UUID.randomUUID()+".wav")
                try {
                    val baseReport=DynamicsAudio.render(job.input,limited,parameters.copy(truePeakGuard=false),cancelled)
                    val measured=LoudnessWavAnalysis.measure(limited,cancelled)
                    val factor=TruePeakGuard.attenuation(measured.truePeak,parameters.ceilingDb)
                    LevelWavRender.render(limited,job.output,factor,cancelled)
                    val verified=measureLoudness(job.output,cancelled)
                    check(verified.truePeakDb<=parameters.ceilingDb-TruePeakGuard.HEADROOM_DB+0.02) { "Measured true-peak guard failed; result not accepted" }
                    baseReport.copy(maximumGainReductionDb=baseReport.maximumGainReductionDb+(if(factor>0)-20*kotlin.math.log10(factor) else 0.0),samplePeak=baseReport.samplePeak*factor)
                } finally {limited.delete()}
            } else DynamicsAudio.render(job.input,job.output,parameters,cancelled)
            check(draft.accept(job,cancelled)) { "Dynamics draft became stale" }
            pairs.keys.filter { it>=stage }.forEach { pairs.remove(it) };pairs[stage]=job.input to draft.latest()
            return report
        } catch(e: Exception) { runCatching { draft.discard(job) };throw e }
    }
    fun renderGain(db: Double,stage: Int=2) = renderLevel(stage,LevelWavRender.factor(db))
    fun renderPeakMatch(stage: Int=3): Double {
        check(DraftJournal.identity(original,cancelled)==identity) { "Original changed before peak match" }
        val target=WavAnalysis.measure(original,cancelled).channels.maxOf { it.samplePeak }
        val current=WavAnalysis.measure(draft.inputBefore(stage),cancelled).channels.maxOf { it.samplePeak }
        val factor=LevelWavRender.matchFactor(target,current)
        renderLevel(stage,factor) {
            check(DraftJournal.identity(original,cancelled)==identity) { "Original changed during peak match" }
        }
        return factor
    }
    data class Normalized(val plan: Normalization.Plan,val achieved: LoudnessWavAnalysis.Result?)
    fun renderNormalize(stage: Int,request: Normalization.Request): Normalized {
        val input=draft.inputBefore(stage)
        val measuredIdentity=DraftJournal.identity(input,cancelled)
        val peak=WavAnalysis.measure(input,cancelled).channels.maxOf { it.samplePeak }
        val measured=if(request.mode!=Normalization.Mode.PEAK) measureLoudness(input,cancelled) else null
        val plan=Normalization.plan(request,peak,measured)
        check(DraftJournal.identity(input,cancelled)==measuredIdentity) { "Normalization input changed during planning" }
        if(request.mode==Normalization.Mode.LUFS_LIMITER) {
            val job=draft.begin(stage)
            val gained=File(directory,"loudness_gain_"+UUID.randomUUID()+".wav")
            val limited=File(directory,"loudness_limited_"+UUID.randomUUID()+".wav")
            try {
                check(job.input==input && DraftJournal.identity(job.input,cancelled)==measuredIdentity) { "Normalization input changed before render" }
                LevelWavRender.render(job.input,gained,plan.factor,cancelled)
                // One explicit linked sample limiter followed by measured constant TP attenuation.
                DynamicsAudio.render(gained,limited,DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.LIMITER,ceilingDb=request.ceilingDbtp!!,releaseMs=150.0,lookaheadMs=5.0),cancelled)
                val peakAfter=LoudnessWavAnalysis.measure(limited,cancelled)
                LevelWavRender.render(limited,job.output,TruePeakGuard.attenuation(peakAfter.truePeak,request.ceilingDbtp),cancelled)
                val verified=measureLoudness(job.output,cancelled)
                check(verified.truePeakDb<=request.ceilingDbtp-TruePeakGuard.HEADROOM_DB+0.02) {"Loudness limiter ceiling verification failed"}
                check(draft.accept(job,cancelled)) {"Normalization draft became stale"}
                pairs.keys.filter{it>=stage}.forEach{pairs.remove(it)};pairs[stage]=job.input to draft.latest()
                return Normalized(plan,verified)
            }catch(e:Exception){runCatching{draft.discard(job)};throw e}finally{gained.delete();limited.delete()}
        }
        val job=draft.begin(stage)
        try {
            check(job.input==input && DraftJournal.identity(job.input,cancelled)==measuredIdentity) { "Normalization input changed before render" }
            LevelWavRender.render(job.input,job.output,plan.factor,cancelled)
            val achieved=if(measured!=null) measureLoudness(job.output,cancelled) else null
            if(achieved!=null) check(achieved.truePeakDb<=request.ceilingDbtp!!-Normalization.HEADROOM_DB+0.02) { "Measured result exceeded guarded ceiling; result not accepted" }
            check(draft.accept(job,cancelled)) { "Normalization draft became stale" }
            pairs.keys.filter{it>=stage}.forEach{pairs.remove(it)};pairs[stage]=job.input to draft.latest()
            return Normalized(plan,achieved)
        } catch(e:Exception){runCatching{draft.discard(job)};throw e}
    }
    private fun renderLevel(stage: Int,factor: Double,beforeAccept:()->Unit={}) {
        val job=draft.begin(stage)
        try {
            LevelWavRender.render(job.input,job.output,factor,cancelled)
            beforeAccept()
            check(draft.accept(job,cancelled)) { "Level draft became stale" }
            pairs.keys.filter { it>=stage }.forEach { pairs.remove(it) };pairs[stage]=job.input to draft.latest()
        } catch(e: Exception) { runCatching { draft.discard(job) };throw e }
    }
    fun removeDenoise() { draft.invalidateFrom(0);pairs.clear() }
    fun removeEq() { draft.invalidateFrom(1);pairs.keys.filter {it>=1}.forEach {pairs.remove(it)} }
    fun stagePair(stage: Int): Pair<File,File>?=pairs[stage]
    fun wholePair(): Pair<File,File> = base to draft.latest()
    fun inputBefore(stage: Int): File=draft.inputBefore(stage)
    fun latest(): File=draft.latest()
    fun saveAs(output: File,saveCancelled: () -> Boolean={false}) {
        check(DraftJournal.identity(original,saveCancelled)==identity) { "Original changed during enhancement" }
        require(output.canonicalFile!=original.canonicalFile) { "Choose a separate output" }
        draft.saveAs(output,saveCancelled)
    }
    override fun close() { draft.close();DraftWorkspace.remove(directory) }
}
