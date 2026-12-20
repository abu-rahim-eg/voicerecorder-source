package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.nio.file.Files
import kotlin.math.*

/** Original linked-channel DSP, streaming float WAV. No model download or resampling. */
internal object DynamicsAudio {
    enum class Kind(val label: String) { COMPRESSOR("Compressor"), SATURATION("Saturation"), DEESSER("De-esser"), LIMITER("Limiter") }
    enum class Detector { PEAK, RMS }
    enum class DeessMode { WIDEBAND, SPLIT_BAND }
    /** The detector and de-esser mode said in words, so no enum name reaches the user. */
    fun spoken(detector: Detector): String = when (detector) { Detector.PEAK -> "peak"; Detector.RMS -> "RMS" }
    fun spoken(mode: DeessMode): String = when (mode) { DeessMode.WIDEBAND -> "wideband"; DeessMode.SPLIT_BAND -> "split band" }
    data class Parameters(
        val kind: Kind,
        val thresholdDb: Double = -24.0,
        val ratio: Double = 3.0,
        val attackMs: Double = 10.0,
        val releaseMs: Double = 150.0,
        val kneeDb: Double = 6.0,
        val makeupDb: Double = 0.0,
        val driveDb: Double = 6.0,
        val frequencyHz: Double = 6000.0,
        val maximumReductionDb: Double = 12.0,
        val ceilingDb: Double = -1.0,
        val truePeakGuard: Boolean = false,
        val lookaheadMs: Double = 5.0,
        val oversampling: Int = 1,
        val detector: Detector = Detector.PEAK,
        val rmsWindowMs: Double = 10.0,
        val deessMode: DeessMode = DeessMode.SPLIT_BAND,
        val mix: Double = 1.0,
        /** Spoken note filled when an older saved setting was migrated. Never serialized. */
        val notice: String = ""
    ) {
        fun validate(rate: Int) {
            require(rate in 8000..192000) { "This file's sample rate is not one Studio Pro can work with. Nothing was changed." }
            require(oversampling in listOf(1,8)) { SettingsRefusal.say("oversampling", "off or eight times") }
            require(listOf(thresholdDb,ratio,attackMs,releaseMs,kneeDb,makeupDb,driveDb,frequencyHz,maximumReductionDb,ceilingDb,rmsWindowMs,lookaheadMs,mix).all { it.isFinite() }) { "Every dynamics setting has to be a real number. Nothing was changed." }
            require(thresholdDb in -80.0..0.0) { SettingsRefusal.say("compressor threshold", "from minus 80 to 0 decibels") }
            require(ratio in 1.0..40.0) { SettingsRefusal.say("ratio", "from 1 to 40") }
            require(attackMs in 0.0..200.0) { SettingsRefusal.say("attack", "from 0 to 200 milliseconds") }
            require(releaseMs in 1.0..3000.0) { SettingsRefusal.say("release", "from 1 to 3 seconds") }
            require(kneeDb in 0.0..24.0) { SettingsRefusal.say("knee", "from 0 to 24 decibels") }
            require(makeupDb in -24.0..24.0) { SettingsRefusal.say("makeup gain", "from minus 24 to 24 decibels") }
            require(driveDb in 0.0..30.0) { SettingsRefusal.say("drive", "from 0 to 30 decibels") }
            require(maximumReductionDb in 0.0..40.0) { SettingsRefusal.say("maximum reduction", "from 0 to 40 decibels") }
            require(ceilingDb in -24.0..0.0) { SettingsRefusal.say("ceiling", "from minus 24 to 0 decibels") }
            require(lookaheadMs in 0.0..50.0) { SettingsRefusal.say("lookahead", "from 0 to 50 milliseconds") }
            require(rmsWindowMs in 1.0..200.0) { SettingsRefusal.say("RMS window", "from 1 to 200 milliseconds") }
            require(mix in 0.0..1.0) { SettingsRefusal.say("wet mix", "from 0 to 100 percent") }
            if(kind==Kind.DEESSER) require(frequencyHz in 1000.0..(rate*0.45).coerceAtMost(16000.0)) { SettingsRefusal.say("de-esser centre frequency", "from 1000 hertz to 45 percent of this file's sample rate, and no more than 16000 hertz") }
        }
    }
    data class Report(val maximumGainReductionDb: Double, val samplePeak: Double)
    /** Positive reduction in dB; quadratic soft knee, unity below the knee. */
    fun compressionReduction(levelDb: Double, thresholdDb: Double, ratio: Double, kneeDb: Double): Double {
        val over=levelDb-thresholdDb
        val slope=1.0-1.0/ratio
        return when {
            kneeDb<=0.0 -> max(0.0,over)*slope
            over < -kneeDb/2 -> 0.0
            over > kneeDb/2 -> over*slope
            else -> slope*(over+kneeDb/2).pow(2)/(2*kneeDb)
        }
    }
    internal class Processor(val settings: Parameters, val rate: Int, val channels: Int) {
        private val attack: Double
        private val release: Double
        private val makeup: Double
        private val drive: Double
        private val ceiling: Double
        private val deessFilters: Array<BiquadFilter>
        private val splitLow=DoubleArray(channels)
        private val splitCoefficient=exp(-2*PI*settings.frequencyHz.coerceAtMost(rate*0.45)/rate)
        private val rmsCoefficient=exp(-1.0/(rate*settings.rmsWindowMs/1000))
        private var rmsEnergy=0.0
        private var reduction=0.0
        var maximumReduction=0.0; private set
        var peak=0.0; private set
        init {
            settings.validate(rate);require(channels in 1..2)
            attack=if(settings.attackMs==0.0) 0.0 else exp(-1.0/(rate*settings.attackMs/1000))
            release=exp(-1.0/(rate*settings.releaseMs/1000))
            makeup=10.0.pow(settings.makeupDb/20);drive=10.0.pow(settings.driveDb/20);ceiling=10.0.pow(settings.ceilingDb/20)
            deessFilters=Array(channels) { BiquadFilter().also { if(settings.kind==Kind.DEESSER) it.configureBandpass(settings.frequencyHz.toFloat(),0.8f,rate) } }
        }
        fun process(frame: FloatArray) {
            require(frame.size==channels && frame.all { it.isFinite() }) { "Non-finite dynamics input" }
            var detector=if(settings.kind==Kind.DEESSER) frame.indices.maxOf { abs(deessFilters[it].process(frame[it]).toDouble()) } else frame.maxOf { abs(it.toDouble()) }
            if(settings.kind==Kind.COMPRESSOR && settings.detector==Detector.RMS) {
                rmsEnergy=rmsCoefficient*rmsEnergy+(1-rmsCoefficient)*frame.maxOf { it.toDouble()*it }
                detector=sqrt(rmsEnergy)
            }
            val level=20*log10(max(detector,1e-20))
            val required=when(settings.kind) {
                Kind.COMPRESSOR -> compressionReduction(level,settings.thresholdDb,settings.ratio,settings.kneeDb)
                Kind.DEESSER -> min(settings.maximumReductionDb,compressionReduction(level,settings.thresholdDb,settings.ratio,settings.kneeDb))
                Kind.LIMITER -> max(0.0,level-settings.ceilingDb)
                Kind.SATURATION -> 0.0
            }
            // Limiter attacks immediately; compressor/de-esser use editable attack. Release is smooth.
            val coefficient=if(required>reduction) { if(settings.kind==Kind.LIMITER) 0.0 else attack } else release
            reduction=coefficient*reduction+(1-coefficient)*required
            maximumReduction=max(maximumReduction,reduction)
            val gain=10.0.pow(-reduction/20)
            for(c in frame.indices) {
                val dry=frame[c].toDouble()
                val wet=when(settings.kind) {
                    Kind.SATURATION -> if(settings.driveDb==0.0) dry else tanh(dry*drive)/drive
                    Kind.COMPRESSOR -> dry*gain*makeup
                    Kind.DEESSER -> if(settings.deessMode==DeessMode.WIDEBAND)dry*gain else {
                        // Complementary one-pole crossover: low + high == dry at unity reduction.
                        splitLow[c]=(1-splitCoefficient)*dry+splitCoefficient*splitLow[c]
                        splitLow[c]+(dry-splitLow[c])*gain
                    }
                    Kind.LIMITER -> (dry*gain).coerceIn(-ceiling,ceiling)
                }
                val result=if(settings.mix==0.0) dry else dry*(1-settings.mix)+wet*settings.mix
                require(result.isFinite() && result.toFloat().isFinite()) { "Dynamics output exceeded float range" }
                frame[c]=result.toFloat();peak=max(peak,abs(frame[c].toDouble()))
            }
        }
    }
    fun render(input: File,output: File,parameters: Parameters,cancelled: ()->Boolean={false}): Report {
        require(!parameters.truePeakGuard) { "Measured true-peak guard requires the verified enhancement draft path" }
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile) { "Choose a new dynamics output" }
        val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.encoding==3 && info.bits==32 && info.dataSize>0) { "Dynamics working input must be nonempty float WAV" }
        if(parameters.kind==Kind.LIMITER)return LookaheadLimiter.render(input,output,parameters,cancelled)
        if(parameters.kind==Kind.SATURATION && parameters.oversampling==8)return OversampledSaturation.render(input,output,parameters,cancelled)
        val processor=Processor(parameters,info.sampleRate,info.channels)
        val identity=snapshot.identity
        val temporary=File.createTempFile(".dynamics_render_", ".wav.part",output.absoluteFile.parentFile)
        try {
            RandomAccessFile(input,"r").use { source -> RandomAccessFile(temporary,"rw").use { target ->
                source.seek(info.dataOffset);target.write(ByteArray(44))
                val bytes=ByteArray(4096*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val frame=FloatArray(info.channels);var remaining=info.dataSize
                while(remaining>0) {
                    if(cancelled())throw CancellationException("Dynamics render cancelled")
                    val n=minOf(remaining,bytes.size.toLong()).toInt();source.readFully(bytes,0,n)
                    for(offset in 0 until n step info.frameSize) {
                        for(c in frame.indices) frame[c]=buffer.getFloat(offset+c*4)
                        processor.process(frame)
                        for(c in frame.indices) buffer.putFloat(offset+c*4,frame[c])
                    }
                    target.write(bytes,0,n);remaining-=n
                }
                WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
            } }
            check(DraftJournal.identity(input,cancelled)==identity) { "Dynamics input changed" }
            if(cancelled())throw CancellationException("Dynamics render cancelled")
            Files.move(temporary.toPath(),output.toPath());return Report(processor.maximumReduction,processor.peak)
        } finally { temporary.delete() }
    }
}
