package com.fathi.voicerecorder

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon

/** Launcher shortcut starts through the visible activity, never a background microphone receiver. */
internal object QuickRecordShortcut {
    const val ACTION="com.fathi.voicerecorder.QUICK_RECORD"
    private const val ID="quick_record"
    private const val EXTRA="quick_shortcut_proof"
    private fun preferences(context: Context)=context.getSharedPreferences("quick_shortcut",Context.MODE_PRIVATE)
    fun accepts(context: Context,intent: Intent?): Boolean {
        val proof=preferences(context).getString("proof",null) ?: return false
        return Settings(context).quickRecordShortcut && intent?.action==ACTION && intent.getStringExtra(EXTRA)==proof
    }
    fun update(context: Context,enabled: Boolean) {
        val manager=context.getSystemService(ShortcutManager::class.java) ?: error("Launcher shortcuts unavailable")
        if(enabled) {
            val proof=java.util.UUID.randomUUID().toString()+java.util.UUID.randomUUID().toString()
            check(preferences(context).edit().putString("proof",proof).commit()) { "Could not prepare shortcut" }
            val item=ShortcutInfo.Builder(context,ID).setShortLabel("Quick record")
                .setLongLabel("Open and start a recording")
                .setIcon(Icon.createWithResource(context,android.R.drawable.ic_btn_speak_now))
                .setIntent(Intent(context,MainActivity::class.java).setAction(ACTION).putExtra(EXTRA,proof).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                .build()
            manager.enableShortcuts(listOf(ID))
            check(manager.addDynamicShortcuts(listOf(item))) { "Launcher did not accept the shortcut; try later" }
        } else {
            check(preferences(context).edit().remove("proof").commit()) { "Could not disable shortcut" }
            manager.removeDynamicShortcuts(listOf(ID));manager.disableShortcuts(listOf(ID),"Quick recording is disabled in Settings")
        }
    }
}
