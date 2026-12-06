package com.fathi.voicerecorder

import kotlin.math.abs
import kotlin.math.log10

/** Digital interleaved sample peak, not SPL, RMS, loudness, true peak or a gate. */
internal object PcmLevelMeter {
    data class Level(val peak: Double) {
        val dbfs: Double get()=if(peak==0.0) Double.NEGATIVE_INFINITY else 20.0*log10(peak)
        fun fraction(floorDb: Double = -90.0): Float {
            require(floorDb.isFinite() && floorDb<0)
            return if(peak==0.0) 0f else ((dbfs-floorDb)/-floorDb).coerceIn(0.0,1.0).toFloat()
        }
    }
    fun measure(bytes: ByteArray,count: Int,bits: Int,channels: Int): Level? {
        require(bits in listOf(16,24,32) && channels in 1..2)
        val width=bits/8;require(count in 0..bytes.size && count%(width*channels)==0)
        var peak=0.0;var i=0
        while(i<count) {
            val value=when(bits) {
                16 -> ((bytes[i].toInt() and 255) or (bytes[i+1].toInt() shl 8)).toShort().toDouble()/32768.0
                24 -> ((bytes[i].toInt() and 255) or ((bytes[i+1].toInt() and 255) shl 8) or (bytes[i+2].toInt() shl 16)).toDouble()/8388608.0
                else -> Float.fromBits((bytes[i].toInt() and 255) or ((bytes[i+1].toInt() and 255) shl 8) or ((bytes[i+2].toInt() and 255) shl 16) or (bytes[i+3].toInt() shl 24)).toDouble()
            }
            if(!value.isFinite()) return null
            peak=maxOf(peak,abs(value));i+=width
        }
        return Level(peak)
    }
}
