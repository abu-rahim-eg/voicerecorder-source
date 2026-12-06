package com.fathi.voicerecorder

/** Audition modes share one decoded timeline and never change exported EQ settings. */
internal enum class EqAudition { INPUT, RESULT, DIFFERENCE;
    fun sample(dry: Float, wet: Float): Float = when(this) {
        INPUT -> dry; RESULT -> wet; DIFFERENCE -> dry - wet
    }
}
