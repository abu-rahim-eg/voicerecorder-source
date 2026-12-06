package com.fathi.voicerecorder

import android.content.Context
import android.os.PowerManager
import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Partial CPU lock while recording/finalizing, renewable short timeout and deterministic release. */
internal class RecordingPower(context: Context): Closeable {
    private val lock=context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VoiceRecorder:Capture").apply { setReferenceCounted(false) }
    private val scheduler=Executors.newSingleThreadScheduledExecutor()
    private var closed=false
    init {
        try {
            renew()
            scheduler.scheduleAtFixedRate({
                try { renew() } catch(e: Exception) {
                    ResourceCleanup.afterFailure(e,{close()})
                    AppLog.error("Could not renew recording CPU wake lock",e)
                }
            },60,60,TimeUnit.SECONDS)
        } catch(e: Throwable) { ResourceCleanup.afterFailure(e,{close()});throw e }
    }
    @Synchronized private fun renew() { if(!closed) lock.acquire(120000L) }
    @Synchronized override fun close() {
        if(closed) return
        closed=true
        ResourceCleanup.all({scheduler.shutdownNow()},{if(lock.isHeld) lock.release()})
    }
}
