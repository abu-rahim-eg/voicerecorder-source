package com.fathi.voicerecorder

import kotlin.math.sqrt

/** Attenuation only, for matched listening. Does not alter saved data or the raw residual. */
internal object ListeningLevelMatch {
    fun gains(original: WavAnalysis.Result,processed: WavAnalysis.Result): Pair<Float,Float> {
        require(original.channels.isNotEmpty() && processed.channels.isNotEmpty())
        val a=sqrt(original.channels.map { it.rms*it.rms }.average())
        val b=sqrt(processed.channels.map { it.rms*it.rms }.average())
        require(a.isFinite() && b.isFinite() && a>=0 && b>=0)
        return if(a==0.0 || b==0.0)1f to 1f else {val target=minOf(a,b);(target/a).toFloat() to (target/b).toFloat()}
    }
}
