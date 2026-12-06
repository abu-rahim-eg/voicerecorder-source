package com.fathi.voicerecorder

import android.app.Application

/** Gives every process, activity, service and job the same app-private model folder before anything reads a model. */
class VoiceRecorderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LargeModelStore.attach(this)
    }
}
