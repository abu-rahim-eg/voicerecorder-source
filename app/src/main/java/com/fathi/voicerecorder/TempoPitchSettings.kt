package com.fathi.voicerecorder

import android.content.Context

/** Last used tempo/pitch window values. Global, not per file. Pitch is stored in quarter semitones (4 = one semitone); tempo stays in whole percent. Plain numbers and switches only; no audio. */
object TempoPitchSettings {
    data class Values(
        val tempoPercent: Int = 100, val pitchQuarters: Int = 0, val keepPitch: Boolean = true,
        val previewEdited: Boolean = true, val format: TempoPitchFormat? = null
    ) {
        /** Out-of-range or tape-style values are made safe. */
        fun sanitized() = copy(
            tempoPercent = tempoPercent.coerceIn(50, 200),
            pitchQuarters = if (keepPitch) PitchSteps.clamp(pitchQuarters) else 0
        )
    }

    interface Store {
        fun getInt(key: String, default: Int): Int
        fun getBoolean(key: String, default: Boolean): Boolean
        fun getString(key: String): String?
        fun clear()
        fun commit(ints: Map<String, Int>, booleans: Map<String, Boolean>, string: Pair<String, String?>)
    }

    private const val TEMPO = "tempo_percent"; private const val PITCH = "pitch_quarters"
    private const val KEEP = "keep_pitch"; private const val LIVE = "preview_edited"; private const val FORMAT = "format"

    fun load(store: Store): Values = Values(
        store.getInt(TEMPO, 100), store.getInt(PITCH, 0), store.getBoolean(KEEP, true), store.getBoolean(LIVE, true),
        runCatching { TempoPitchFormat.valueOf(store.getString(FORMAT) ?: "") }.getOrNull()
    ).sanitized()

    fun save(store: Store, v: Values) {
        val s = v.sanitized()
        store.commit(mapOf(TEMPO to s.tempoPercent, PITCH to s.pitchQuarters), mapOf(KEEP to s.keepPitch, LIVE to s.previewEdited), FORMAT to s.format?.name)
    }

    fun forget(store: Store) = store.clear()

    fun androidStore(context: Context): Store = object : Store {
        private val p = context.applicationContext.getSharedPreferences("tempo_pitch", Context.MODE_PRIVATE)
        override fun getInt(key: String, default: Int) = runCatching { p.getInt(key, default) }.getOrDefault(default)
        override fun getBoolean(key: String, default: Boolean) = runCatching { p.getBoolean(key, default) }.getOrDefault(default)
        override fun getString(key: String) = runCatching { p.getString(key, null) }.getOrNull()
        override fun clear() { p.edit().clear().apply() }
        override fun commit(ints: Map<String, Int>, booleans: Map<String, Boolean>, string: Pair<String, String?>) {
            val e = p.edit(); ints.forEach { (k, v) -> e.putInt(k, v) }; booleans.forEach { (k, v) -> e.putBoolean(k, v) }
            if (string.second == null) e.remove(string.first) else e.putString(string.first, string.second)
            e.apply()
        }
    }
}
