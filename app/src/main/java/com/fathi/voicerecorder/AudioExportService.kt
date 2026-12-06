package com.fathi.voicerecorder

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** One user-started export at a time, independent of editor lifetime. No automatic boot restart. */
class AudioExportService:Service(){
 companion object {
  @Volatile var activeId:String?=null;private set
  private const val CHANNEL="audio_export"
  private const val NOTICE=49
  @Synchronized fun start(context:Context,id:String){require(java.util.UUID.fromString(id).toString()==id);check(activeId==null){"Another export is active"};activeId=id;try{ContextCompat.startForegroundService(context,Intent(context,AudioExportService::class.java).putExtra("id",id))}catch(e:Exception){activeId=null;throw e}}
  fun cancel(context:Context,id:String){context.startService(Intent(context,AudioExportService::class.java).setAction("cancel").putExtra("id",id))}
 }
 private val stopped=AtomicBoolean(false)
 private var worker:Thread?=null
 private var wake:PowerManager.WakeLock?=null
 private var lastNotice=0L
 override fun onBind(intent:Intent?)=null
 private fun notification(text:String):Notification {
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  val cancel=PendingIntent.getService(this,49,Intent(this,AudioExportService::class.java).setAction("cancel").putExtra("id",activeId),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  return NotificationCompat.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload).setContentTitle("Audio export").setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).addAction(0,"Cancel export",cancel).build()
 }
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
  val id=intent?.getStringExtra("id")
  if(intent?.action=="cancel"){if(id==activeId)stopped.set(true);if(worker==null)stopSelf(startId);return START_NOT_STICKY}
  if(worker!=null)return START_NOT_STICKY
  if(id==null || runCatching{java.util.UUID.fromString(id).toString()==id}.getOrDefault(false).not()){stopSelf(startId);return START_NOT_STICKY}
  activeId=id;stopped.set(false)
  try{
   getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL,"Audio export",NotificationManager.IMPORTANCE_LOW))
   startForeground(NOTICE,notification("Preparing durable export"),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
   wake=(getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VoiceRecorder:Export").apply{acquire(2*60*60*1000L)}
   worker=Thread({
    try{
     val folder=File(File(filesDir,"audio_export_jobs"),id)
     val job=AudioExportJobs.read(folder)
     val deadline=SystemClock.elapsedRealtime()+2*60*60*1000L
     AudioExportJobs.execute(job,{stopped.get() || SystemClock.elapsedRealtime()>=deadline},{message->
      val now=SystemClock.elapsedRealtime();if(now-lastNotice>=1000){lastNotice=now;getSystemService(NotificationManager::class.java).notify(NOTICE,notification(message))}
     }){input,output,cancel->
      when(job.codec){
       "WAV","WAV24","WAV16","FLAC16","FLAC24","AAC","OPUS"->FrozenFileExport.renderAtRate(input,output,FrozenFileExport.Format.valueOf(job.codec),job.bitrate,folder,job.targetRate,cancel)
       "MP3"->FrozenFileExport.renderAtRate(input,output,FrozenFileExport.Format.MP3,job.bitrate,folder,job.targetRate,cancel)
       "VORBIS"->CompressedEditExport.render(input,output,CompressedEditExport.Codec.VORBIS,job.bitrate,folder,cancel)
       else->error("Unsupported export job codec")
      }
     }
    }catch(e:Exception){AppLog.error("Background audio export stopped",e)}
    finally{runCatching{wake?.let{if(it.isHeld)it.release()}};wake=null;activeId=null;worker=null;stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(startId)}
   },"audio-export").apply{start()}
  }catch(e:Exception){activeId=null;runCatching{wake?.let{if(it.isHeld)it.release()}};wake=null;AppLog.error("Cannot start export foreground service",e);stopSelf(startId)}
  return START_NOT_STICKY
 }
 override fun onDestroy(){stopped.set(true);if(worker==null)activeId=null;super.onDestroy()}
}
