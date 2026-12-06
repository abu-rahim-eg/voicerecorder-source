package com.fathi.voicerecorder

import android.content.Context

object EqStore {
    const val RECORDING_KEY = "__recording__"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("eq", Context.MODE_PRIVATE)

    fun save(ctx: Context, key: String, engine: EqEngine): Boolean {
        try {
            val encoded = EqSnapshot.capture(engine).encode()
            return prefs(ctx).edit().putString(key, encoded).commit()
        } catch (e: Exception) { AppLog.error("Could not save equalizer settings", e); return false }
    }

    fun load(ctx: Context, key: String, engine: EqEngine) {
        val text = prefs(ctx).getString(key, null) ?: return
        val snapshot = try { EqSnapshot.decode(text) }
        catch (e: Exception) {
            AppLog.error("Could not read saved equalizer settings; current settings retained", e)
            return
        }
        snapshot.applyTo(engine)
    }
}
