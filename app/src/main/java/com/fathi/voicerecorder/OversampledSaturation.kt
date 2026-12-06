package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import java.nio.file.Files
import kotlin.math.*

/** 8x zero-stuff/FIR oversampling, tanh, FIR decimation. Fixed latency is compensated offline. */
internal object OversampledSaturation {
    private const val FACTOR=8
    private const val TAPS=257
    private const val DELAY=(TAPS-1)/FACTOR // two linear-phase filters, each (TAPS-1)/2 high-rate samples
    private val kernel=DoubleArray(TAPS) { i ->
        val n=i-(TAPS-1)/2
        val cutoff=0.05625 // 90% of original Nyquist in the 8x domain
        val sinc=if(n==0) 2*cutoff else sin(2*PI*cutoff*n)/(PI*n)
        sinc*(0.42-0.5*cos(2*PI*i/(TAPS-1))+0.08*cos(4*PI*i/(TAPS-1)))
    }.also { a ->val sum=a.sum();for(i in a.indices)a[i]/=sum }
    private class Fir {
        val ring=DoubleArray(TAPS);var cursor=0
        fun process(x: Double): Double {
            ring[cursor]=x;var result=0.0;var index=cursor
            for(k in kernel.indices) {result+=kernel[k]*ring[index];if(--index<0)index=TAPS-1}
            cursor=(cursor+1)%TAPS;return result
        }
    }
    fun render(input: File,output: File,p: DynamicsAudio.Parameters,cancelled: ()->Boolean): DynamicsAudio.Report {
        require(p.kind==DynamicsAudio.Kind.SATURATION && !output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
        val snapshot=VerifiedWavSource.capture(input,cancelled);val info=snapshot.info;require(info.encoding==3 && info.bits==32 && info.dataSize>0);p.validate(info.sampleRate)
        val identity=snapshot.identity
        val up=Array(info.channels) {Fir()};val down=Array(info.channels) {Fir()}
        val dryDelay=Array(info.channels) {DoubleArray(DELAY+1)}
        val drive=10.0.pow(p.driveDb/20);var peak=0.0
        val temporary=File.createTempFile(".saturation_render_", ".wav.part",output.absoluteFile.parentFile)
        try {
            RandomAccessFile(input,"r").use {source ->RandomAccessFile(temporary,"rw").use {target ->
                source.seek(info.dataOffset);target.write(ByteArray(44))
                val inBytes=ByteArray(4096*info.frameSize);val inBuffer=ByteBuffer.wrap(inBytes).order(ByteOrder.LITTLE_ENDIAN)
                val outBytes=ByteArray(4096*info.frameSize);val outBuffer=ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN);var outUsed=0
                val total=info.dataSize/info.frameSize;var remaining=info.dataSize;var inputUsed=0;var inputCount=0
                for(frame in 0 until total+DELAY) {
                    if(frame%512L==0L && cancelled())throw CancellationException("Oversampled saturation cancelled")
                    if(frame<total && inputUsed==inputCount) {inputCount=minOf(inBytes.size.toLong(),remaining).toInt();source.readFully(inBytes,0,inputCount);remaining-=inputCount;inputUsed=0}
                    for(c in 0 until info.channels) {
                        val dry=if(frame<total)inBuffer.getFloat(inputUsed+c*4).toDouble() else 0.0
                        require(dry.isFinite()) {"Non-finite saturation input"}
                        dryDelay[c][(frame%(DELAY+1)).toInt()]=dry
                        var wet=0.0
                        for(phase in 0 until FACTOR) {
                            val high=up[c].process(if(phase==0)dry*FACTOR else 0.0)
                            val y=down[c].process(tanh(high*drive)/drive)
                            if(phase==0)wet=y
                        }
                        if(frame>=DELAY) {
                            val original=dryDelay[c][((frame-DELAY)%(DELAY+1)).toInt()]
                            val y=if(p.mix==0.0 || p.driveDb==0.0)original else original*(1-p.mix)+wet*p.mix
                            require(y.isFinite() && y.toFloat().isFinite()) {"Non-finite saturation output"}
                            outBuffer.putFloat(outUsed+c*4,y.toFloat());peak=max(peak,abs(y.toFloat().toDouble()))
                        }
                    }
                    if(frame<total)inputUsed+=info.frameSize
                    if(frame>=DELAY) {outUsed+=info.frameSize;if(outUsed==outBytes.size) {target.write(outBytes,0,outUsed);outUsed=0}}
                }
                if(outUsed>0)target.write(outBytes,0,outUsed)
                WavIO.header(target,info.dataSize,info.sampleRate,info.channels,32);target.fd.sync()
            }}
            check(DraftJournal.identity(input,cancelled)==identity) {"Saturation input changed"}
            if(cancelled())throw CancellationException("Oversampled saturation cancelled")
            Files.move(temporary.toPath(),output.toPath());return DynamicsAudio.Report(0.0,peak)
        } finally {temporary.delete()}
    }
}
