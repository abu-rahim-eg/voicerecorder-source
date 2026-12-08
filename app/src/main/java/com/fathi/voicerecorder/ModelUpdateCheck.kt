package com.fathi.voicerecorder

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Owner endpoints and bounded metadata only; no remote words, URLs or models are executed. */
internal object ModelUpdateCheck {
 fun run(context:Context,cancelled:()->Boolean={false},force:Boolean=false):String {
  val prefs=context.getSharedPreferences("model_maintenance",0);val now=System.currentTimeMillis()
  if(!force && !ModelUpdatePolicy.due(now,prefs.getLong("update_attempt",0)))return prefs.getString("updates","No update result recorded")!!
  check(prefs.edit().putLong("update_attempt",now).commit()){"Cannot save update attempt"}
  val rows=ModelUpdatePolicy.watches.map{watch->
   if(cancelled())throw java.util.concurrent.CancellationException("Update check cancelled")
   try {
    val connection=URL(watch.endpoint).openConnection() as HttpURLConnection
    connection.instanceFollowRedirects=false;connection.connectTimeout=15000;connection.readTimeout=15000
    connection.setRequestProperty("Accept","application/json");connection.setRequestProperty("User-Agent","VoiceRecorder-model-check")
    val json=try{check(connection.responseCode==200){"Metadata HTTP "+connection.responseCode};connection.inputStream.use{JSONObject(ModelUpdatePolicy.bounded(it,cancelled))}}finally{connection.disconnect()}
    val size=if(watch.pinnedBytes!=null)json.getLong("size")else null
    if(watch.pinnedBytes!=null)require(json.getString("type")=="file")
    watch.name+": "+ModelUpdatePolicy.spoken(ModelUpdatePolicy.compare(watch,json.getString(watch.field),size))
   }catch(e:java.util.concurrent.CancellationException){throw e}catch(e:Exception){watch.name+": the check could not run"}
  }
  if(cancelled())throw java.util.concurrent.CancellationException("Update check cancelled")
  val text="Checked at "+java.util.Date(now)+". New metadata requires adapter, size/hash, licence and quality review. Installed pins unchanged.\n"+rows.joinToString("\n")
  check(prefs.edit().putString("updates",text).commit()){"Cannot save update results"};AppLog.log(text);return text
 }
}
