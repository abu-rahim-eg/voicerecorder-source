package com.fathi.voicerecorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech

/** Keeps the app alive with the screen off or the app in the background, until Exit. Also speaks battery warnings. */
class KeepAliveService : Service() {
 companion object {
  const val ACTION_START="keep_start"
  const val ACTION_EXIT="keep_exit"
  private const val CHANNEL="keep_alive"
  private const val NOTICE=51
  /** Set by the activity so Exit from the notification can close its screen too. */
  @Volatile var closeScreen:(()->Unit)?=null
  fun start(context:Context){
   AppLimits.init(context)
   if(AppLimits.get(AppLimits.Key.KEEP_RUNNING)==0)return
   try{context.startForegroundService(Intent(context,KeepAliveService::class.java).setAction(ACTION_START))}catch(e:Exception){AppLog.error("Keep-running service could not start",e)}
  }
  fun exit(context:Context){context.startService(Intent(context,KeepAliveService::class.java).setAction(ACTION_EXIT))}
 }
 private val handler=Handler(Looper.getMainLooper())
 private var tts:TextToSpeech?=null;private var ttsReady=false
 private var watch:BatteryWatch?=null
 private val battery=object:BroadcastReceiver(){
  override fun onReceive(c:Context,i:Intent){
   val level=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);val scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,100)
   val status=i.getIntExtra(BatteryManager.EXTRA_STATUS,-1)
   val charging=status==BatteryManager.BATTERY_STATUS_CHARGING || status==BatteryManager.BATTERY_STATUS_FULL
   val pct=if(level<0||scale<=0)-1 else level*100/scale
   watch?.update(pct,charging)?.let{say(it)}
  }
 }
 private fun say(text:String){
  AppLog.log("Spoken warning: "+text)
  if(ttsReady)tts?.speak(text,TextToSpeech.QUEUE_ADD,null,"keepalive")
 }
 override fun onBind(i:Intent?):IBinder?=null
 override fun onCreate(){
  super.onCreate();AppLimits.init(this)
  watch=BatteryWatch(AppLimits.get(AppLimits.Key.LOW_BATTERY_PCT),AppLimits.get(AppLimits.Key.CRITICAL_BATTERY_PCT))
  tts=TextToSpeech(this){ttsReady=it==TextToSpeech.SUCCESS}
  try{registerReceiver(battery,IntentFilter(Intent.ACTION_BATTERY_CHANGED))}catch(e:Exception){AppLog.error("Battery watch could not start",e)}
 }
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
  if(intent?.action==ACTION_EXIT){exitSafely();return START_NOT_STICKY}
  try{
   val nm=getSystemService(NotificationManager::class.java)
   nm.createNotificationChannel(NotificationChannel(CHANNEL,"Studio Pro running",NotificationManager.IMPORTANCE_LOW))
   val exit=PendingIntent.getService(this,3,Intent(this,KeepAliveService::class.java).setAction(ACTION_EXIT),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
   val open=PendingIntent.getActivity(this,4,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
   val n=Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Studio Pro is running").setContentText("It keeps working with the screen off. Use Exit to close it.")
    .setContentIntent(open).setOngoing(true).addAction(Notification.Action.Builder(null,"Exit",exit).build()).build()
   startForeground(NOTICE,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
  }catch(e:Exception){AppLog.error("Keep-running notification failed",e)}
  return START_NOT_STICKY
 }
 private fun exitSafely(){
  val recording=RecorderService.isRecording || RecorderService.session.state!=RecordingSession.State.IDLE
  val step=AppExit.plan(recording)
  say(AppExit.spoken(step))
  if(step==AppExit.Step.FINISH_RECORDING_FIRST){
   try{startService(Intent(this,RecorderService::class.java).setAction(RecorderService.ACTION_STOP))}catch(e:Exception){AppLog.error("Exit could not stop the recording",e)}
  }
  val deadline=System.currentTimeMillis()+AppExit.WAIT_MS
  val poll=object:Runnable{override fun run(){
   val busy=RecorderService.isRecording || RecorderService.session.state!=RecordingSession.State.IDLE
   if(busy && System.currentTimeMillis()<deadline){handler.postDelayed(this,300);return}
   closeScreen?.invoke()
   stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()
  }}
  handler.post(poll)
 }
 override fun onDestroy(){
  handler.removeCallbacksAndMessages(null)
  try{unregisterReceiver(battery)}catch(e:Exception){AppLog.error("Battery receiver was already removed",e)}
  tts?.shutdown();tts=null
  super.onDestroy()
 }
}
