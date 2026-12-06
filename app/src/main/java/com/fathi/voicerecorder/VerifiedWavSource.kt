package com.fathi.voicerecorder

import java.io.File

/** Header and whole-file identity captured from the same stable source snapshot.
 * Not an atomic filesystem lock. Renderers still revalidate identity before publication. */
internal object VerifiedWavSource {
    data class Snapshot(val info: WavIO.Info, val identity: DraftJournal.Identity)
    fun capture(file: File, cancelled: () -> Boolean = { false }): Snapshot {
        val before = DraftJournal.identity(file, cancelled)
        val info = WavIO.read(file)
        check(DraftJournal.identity(file, cancelled) == before) { "WAV source changed while capturing format" }
        return Snapshot(info, before)
    }
}
