package com.fathi.voicerecorder

/** Processing state is separate from stage inclusion and audition selection. */
internal object EffectBypass {
    fun applies(included: Boolean, bypass: Boolean, wholeChainBypass: Boolean=false): Boolean =
        included && !bypass && !wholeChainBypass
    fun mix(retainedMix: Int, bypass: Boolean): Int {
        require(retainedMix in 0..100)
        return if(bypass) 0 else retainedMix
    }
}
