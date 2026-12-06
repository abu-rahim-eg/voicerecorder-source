package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** Streaming sample-domain measurements only. Not LUFS, true peak or a listening verdict. */
object WavAnalysis {
    data class Channel(val samplePeak: Double, val rms: Double, val fullScaleSamples: Long) {
        val peakDbfs: Double get() = if (samplePeak == 0.0) Double.NEGATIVE_INFINITY else 20 * log10(samplePeak)
        val rmsDbfs: Double get() = if (rms == 0.0) Double.NEGATIVE_INFINITY else 20 * log10(rms)
    }
    data class Result(val frames: Long, val sampleRate: Int, val channels: List<Channel>) {
        val durationSeconds: Double get() = frames.toDouble() / sampleRate
    }

    fun measure(file: File, cancelled: () -> Boolean = { false }): Result {
        val initialLength = file.length()
        val initialModified = file.lastModified()
        val info = WavIO.read(file)
        val peaks = DoubleArray(info.channels)
        val squares = DoubleArray(info.channels)
        val compensation = DoubleArray(info.channels)
        val fullScale = LongArray(info.channels)
        val bytesPerSample = info.bits / 8
        val buffer = ByteArray((64 * 1024 / info.frameSize) * info.frameSize)
        RandomAccessFile(file,"r").use { input ->
            input.seek(info.dataOffset)
            var remaining = info.dataSize
            while (remaining > 0) {
                if (cancelled()) throw CancellationException("Audio measurement cancelled")
                val count = minOf(remaining, buffer.size.toLong()).toInt()
                input.readFully(buffer,0,count)
                var offset = 0
                while (offset < count) {
                    for (channel in 0 until info.channels) {
                        val value = when (info.bits) {
                            16 -> ((buffer[offset].toInt() and 255) or (buffer[offset+1].toInt() shl 8))
                                .toShort().toDouble() / 32768.0
                            24 -> ((buffer[offset].toInt() and 255) or
                                ((buffer[offset+1].toInt() and 255) shl 8) or
                                (buffer[offset+2].toInt() shl 16)).toDouble() / 8388608.0
                            else -> {
                                val bits = (buffer[offset].toInt() and 255) or
                                    ((buffer[offset+1].toInt() and 255) shl 8) or
                                    ((buffer[offset+2].toInt() and 255) shl 16) or
                                    (buffer[offset+3].toInt() shl 24)
                                Float.fromBits(bits).toDouble()
                            }
                        }
                        require(value.isFinite()) { "Non-finite floating-point audio sample" }
                        val magnitude = abs(value)
                        peaks[channel] = maxOf(peaks[channel], magnitude)
                        // Integer positive rail is below +1.0; count both signed endpoint rails.
                        val positiveRail = when (info.bits) {
                            16 -> 32767.0 / 32768.0
                            24 -> 8388607.0 / 8388608.0
                            else -> 1.0
                        }
                        if (value <= -1.0 || value >= positiveRail) fullScale[channel]++
                        // Compensated summation keeps long recordings stable with fixed memory.
                        val term = value * value - compensation[channel]
                        val sum = squares[channel] + term
                        compensation[channel] = (sum - squares[channel]) - term
                        squares[channel] = sum
                        offset += bytesPerSample
                    }
                }
                remaining -= count
            }
        }
        if (cancelled()) throw CancellationException("Audio measurement cancelled")
        check(file.length() == initialLength && file.lastModified() == initialModified) {
            "Recording changed during measurement; measure a finished, unchanged recording"
        }
        val frames = info.dataSize / info.frameSize
        return Result(frames, info.sampleRate, peaks.indices.map { channel ->
            Channel(peaks[channel], if (frames == 0L) 0.0 else sqrt(squares[channel] / frames), fullScale[channel])
        })
    }
}
