package com.fathi.voicerecorder

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("NewApi", "MissingPermission")
class RecorderService : Service() {

    companion object {
        const val ACTION_START = "start"
        const val EXTRA_TIMER_MS = "timer_ms"
        const val EXTRA_TIMER_BASIS = "timer_basis"
        const val ACTION_STOP = "stop"
        const val ACTION_TOGGLE_PAUSE = "toggle_pause"
        const val ACTION_CANCEL = "cancel"
        val session = RecordingSession { android.os.SystemClock.elapsedRealtime() }
        val isPaused: Boolean get() = session.state == RecordingSession.State.PAUSED
        @Volatile private var automaticWrittenMs:Long=-1
        @Volatile private var shorteningOnly=false
        @Volatile var automaticWaiting=false;private set
        fun elapsedMillis(): Long = automaticWrittenMs.takeIf{it>=0} ?: session.elapsedMs()
        const val ACTION_CONTINUE = "continue"
        const val EXTRA_PATH = "path"
        const val EXTRA_MODE = "mode"

        @Volatile var lastCaptureMessage: String? = null; private set
        @Volatile var isRecording = false
        @Volatile internal var inputLevel: PcmLevelMeter.Level? = null; private set
        @Volatile var levelAtMs = 0L; private set
        @Volatile var encodingResult = false
        @Volatile private var copyingDestination = false
        @Volatile var interrupted = false
        @Volatile var startedAt = 0L
        @Volatile var projectionData: Intent? = null
        @Volatile var projectionResultCode: Int = 0

        fun recordingsDir(): File {
            // New recordings go into the Studio Pro root. If that folder cannot be used, the older folder
            // is used instead and the reason is written to the log. Nothing is ever moved or deleted.
            val place = StudioPro.recordings()
            place.reason?.let { AppLog.log("Recordings folder fallback: " + it) }
            if (!place.dir.exists()) place.dir.mkdirs()
            return place.dir
        }
    }


    private var thread: Thread? = null
    private var timerThread: Thread? = null
    @Volatile private var recordingPower: RecordingPower? = null
    @Volatile private var timerGeneration=0L
    @Volatile private var running = false
    private var projection: MediaProjection? = null
    @Volatile private var recordingFailed = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onDestroy() {
        interrupted=true;running=false;timerGeneration++
        val timer=timerThread;timerThread=null
        val power=recordingPower;recordingPower=null
        CaptureDestruction.finish(
            {timer?.interrupt()},
            {session.finish()},
            {power?.close()},
            {super.onDestroy()},
            {stage,error->AppLog.error("Recording destruction cleanup failed: "+stage,error)}
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try { when (intent?.action) {
            ACTION_START -> {
                val duration=intent.getLongExtra(EXTRA_TIMER_MS,0)
                require(duration>=0) { "Invalid timer duration" }
                val timer=if(duration==0L) null else RecordingTimer(duration,RecordingTimer.Basis.valueOf(intent.getStringExtra(EXTRA_TIMER_BASIS) ?: error("Choose timer clock basis")))
                start(timer)
            }
            ACTION_CONTINUE -> {
                val path = intent?.getStringExtra(EXTRA_PATH)
                if (path == null) {
                    CaptureCommandRecovery.handle(thread?.isAlive==true || session.state!=RecordingSession.State.IDLE,
                        {AppLog.error("Continuation command has no recording path")},{leaveForeground()})
                } else {
                    startContinue(File(path), intent?.getStringExtra(EXTRA_MODE) ?: "after")
                }
            }
            ACTION_STOP -> stop()
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_CANCEL -> { session.finish(cancel = true); running = false }
        }
        } catch (e: Exception) {
            if((intent?.action==ACTION_START||intent?.action==ACTION_CONTINUE) && !(thread?.isAlive==true || session.state!=RecordingSession.State.IDLE)) lastCaptureMessage=SpokenProgress.startFailure(e)
            CaptureCommandRecovery.handle(thread?.isAlive==true || session.state!=RecordingSession.State.IDLE,
                {AppLog.error("Recording command failed", e)},{leaveForeground()})
        }
        return START_NOT_STICKY
    }

    private fun leaveForeground() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun needsSystemAudio(s: CaptureConfig) =
        s.source == Source.SYSTEM_ONLY || s.source == Source.MIC_AND_SYSTEM

    private fun enterForeground(config: CaptureConfig) {
        val channelId = "rec"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Recording", NotificationManager.IMPORTANCE_LOW)
        )
        val n = recordingNotification()
        // Never ask for no type at all: Android 14 refuses a foreground start without one, and that
        // refusal would reach the person as a generic start error instead of a clear message.
        var type = if (config.source == Source.SYSTEM_ONLY) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        else ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (config.needsSystemAudio) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        startForeground(1, n, type)
    }

    private fun recordingNotification(): Notification {
        fun actionIntent(action: String, code: Int): android.app.PendingIntent =
            android.app.PendingIntent.getService(this, code,
                Intent(this, RecorderService::class.java).setAction(action),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        val open = android.app.PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        if(encodingResult) return Notification.Builder(this,"rec").setContentTitle(if(copyingDestination) "Copying recording to selected destination" else "Encoding recording locally")
            .setContentText(if(copyingDestination) "Local recording is retained while the additional copy is verified." else "Original PCM is kept until the encoded result passes verification.")
            .setSmallIcon(android.R.drawable.ic_menu_save).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).build()
        return Notification.Builder(this, "rec")
            .setContentTitle(if (isPaused) "Recording paused" else "Recording")
            .setContentText(CaptureNotificationTiming.text(automaticWrittenMs>=0,automaticWaiting,isPaused,elapsedMillis(),shorteningOnly))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setWhen(System.currentTimeMillis() - elapsedMillis())
            .setUsesChronometer(CaptureNotificationTiming.chronometer(automaticWrittenMs>=0,isPaused))
            .addAction(android.R.drawable.ic_media_pause, if (isPaused) "Resume" else "Pause", actionIntent(ACTION_TOGGLE_PAUSE, 1))
            .addAction(android.R.drawable.ic_menu_save, "Finish and save", actionIntent(ACTION_STOP, 2))
            .build()
    }

    private fun refreshNotification() {
        getSystemService(NotificationManager::class.java).notify(1, recordingNotification())
    }

    private fun start(timer: RecordingTimer? = null) {
        if (session.state != RecordingSession.State.IDLE || thread?.isAlive == true) return
        val s = Settings(this).also { it.normalize() }.captureConfig()
        require(!s.micGate.active || s.needsSystemAudio || s.format in listOf(Format.WAV,Format.MP3,Format.FLAC,Format.VORBIS)) {"Microphone gate needs WAV, MP3, FLAC or Vorbis PCM capture. Disable gate or choose a supported format."}
        require(!s.captureRange.enabled || s.needsSystemAudio || s.format in listOf(Format.WAV,Format.MP3,Format.FLAC,Format.VORBIS)) {"RMS capture range needs WAV, MP3, FLAC or Vorbis. Disable capture range for direct AAC/AMR/Opus capture."}
        require(s.automaticCapture==null || s.needsSystemAudio || s.format in listOf(Format.WAV,Format.MP3,Format.FLAC,Format.VORBIS)) {"Automatic capture needs a PCM capture format: WAV, MP3, FLAC or Vorbis"}
        require(s.liveSilence==null || s.needsSystemAudio || s.format in listOf(Format.WAV,Format.MP3,Format.FLAC,Format.VORBIS)) {"Live silence shortening needs WAV, MP3, FLAC or Vorbis PCM capture"}
        require(!s.liveDenoise.active || s.needsSystemAudio || s.format in listOf(Format.WAV,Format.MP3,Format.FLAC,Format.VORBIS)) {"Live denoise needs PCM capture. Disable it for direct AAC/AMR/Opus."}
        s.liveDenoise.requireFormat(s.sampleRate,if(s.needsSystemAudio || s.format in listOf(Format.MP3,Format.FLAC,Format.VORBIS))16 else s.bitDepth,if(s.stereo)2 else 1)
        val sourceStatus = checkSourceAvailable(this, s.source)
        check(sourceStatus.first) { sourceStatus.second }
        val needsSys = needsSystemAudio(s)
        enterForeground(s)
        if (session.state != RecordingSession.State.IDLE || thread?.isAlive == true) return
        val useWav = s.format == Format.WAV || needsSys
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val ext = if (useWav) "wav" else s.format.ext
        val file = File(recordingsDir(), "rec_" + stamp + "_" + java.util.UUID.randomUUID().toString().take(8) + "." + ext)
        if((s.format==Format.MP3 || s.format==Format.FLAC || s.format==Format.VORBIS) && !useWav) {
            val temporary=File(recordingsDir(),"temp_encoded_"+java.util.UUID.randomUUID()+".wav")
            begin(temporary,timer,{file}) {
                try { recordWav(temporary,s.copy(format=Format.WAV,bitDepth=16)) }
                catch(e: Exception) {
                    recordingFailed=true
                    if(!session.cancelled && temporary.exists()) {
                        val kept=RecoveryFiles.preserve(temporary)
                        lastCaptureMessage="Recording failed. Available WAV audio kept as " + kept.name + ". The details are in the log."
                        AppLog.error("Encoded capture failed; PCM retained for review: "+kept.name,e)
                    }
                    throw e
                }
                if(temporary.exists()) {
                    val result=CapturedPcmFinalizer.finish(temporary,file,!recordingFailed,{ session.cancelled }) {
                        session.finish();inputLevel=null;encodingResult=true;timerGeneration++;timerThread?.interrupt();refreshNotification()
                        AppLog.log("Encoding captured PCM locally: "+file.name)
                        if(s.format==Format.MP3) LameRuntime(s.sampleRate,if(s.stereo) 2 else 1,s.bitRate).use { encoder ->
                            Mp3WavExport.render(temporary,file,encoder) { interrupted || session.cancelled }
                        } else if(s.format==Format.VORBIS) VorbisWavExport.render(temporary,file,s.bitRate) { interrupted || session.cancelled } else FlacWavExport.render(temporary,file,5) { interrupted || session.cancelled }
                    }
                    when(result) {
                        is CapturedPcmFinalizer.Result.Saved -> {
                            lastCaptureMessage=savedLine(result.output)
                            if(result.pcmRemains) AppLog.error("Encoded recording saved but temporary PCM remains: "+temporary.name)
                            AppLog.log("Encoded recording saved: "+result.output.name)
                        }
                        is CapturedPcmFinalizer.Result.Retained -> {
                            recordingFailed=true
                            lastCaptureMessage="Could not save " + s.format.name + ". WAV audio kept as " + result.pcm.name + ". The details are in the log."
                            AppLog.error("Local encoding not completed; PCM retained for review: "+result.pcm.name,result.cause)
                        }
                        is CapturedPcmFinalizer.Result.Discarded -> if(result.pcmRemains) AppLog.error("Could not discard temporary PCM: "+temporary.name)
                    }
                }
            }
        } else begin(file,timer) {
            if (useWav) recordWav(file, s) else recordCompressed(file, s)
        }
    }

    private fun startContinue(existing: File, mode: String) {
        if (session.state != RecordingSession.State.IDLE || thread?.isAlive == true) return
        val selected = Settings(this).captureConfig()
        val sourceStatus = checkSourceAvailable(this, selected.source)
        check(sourceStatus.first) { sourceStatus.second }
        enterForeground(selected)
        if (session.state != RecordingSession.State.IDLE || thread?.isAlive == true) return
        val info = try { WavIO.read(existing) } catch (e: Exception) { null }
        if (existing.extension.lowercase() != "wav" || info == null) {
            lastCaptureMessage=SpokenProgress.notice(SpokenProgress.CaptureNotice.CONTINUE_NOT_WAV)
            AppLog.error("Continue recording supports valid WAV files only")
            leaveForeground()
            return
        }
        val s = try { selected.continuing(info) } catch (e: IllegalArgumentException) {
            lastCaptureMessage=SpokenProgress.notice(SpokenProgress.CaptureNotice.CONTINUE_UNSUPPORTED)
            AppLog.error("Cannot continue this file with the selected source", e)
            leaveForeground()
            return
        }
        if (s.bitDepth == 24 && Build.VERSION.SDK_INT < 31) {
            lastCaptureMessage=SpokenProgress.notice(SpokenProgress.CaptureNotice.CONTINUE_NEEDS_ANDROID_12)
            AppLog.error("24-bit WAV capture requires Android 12 or later")
            leaveForeground()
            return
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val temp = File(recordingsDir(), "temp_" + stamp + "_" + java.util.UUID.randomUUID().toString().take(8) + ".wav")
        AppLog.log("Continue recording " + mode + " file " + existing.name)
        begin(temp,completedFile={existing},publishDestination=false) {
            val originalHash = DraftJournal.identity(existing) { !running }.sha256
            if (!running) return@begin
            try { recordWav(temp, s) } catch (e: Exception) {
                if (!session.cancelled && temp.isFile) {
                    val kept = RecoveryFiles.preserve(temp)
                    AppLog.error("Continuation failed. Original retained; additional audio needs review: " + kept.name, e)
                }
                throw e
            }
            if (!recordingFailed && !session.cancelled && temp.exists()) {
                try {
                    WavIO.merge(existing, temp, mode == "before", originalHash) { interrupted || session.cancelled }
                    temp.delete()
                    AppLog.log("Merged into " + existing.name)
                } catch (e: Exception) {
                    val kept = RecoveryFiles.preserve(temp)
                    recordingFailed=true
                    AppLog.error("Merge failed. Original and additional recording preserved: " + kept.name, e)
                }
            } else if (recordingFailed && !session.cancelled && temp.isFile) {
                val kept = RecoveryFiles.preserve(temp)
                AppLog.error("Continuation interrupted. Original retained; additional audio needs review: " + kept.name)
            }
        }
    }

    private fun savedLine(f: File): String = SpokenProgress.saveLine(f.name, RecordingsRepo.duration(f), f.parentFile?.name ?: recordingsDir().name)

    private fun begin(file: File, timer: RecordingTimer? = null, completedFile: () -> File = {file}, publishDestination:Boolean=true, work: () -> Unit) {
        check(CaptureCalibrationLease.startRecording()) { "A recording is already active" }
        CaptureStartup.run(setup={
        val postEnhancement=Settings(this).postRecordingEnhancement
        val selectedDestination=RecordingDestination.selected(this)
        val primaryDestination=RecordingDestination.primary(this)
        automaticWrittenMs=-1;automaticWaiting=false;shorteningOnly=false
        recordingFailed = false;lastCaptureMessage=null;encodingResult=false;copyingDestination=false;interrupted=false;inputLevel=null;levelAtMs=0
        var enhancementSkipped=false
        val startedMonotonic=android.os.SystemClock.elapsedRealtime()
        val generation=++timerGeneration
        running = true
        isRecording = true
        startedAt = System.currentTimeMillis()
        refreshNotification()
        AppLog.log("Recording started: " + file.name)
        if(timer!=null) {
            val boundarySession=startedMonotonic
            timerThread=Thread {
                try {
                    while(running && isRecording && timerGeneration==generation) {
                        if(timer.reached(elapsedMillis(),android.os.SystemClock.elapsedRealtime()-boundarySession)) {
                            AppLog.log("Recording timer reached: "+timer.basis.name+", "+timer.durationMs+" ms")
                            if(timerGeneration==generation) stop();break
                        }
                        Thread.sleep(50)
                    }
                } catch(_: InterruptedException) { /* normal recording completion */ }
            }.also { it.start() }
        }
        thread = Thread {
            var power: RecordingPower?=null
            try {
                if(!interrupted) {
                    try { power=RecordingPower(this);recordingPower=power }
                    catch(e: Exception) { AppLog.error("Recording CPU wake lock unavailable; capture still depends on Android power policy",e) }
                }
                if(interrupted) return@Thread
                work()
            } catch (t: Throwable) {
                recordingFailed = true
                if(lastCaptureMessage==null) lastCaptureMessage="Recording failed. The recovered WAV audio is in the recordings list and should not be deleted. The details are in the log."
                AppLog.error("Recording failed", t)
            } finally {
                try {
                running = false
                timerThread?.interrupt();timerThread=null
                inputLevel=null;automaticWaiting=false;automaticWrittenMs=-1
                if (session.cancelled) {
                    if(encodingResult && file.exists()) {
                        lastCaptureMessage="Cancellation arrived during encoding. A completed encoded file may remain; check recordings before retrying."
                        AppLog.log("Cancellation retained already published or occupied encoded destination: "+file.name)
                    } else if (file.exists() && !file.delete()) AppLog.error("Could not remove cancelled recording: " + file.name)
                    else AppLog.log("Recording cancelled")
                }
                if(publishDestination && selectedDestination!=null && !recordingFailed && !session.cancelled && !interrupted) {
                    try{encodingResult=true;copyingDestination=true;refreshNotification();val saved=completedFile();val destinationIdentity=if(primaryDestination)DraftJournal.identity(saved)else null;val publication=if(primaryDestination)PrimaryCaptureLibrary.start(this,selectedDestination,saved,destinationIdentity!!)else null;val uri=RecordingDestination.publish(this,saved,selectedDestination,{interrupted || session.cancelled},{made->if(publication!=null)PrimaryCaptureLibrary.journal(this).advance(publication.id,PrimaryPublicationJournal.Phase.CREATED,made.toString())});if(primaryDestination){PrimaryCaptureLibrary.recordVerified(this,uri,saved,destinationIdentity!!,publication!!);lastCaptureMessage="Saved primary recording to selected folder. Local recovery retained separately in recordings; local edits do not change the primary document.";AppLog.log("Verified primary capture URI registered: "+uri)}else AppLog.log("Verified additional destination copy: "+uri)}catch(e:Exception){lastCaptureMessage="Recording saved locally, but the destination copy or registration failed. The details are in the log. Check the destination before any manual retry.";AppLog.error("Selected destination copy failed; local recording retained",e)}
                }
                if(primaryDestination && postEnhancement) { enhancementSkipped=true; AppLog.log("Automatic enhancement handoff skipped for primary mode; explicitly edit the retained local recovery copy instead. Primary document is unchanged.") }
                if(postEnhancement && !primaryDestination && !recordingFailed && !session.cancelled && !interrupted) {
                    try {
                        val saved=completedFile()
                        if(saved.isFile && saved.length()>0) {
                            if(PostRecordingQueue(this).enqueue(saved)) AppLog.log("Saved WAV queued for enhancement when app is open: "+saved.name)
                            else AppLog.log("Recording saved normally. Post-recording enhancement currently supports WAV only: "+saved.name)
                        }
                    } catch(e: Exception) { AppLog.error("Recording kept, but enhancement handoff failed",e) }
                }
                if(lastCaptureMessage==null && !recordingFailed && !session.cancelled && !interrupted) {
                    try { val done=completedFile(); if(done.isFile && done.length()>0) lastCaptureMessage=savedLine(done)+if(enhancementSkipped) " "+SpokenProgress.notice(SpokenProgress.CaptureNotice.ENHANCEMENT_SKIPPED_PRIMARY) else "" } catch(e: Exception) { AppLog.error("Saved message could not be prepared",e) }
                }
                } catch(problem:Throwable) {
                    recordingFailed=true
                    lastCaptureMessage="Recording finalization needs review. The local recordings and the recovered audio are in the list, and completed files are not rolled back. The details are in the log."
                    try {AppLog.error("Recording finalization failed; completed files retained",problem)}catch(_:Throwable){}
                } finally {
                    CaptureCompletion.finish(
                        releasePower={power?.close()},
                        resetState={if(recordingPower===power)recordingPower=null;running=false;isRecording=false;encodingResult=false;copyingDestination=false},
                        completeSession={session.complete()},
                        logFinished={AppLog.log("Recording worker finished: "+file.name+", failed="+recordingFailed+", cancelled="+session.cancelled+", interrupted="+interrupted)},
                        leaveForeground={leaveForeground()},
                        failure={stage,error->AppLog.error("Recording terminal cleanup failed: "+stage,error)}
                    )
                }
            }
        }.also { it.start() }
        },rollback={
            recordingFailed=true
            lastCaptureMessage="Recording could not start. No capture worker is active. The details are in the log."
            ResourceCleanup.all(
                {timerGeneration++;running=false;timerThread?.interrupt();timerThread=null},
                {isRecording=false;encodingResult=false;copyingDestination=false;inputLevel=null;automaticWaiting=false;automaticWrittenMs=-1},
                {session.complete()},
                {leaveForeground()}
            )
        })
    }

    private fun togglePause() {
        if(encodingResult) return
        if (session.togglePause()) {
            inputLevel=null
            AppLog.log(if (isPaused) "Recording paused" else "Recording resumed")
            refreshNotification()
        }
    }

    private fun stop() {
        inputLevel=null
        session.finish()
        running = false
        if (thread?.isAlive != true) leaveForeground()
    }

    private fun audioSource(s: CaptureConfig): Int = when (s.source) {
        Source.MIC_TOP -> MediaRecorder.AudioSource.CAMCORDER
        Source.RAW_MIC -> MediaRecorder.AudioSource.UNPROCESSED
        else -> MediaRecorder.AudioSource.MIC
    }

    private fun readChunk(rec: AudioRecord, bb: ByteBuffer, dst: ByteArray): Int {
        var total = 0
        while (running && total < dst.size) {
            bb.clear()
            val n = rec.read(bb, dst.size - total, AudioRecord.READ_BLOCKING)
            if (n < 0) { recordingFailed = true; return n }
            if (n == 0) break
            bb.position(0)
            bb.get(dst, total, n)
            total += n
        }
        return total
    }

    private fun stopProjection() {
        try { projection?.stop() } catch (e: Exception) { AppLog.error("Screen capture stop failed",e) }
        projection = null
    }

    private fun buildSystemAudioRecord(sampleRate: Int, channelMask: Int, encoding: Int, selectedPackage: String): AudioRecord? {
        val data = projectionData ?: return null
        return try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val p = mpm.getMediaProjection(projectionResultCode, data)
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { running = false }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
            projection = p
            projectionData = null
            val builder = AudioPlaybackCaptureConfiguration.Builder(p)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            if(selectedPackage.isNotEmpty()) {
                @Suppress("DEPRECATION") val app=packageManager.getApplicationInfo(selectedPackage,0)
                val peers=packageManager.getPackagesForUid(app.uid) ?: emptyArray()
                require(peers.size==1 && peers.single()==selectedPackage) { "Selected app shares a UID or cannot be isolated. Choose another app or all eligible playback." }
                builder.addMatchingUid(app.uid)
                AppLog.log("Playback capture restricted to selected app: "+selectedPackage)
            }
            val config=builder.build()
            val format = AudioFormat.Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(channelMask)
                .build()
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setAudioPlaybackCaptureConfig(config)
                .build()
        } catch (e: Exception) {
            AppLog.error("Could not open system audio capture", e)
            null
        }
    }

    private fun recordWav(file: File, s: CaptureConfig) {
        val useSys = needsSystemAudio(s)
        val useMic = s.source != Source.SYSTEM_ONLY
        val bits = if (useSys) 16 else s.bitDepth
        val ch = if (s.stereo) 2 else 1
        val chMask = if (s.stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val encoding = when (bits) {
            32 -> AudioFormat.ENCODING_PCM_FLOAT
            24 -> AudioFormat.ENCODING_PCM_24BIT_PACKED
            else -> AudioFormat.ENCODING_PCM_16BIT
        }
        val min = AudioRecord.getMinBufferSize(s.sampleRate, chMask, encoding)
        require(min > 0) { "These audio settings are not supported by this device" }
        val frame = ch * bits / 8
        // Levels the two sources before they are added together, so a loud microphone plus loud system
        // audio no longer clips. Only when both are recorded; one source alone is left exactly as it arrives.
        val mixer = if (useMic && useSys) AutoMix(s.sampleRate, s.mixLevels) else null
        var mixNoticeSaid = false
        val chunk = maxOf(frame, (min / frame) * frame)

        var sys: AudioRecord? = null
        var mic: AudioRecord? = null
        var out: RandomAccessFile? = null
        var total = 0L
        val evidenceEnvironment=runCatching{CaptureEvidence.environment(this)}.getOrNull()
        val tailGuard=CaptureTailGuard()
        var drainTail:(()->Unit)?=null
        var denoise:DenoiseCaptureSession?=null
        try {
            sys = if (useSys) buildSystemAudioRecord(s.sampleRate, chMask, encoding,s.playbackPackage) else null
            check(!useSys || sys != null) { "System audio consent/capture unavailable" }
            mic = if (useMic) AudioRecord(audioSource(s), s.sampleRate, chMask, encoding, min * 2) else null
            check(mic == null || mic.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" }
            check(sys == null || sys.state == AudioRecord.STATE_INITIALIZED) { "System capture unavailable" }

            s.liveDenoise.requireFormat(s.sampleRate,bits,ch)
            fun createDenoise() {
                if(!s.liveDenoise.active)return
                denoise=DenoiseCaptureSession(s.sampleRate,ch,s.liveDenoise)
            }
            createDenoise()
            val micGate=MicGate.Processor(s.micGate,s.sampleRate,ch,bits)
            var range=CaptureRange.Processor(s.captureRange,s.sampleRate,ch,bits)
            var rangeBoundary=session.boundary
            val automatic=s.automaticCapture?.let{AutomaticCaptureBuffer(it,s.sampleRate,ch,bits)}
            var silence=s.liveSilence?.let{LiveSilenceShortener(it,s.sampleRate,ch,bits)}
            val frameTimed=automatic!=null || silence!=null
            var observedManualPause=false
            if(frameTimed){automaticWrittenMs=0;automaticWaiting=automatic!=null;shorteningOnly=automatic==null}
            val captureEq=EqEngine().also { EqStore.load(this, EqStore.RECORDING_KEY, it) }
            val chain=EqCaptureStream(EqSnapshot.capture(captureEq),ch,s.sampleRate,bits)

            val micBb = ByteBuffer.allocateDirect(chunk)
            val sysBb = ByteBuffer.allocateDirect(chunk)
            val micBuf = ByteArray(chunk)
            val sysBuf = ByteArray(chunk)
            out = RandomAccessFile(file, "rw")
            out.setLength(0)
            out.write(ByteArray(44))
            var lastHeader = System.currentTimeMillis()
            var lastAutomaticNotification=0L

            fun writeEqOutput(data:ByteArray){
                if(data.isEmpty())return
                require(total+data.size<=0xffffffffL-37) {"WAV size limit reached"}
                out.write(data);total+=data.size
                if(frameTimed)automaticWrittenMs=(total/frame)*1000/s.sampleRate
            }
            fun writeRange(data:ByteArray) {
                if(data.isEmpty())return
                tailGuard.write {
                    writeEqOutput(chain.process(denoise?.process(data) ?: data))
                }
            }
            fun finishDenoise(restart:Boolean) {
                val active=denoise;denoise=null
                try {if(active!=null)tailGuard.write {writeEqOutput(chain.process(active.finish()))}} finally {active?.close()}
                if(restart)createDenoise()
            }
            fun acceptSlices(slices:List<AutomaticCaptureBuffer.Slice>) {
                for(slice in slices){writeRange(range.process(silence?.process(slice.pcm,detector=slice.raw) ?: slice.pcm));if(slice.transition==AutomaticCaptureControl.Transition.PAUSE){silence?.let{writeRange(range.process(it.finish()))};silence=s.liveSilence?.let{LiveSilenceShortener(it,s.sampleRate,ch,bits)};writeRange(range.finish());range=CaptureRange.Processor(s.captureRange,s.sampleRate,ch,bits);finishDenoise(true)}}
            }
            drainTail={tailGuard.drain(session.cancelled){automatic?.let{acceptSlices(it.finish())};silence?.let{writeRange(range.process(it.finish()))};writeRange(range.finish());finishDenoise(false);tailGuard.write{writeEqOutput(chain.finish())}}}
            mic?.startRecording()
            sys?.startRecording()
            while (running) {
                val readBoundary = session.boundary
                if(readBoundary!=rangeBoundary) {
                    if(!session.cancelled){
                        automatic?.let{acceptSlices(it.manualPause());if(!isPaused)it.manualResume()}
                        silence?.let{writeRange(range.process(it.finish()))}
                        writeRange(range.finish());finishDenoise(true)
                    }
                    silence=s.liveSilence?.let{LiveSilenceShortener(it,s.sampleRate,ch,bits)}
                    observedManualPause=isPaused
                    range=CaptureRange.Processor(s.captureRange,s.sampleRate,ch,bits);rangeBoundary=readBoundary
                }
                if(automatic!=null && !isPaused && observedManualPause){automatic.manualResume();observedManualPause=false}
                val nMic = if (mic != null) readChunk(mic, micBb, micBuf) else 0
                val nSys = if (sys != null) readChunk(sys, sysBb, sysBuf) else 0
                val rawMic=if(frameTimed && nMic>0)micBuf.copyOf(nMic)else null
                if(nMic>0 && running && session.acceptsAudio(readBoundary))micGate.process(micBuf,nMic)
                val data: ByteArray
                val n: Int
                if (mic == null) {
                    data = sysBuf; n = nSys
                } else if (sys == null) {
                    data = micBuf; n = nMic
                } else {
                    n = if (nMic < 0) nMic else if (nSys < 0) nSys else minOf(nMic, nSys)
                    if (n > 0) {
                        if (mixer != null) mixer.mixBytes(micBuf, sysBuf, n) else mix16(micBuf, sysBuf, n)
                    }
                    data = micBuf
                }
                if (n > 0) {
                    if (!running)continue
                    session.commitAudio(readBoundary) {
                    inputLevel=PcmLevelMeter.measure(data,n,bits,ch);levelAtMs=android.os.SystemClock.elapsedRealtime()
                    require(n % frame == 0) { "Unaligned audio read" }
                    if (mixer != null && !mixNoticeSaid && total >= 2L * s.sampleRate * frame) {
                        mixNoticeSaid = true
                        lastCaptureMessage = mixer.notice()
                    }
                    val raw=if(frameTimed)when {mic==null->sysBuf.copyOf(n);sys==null->rawMic ?: error("Raw microphone missing");else->(rawMic ?: error("Raw microphone missing")).copyOf(n).also{if(mixer!=null)mixer.mixBytes(it,sysBuf,n) else mix16(it,sysBuf,n)}}else data
                    if(automatic==null)writeRange(range.process(silence?.process(data,n,raw) ?: data.copyOf(n))) else {
                        acceptSlices(automatic.process(data,n,raw))
                        val waiting=automatic.control.state in listOf(AutomaticCaptureControl.State.WAITING,AutomaticCaptureControl.State.AUTO_PAUSED)
                        val changed=automaticWaiting!=waiting
                        automaticWaiting=waiting
                        if(changed || android.os.SystemClock.elapsedRealtime()-lastAutomaticNotification>=1000){lastAutomaticNotification=android.os.SystemClock.elapsedRealtime();refreshNotification()}
                    }
                    if(automatic==null && frameTimed && android.os.SystemClock.elapsedRealtime()-lastAutomaticNotification>=1000){lastAutomaticNotification=android.os.SystemClock.elapsedRealtime();refreshNotification()}
                    val now = System.currentTimeMillis()
                    if (now - lastHeader > 5000) {
                        tailGuard.write {writeWavHeader(out, total, s.sampleRate, ch, bits);out.seek(44 + total)}
                        lastHeader = now
                    }
                    }
                } else if (n < 0) {
                    recordingFailed = true
                    lastCaptureMessage=SpokenProgress.notice(SpokenProgress.CaptureNotice.READ_ERROR_KEPT_AUDIO)
                    AppLog.error("Audio read error: " + n)
                    break
                }
            }
            drainTail.invoke()
        } catch(t:Throwable) {
            recordingFailed=true
            throw t
        } finally {
            try {drainTail?.invoke()}catch(t:Throwable){recordingFailed=true;AppLog.error("Could not preserve buffered capture tail",t)}
            denoise?.close();denoise=null
            try { mic?.stop() } catch (e: Exception) { AppLog.error("Microphone stop failed",e) }
            try { mic?.release() } catch (e: Exception) { AppLog.error("Could not release microphone", e) }
            try { sys?.stop() } catch (e: Exception) { AppLog.error("System audio stop failed",e) }
            try { sys?.release() } catch (e: Exception) { AppLog.error("Could not release system audio", e) }
            stopProjection()
            out?.let { output ->
                try {
                    CaptureWavFinalization.finish(output,total,s.sampleRate,ch,bits)
                    if(!session.cancelled && total>0 && evidenceEnvironment!=null)runCatching{CaptureEvidence.observation(this,s,evidenceEnvironment,file,total,recordingFailed)}.onFailure{AppLog.error("Recording preserved, but capture evidence could not be stored",it)}
                } finally { output.close() }
            }
            if (total == 0L) {
                file.delete()
                if (!session.cancelled) {
                    recordingFailed = true
                    lastCaptureMessage=SpokenProgress.notice(SpokenProgress.CaptureNotice.NOTHING_CAPTURED)
                    AppLog.error("No audio frames were saved")
                }
            }
        }
    }

    private fun mix16(a: ByteArray, b: ByteArray, len: Int) {
        var i = 0
        while (i + 1 < len) {
            val x = ((a[i + 1].toInt() shl 8) or (a[i].toInt() and 0xff)).toShort().toInt()
            val y = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xff)).toShort().toInt()
            val m = (x + y).coerceIn(-32768, 32767)
            a[i] = (m and 0xff).toByte()
            a[i + 1] = ((m shr 8) and 0xff).toByte()
            i += 2
        }
    }

    private fun writeWavHeader(f: RandomAccessFile, dataLen: Long, sr: Int, ch: Int, bits: Int) {
        WavIO.header(f, dataLen, sr, ch, bits)
    }

    private fun recordCompressed(file: File, s: CaptureConfig) {
        require(!s.liveDenoise.active) {"Live denoise is unavailable for direct compressed capture"}
        require(!s.micGate.active) {"Microphone gate is unavailable for direct compressed capture"}
        require(!s.captureRange.enabled) {"RMS range is unavailable for direct compressed capture"}
        require(s.automaticCapture==null) {"Automatic capture is unavailable for direct compressed capture"}
        require(s.liveSilence==null) {"Live silence shortening is unavailable for direct compressed capture"}
        val mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            mr.setAudioSource(audioSource(s))
            when (s.format) {
                Format.AAC -> {
                    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                }
                Format.AMR -> {
                    mr.setOutputFormat(MediaRecorder.OutputFormat.AMR_NB)
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                }
                Format.OPUS -> {
                    mr.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                }
                else -> {}
            }
            if (s.format != Format.AMR) {
                mr.setAudioSamplingRate(s.sampleRate)
                mr.setAudioEncodingBitRate(s.bitRate * 1000)
                mr.setAudioChannels(if (s.stereo) 2 else 1)
            }
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            var mediaPaused = false
            while (running) {
                val requested = isPaused
                if (requested != mediaPaused) {
                    if (requested) mr.pause() else mr.resume()
                    mediaPaused = requested
                }
                Thread.sleep(50)
            }
            try {
                mr.stop()
            } catch (e: RuntimeException) {
                AppLog.error("Recording is empty or too short", e)
                recordingFailed = true
                lastCaptureMessage=SpokenProgress.notice(SpokenProgress.CaptureNotice.ENCODER_COULD_NOT_FINISH)
                file.delete()
            }
        } catch (e: Exception) {
            if (file.length() == 0L) file.delete()
            throw e
        } finally {
            mr.release()
        }
    }
}
