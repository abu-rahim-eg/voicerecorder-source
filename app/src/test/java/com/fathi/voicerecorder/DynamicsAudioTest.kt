package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class DynamicsAudioTest {
    @Test fun softKneeAndRatioHaveDefinedStaticCurve() {
        assertEquals(0.0,DynamicsAudio.compressionReduction(-40.0,-24.0,3.0,6.0),0.0)
        assertEquals(8.0,DynamicsAudio.compressionReduction(-12.0,-24.0,3.0,0.0),1e-10)
        assertEquals(0.5,DynamicsAudio.compressionReduction(-24.0,-24.0,3.0,6.0),1e-10)
        assertEquals(0.0,DynamicsAudio.compressionReduction(0.0,-24.0,1.0,6.0),0.0)
    }
    @Test fun compressorLinksChannelsAndEventuallyReduces() {
        val p=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR,thresholdDb=-20.0,ratio=4.0,attackMs=0.0,kneeDb=0.0),48000,2)
        val frame=floatArrayOf(1f,.5f);p.process(frame)
        assertEquals(.17782794,frame[0].toDouble(),1e-7)
        assertEquals(2.0,frame[0].toDouble()/frame[1],1e-7)
        assertEquals(15.0,p.maximumReduction,1e-8)
    }
    @Test fun limiterCeilingAndStereoLinkArePreserved() {
        val p=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,ceilingDb=-6.0),48000,2)
        val x=floatArrayOf(2f,1f);p.process(x)
        assertTrue(x[0]<=.5011883f);assertEquals(2.0,x[0].toDouble()/x[1],1e-6)
    }
    @Test fun zeroMixIsExactEvenForClippingInput() {
        for(kind in DynamicsAudio.Kind.values()) {
            val p=DynamicsAudio.Processor(DynamicsAudio.Parameters(kind,mix=0.0),48000,2)
            val x=floatArrayOf(3f,-2f);p.process(x);assertArrayEquals(floatArrayOf(3f,-2f),x,0f)
        }
    }
    @Test fun saturationZeroDriveIsExactAndDrivenIsBounded() {
        val identity=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,driveDb=0.0),16000,1)
        val x=floatArrayOf(.25f);identity.process(x);assertEquals(.25f,x[0],0f)
        val driven=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,driveDb=20.0),16000,1)
        val y=floatArrayOf(3f);driven.process(y);assertTrue(y[0]<=.100001f)
    }
    @Test fun deesserDetectsSibilanceMoreThanLowTone() {
        fun reduction(freq: Double): Double {
            val p=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.DEESSER,thresholdDb=-30.0,attackMs=0.0,frequencyHz=6000.0,deessMode=DynamicsAudio.DeessMode.WIDEBAND),48000,1)
            repeat(4800) { p.process(floatArrayOf((.5*kotlin.math.sin(2*Math.PI*freq*it/48000)).toFloat())) };return p.maximumReduction
        }
        assertTrue(reduction(6000.0)>reduction(200.0)+6)
    }
    @Test fun badParametersAndNonfiniteInputAreRejected() {
        for(p in listOf(DynamicsAudio.Parameters(DynamicsAudio.Kind.DEESSER,frequencyHz=6000.0),DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR,ratio=0.0),DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,driveDb=Double.NaN))) {
            try { p.validate(8000);fail() } catch(_: IllegalArgumentException) {}
        }
        val p=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR),48000,1)
        try { p.process(floatArrayOf(Float.NaN));fail() } catch(_:IllegalArgumentException) {}
    }
    @Test fun splitBandZeroReductionReconstructsOriginal() {
        val p=DynamicsAudio.Processor(DynamicsAudio.Parameters(DynamicsAudio.Kind.DEESSER,maximumReductionDb=0.0,deessMode=DynamicsAudio.DeessMode.SPLIT_BAND),48000,1)
        repeat(10000) {i ->val x=kotlin.math.sin(i*.13).toFloat();val frame=floatArrayOf(x);p.process(frame);assertEquals(x,frame[0],1e-7f)}
    }
    @Test fun rmsDetectorIsSlowerThanInstantPeakAtTransient() {
        val base=DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR,thresholdDb=-20.0,attackMs=0.0,kneeDb=0.0)
        val peak=DynamicsAudio.Processor(base,48000,1);val rms=DynamicsAudio.Processor(base.copy(detector=DynamicsAudio.Detector.RMS),48000,1)
        peak.process(floatArrayOf(1f));rms.process(floatArrayOf(1f));assertTrue(peak.maximumReduction>rms.maximumReduction)
    }
    @Test fun oversampledZeroMixAndDrivePreserveFramesAndExactSignal() {
        val (input,dir)=fixture();val before=input.readBytes()
        for((i,p) in listOf(DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,mix=0.0),DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,driveDb=0.0)).withIndex()) {
            val out=File(dir,"os$i.wav");DynamicsAudio.render(input,out,p);assertArrayEquals(before,out.readBytes())
        }
    }
    @Test fun oversampledWetPreservesDurationAndProducesFiniteBoundedAudio() {
        val (input,dir)=fixture();val out=File(dir,"wet.wav")
        val report=DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,driveDb=18.0))
        assertEquals(WavIO.read(input),WavIO.read(out));assertTrue(report.samplePeak.isFinite() && report.samplePeak<1)
    }
    @Test fun lookaheadLimiterPreservesFramesAndBoundsSamples() {
        val (input,dir)=fixture();val out=File(dir,"limited.wav")
        val report=DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,ceilingDb=-12.0,lookaheadMs=5.0,attackMs=20.0))
        assertEquals(WavIO.read(input),WavIO.read(out));assertTrue(report.samplePeak<=.251189);assertTrue(report.maximumGainReductionDb>0)
    }
    @Test fun lookaheadZeroMixPreservesExactSignal() {
        val (input,dir)=fixture();val out=File(dir,"drylimited.wav")
        DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,mix=0.0,lookaheadMs=50.0))
        assertArrayEquals(input.readBytes(),out.readBytes())
    }
    @Test fun oversamplingReducesFoldedThirdHarmonicOnNineKhzTone() {
        val dir=Files.createTempDirectory("saturation-alias").toFile();val input=File(dir,"tone.wav");val frames=16384
        RandomAccessFile(input,"rw").use {out ->out.write(ByteArray(44));repeat(frames) {i ->val bits=(.8*kotlin.math.sin(2*Math.PI*9000*i/48000)).toFloat().toBits();repeat(4) {out.write(bits ushr(it*8))}};WavIO.header(out,frames*4L,48000,1,32)}
        fun alias(factor: Int): Double {
            val out=File(dir,"wet$factor.wav");DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION,driveDb=18.0,oversampling=factor))
            val info=WavIO.read(out);var real=0.0;var imaginary=0.0
            RandomAccessFile(out,"r").use {r ->r.seek(info.dataOffset);repeat(frames) {i ->val x=Float.fromBits(Integer.reverseBytes(r.readInt())).toDouble();if(i in 512 until frames-512) {real+=x*kotlin.math.cos(2*Math.PI*21000*i/48000);imaginary+=x*kotlin.math.sin(2*Math.PI*21000*i/48000)}}}
            return kotlin.math.sqrt(real*real+imaginary*imaginary)
        }
        val base=alias(1);val oversampled=alias(8)
        assertTrue("8x must reduce folded third harmonic by at least20dB: base=$base 8x=$oversampled",oversampled<base/10)
    }
    @Test fun truePeakRequestCannotSilentlyFallBackToSampleOnly() {
        val (input,dir)=fixture();val out=File(dir,"guard.wav")
        try {DynamicsAudio.render(input,out,DynamicsAudio.Parameters(DynamicsAudio.Kind.LIMITER,truePeakGuard=true));fail()} catch(_: IllegalArgumentException) {}
        assertFalse(out.exists())
    }
    private fun fixture(): Pair<File,File> {
        val dir=Files.createTempDirectory("dynamics").toFile();val f=File(dir,"source.wav")
        RandomAccessFile(f,"rw").use { out ->out.write(ByteArray(44));repeat(4800) { n ->repeat(2) { c ->val x=(.7*kotlin.math.sin(2*Math.PI*440*n/48000)/(c+1)).toFloat().toBits();repeat(4) { out.write(x ushr(it*8)) } } };WavIO.header(out,4800*8L,48000,2,32) }
        return f to dir
    }
    @Test fun renderingPreservesFormatLengthOriginalAndCancellation() {
        val (input,dir)=fixture();val original=input.readBytes();val parameters=DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR)
        val out=File(dir,"result.wav");DynamicsAudio.render(input,out,parameters)
        assertEquals(WavIO.read(input),WavIO.read(out));assertArrayEquals(original,input.readBytes())
        val cancel=File(dir,"cancel.wav")
        try { DynamicsAudio.render(input,cancel,parameters) { true };fail() } catch(_:java.util.concurrent.CancellationException) {}
        assertFalse(cancel.exists())
        try { DynamicsAudio.render(input,out,parameters);fail() } catch(_:IllegalArgumentException) {}
        assertArrayEquals(original,input.readBytes())
    }
    @Test fun draftPairsAreAvailableAndLaterChangesInvalidateDynamics() {
        val (input,dir)=fixture()
        EnhancementDraft(input,dir).use { d ->
            d.renderDynamics(210,DynamicsAudio.Parameters(DynamicsAudio.Kind.COMPRESSOR));assertNotNull(d.stagePair(210))
            d.renderDynamics(220,DynamicsAudio.Parameters(DynamicsAudio.Kind.SATURATION));assertNotNull(d.stagePair(220))
            d.renderGain(-3.0,190);assertNull(d.stagePair(210));assertNull(d.stagePair(220))
        }
    }
}
