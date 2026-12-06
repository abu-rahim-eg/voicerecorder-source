package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** Bounded 16k mono streaming STFT. Matched to pinned GTCRN periodic-Hann centered demo. */
internal object GtcrnAudio {
    fun interface SpectrumProcessor { fun process(interleavedComplex: FloatArray): FloatArray }
    fun render(source: File, output: File, processor: SpectrumProcessor,
               mixPercent: Int=100, cancelled: () -> Boolean={ false }) {
        require(mixPercent in 0..100)
        require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && source.canonicalFile!=output.canonicalFile) { "Choose a new output filename" }
        val sourceSnapshot=VerifiedWavSource.capture(source,cancelled);val info=sourceSnapshot.info
        require(info.sampleRate==16000 && info.channels==1) { "GTCRN currently requires a 16 kHz mono WAV. No silent rate/channel conversion is applied." }
        val frames=info.dataSize/info.frameSize
        require(frames>0 && frames*4<=0xffffffffL-36) { "Unsupported GTCRN output length" }
        val identity=sourceSnapshot.identity
        val window=DoubleArray(512) { sqrt(0.5-0.5*cos(2*PI*it/512)) }
        val temporary=File.createTempFile(".gtcrn_render_", ".wav.part",output.absoluteFile.parentFile)
        try {
            RandomAccessFile(source,"r").use { input -> RandomAccessFile(temporary,"rw").use { out ->
                out.write(ByteArray(44))
                val samples=SampleReader(input,info)
                val accumulated=DoubleArray(512);val normalization=DoubleArray(512)
                var written=0L
                fun writeBlock(paddedStart: Long, count: Int) {
                    for (k in 0 until count) {
                        val sourceIndex=paddedStart+k-256
                        if (sourceIndex in 0 until frames) {
                            check(normalization[k]>1e-10) { "Invalid overlap normalization" }
                            val wet=accumulated[k]/normalization[k]
                            val dry=samples.read(sourceIndex)
                            val value=(dry+(wet-dry)*(mixPercent/100.0)).toFloat()
                            require(value.isFinite()) { "Non-finite GTCRN result" }
                            val bits=value.toBits();repeat(4) { out.write(bits ushr (8*it)) };written++
                        }
                    }
                }
                val last=frames/256
                for (index in 0..last) {
                    if (cancelled()) throw CancellationException("GTCRN preview cancelled")
                    val real=DoubleArray(512) { k -> samples.read(reflect(index*256+k-256,frames))*window[k] }
                    val imaginary=DoubleArray(512)
                    AudioFft.transform(real,imaginary)
                    val spectrum=FloatArray(514)
                    for (bin in 0..256) { spectrum[bin*2]=real[bin].toFloat();spectrum[bin*2+1]=imaginary[bin].toFloat() }
                    val enhanced=processor.process(spectrum)
                    require(enhanced.size==514 && enhanced.all { it.isFinite() }) { "Invalid GTCRN spectrum" }
                    for (bin in 0..256) { real[bin]=enhanced[bin*2].toDouble();imaginary[bin]=enhanced[bin*2+1].toDouble() }
                    for (bin in 257..511) { real[bin]=real[512-bin];imaginary[bin]=-imaginary[512-bin] }
                    AudioFft.transform(real,imaginary,true)
                    for (k in 0..511) { accumulated[k]+=real[k]*window[k];normalization[k]+=window[k]*window[k] }
                    writeBlock(index*256,256)
                    for (k in 0..255) { accumulated[k]=accumulated[k+256];normalization[k]=normalization[k+256];accumulated[k+256]=0.0;normalization[k+256]=0.0 }
                }
                writeBlock((last+1)*256,256)
                check(written==frames) { "GTCRN output duration mismatch" }
                WavIO.header(out,written*4,16000,1,32);out.fd.sync()
            } }
            check(DraftJournal.identity(source,cancelled)==identity) { "GTCRN input changed during rendering" }
            if (cancelled()) throw CancellationException("GTCRN preview cancelled")
            Files.move(temporary.toPath(),output.toPath())
        } finally { temporary.delete() }
    }

    private fun reflect(index: Long, length: Long): Long {
        if (length==1L) return 0
        val period=2*(length-1);val modulo=((index%period)+period)%period
        return if (modulo<length) modulo else period-modulo
    }
    private class SampleReader(val input: RandomAccessFile, val info: WavIO.Info) {
        private val buffer=ByteArray(16384*info.frameSize)
        private var start=-1L
        private var count=0
        fun read(index: Long): Double {
            if (index<start || index>=start+count) {
                start=index/16384*16384;count=minOf(16384L,info.dataSize/info.frameSize-start).toInt()
                input.seek(info.dataOffset+start*info.frameSize);input.readFully(buffer,0,count*info.frameSize)
            }
            val offset=((index-start)*info.frameSize).toInt()
            val value=when(info.bits) {
                16 -> ((buffer[offset].toInt() and 255) or (buffer[offset+1].toInt() shl 8)).toShort().toDouble()/32768
                24 -> ((buffer[offset].toInt() and 255) or ((buffer[offset+1].toInt() and 255) shl 8) or (buffer[offset+2].toInt() shl 16)).toDouble()/8388608
                else -> Float.fromBits((buffer[offset].toInt() and 255) or ((buffer[offset+1].toInt() and 255) shl 8) or ((buffer[offset+2].toInt() and 255) shl 16) or (buffer[offset+3].toInt() shl 24)).toDouble()
            }
            require(value.isFinite()) { "Non-finite input sample" };return value
        }
    }
}
