package com.fathi.voicerecorder

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.*

/** Exact-pin upkeep and daily metadata discovery. No silent model upgrade or legacy cleanup. */
internal object ModelMaintenance {
 private const val ID=41702
 private val lock=java.util.concurrent.locks.ReentrantLock()
 private val mutable=kotlinx.coroutines.flow.MutableStateFlow("Model maintenance has not run in this process")
 val status:kotlinx.coroutines.flow.StateFlow<String> = mutable
 fun schedule(context:Context) {
  try{val scheduler=context.getSystemService(JobScheduler::class.java)
   if(scheduler.getPendingJob(ID)==null)check(scheduler.schedule(JobInfo.Builder(ID,ComponentName(context,ModelMaintenanceJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(ModelUpdatePolicy.INTERVAL).build())==JobScheduler.RESULT_SUCCESS){"Daily model job refused"}
  }catch(e:Exception){AppLog.error("Daily model schedule unavailable",e)}
 }
 fun run(context:Context,cancelled:()->Boolean={false}):String {
  if(!lock.tryLock())return "Another model maintenance check is active"
  try {
   fun checkCancel(){if(cancelled())throw java.util.concurrent.CancellationException("Model maintenance cancelled")}
   checkCancel();val rows=mutableListOf<String>()
   for(model in InstalledModelCatalog.models){checkCancel();rows+=try{BundledModelAccess.verifyOrRepair(context,model,cancelled)}catch(e:java.util.concurrent.CancellationException){throw e}catch(e:Exception){AppLog.error("Model upkeep failed",e);model.name+": unavailable; installed and recovery files retained"}}
   checkCancel()
   rows+=try{RoomModelFolder.load(context,true,repair=true,allowNetwork=false,cancelled=cancelled);"Room: exact reusable pin verified or migrated from existing bytes; network download requires your action"}catch(e:java.util.concurrent.CancellationException){throw e}catch(e:Exception){AppLog.error("Room model upkeep unavailable",e);"Room: unavailable; use explicit Download or Repair if missing or corrupt. No automatic external download; existing data retained."}
   checkCancel();rows+=ModelUpdateCheck.run(context,cancelled)
   checkCancel()
   val text=rows.joinToString("\n");mutable.value=text
   check(context.getSharedPreferences("model_maintenance",0).edit().putString("last_report",text).commit()){"Cannot save model maintenance report"}
   AppLog.log(text);return text
  } finally {lock.unlock()}
 }
 fun saved(context:Context)=context.getSharedPreferences("model_maintenance",0).getString("last_report","No completed maintenance report")!!
}

class ModelMaintenanceJob:JobService() {
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
 private var work:Job?=null
 override fun onStartJob(params:JobParameters):Boolean {
  AppLimits.init(applicationContext)
  AppLog.init(this)
  if(RecorderService.isRecording)return false
  work=scope.launch {
   var retry=false
   try{ModelMaintenance.run(applicationContext){!isActive || RecorderService.isRecording}}
   catch(e:CancellationException){throw e}
   catch(e:Exception){retry=true;AppLog.error("Daily model maintenance failed",e)}
   finally{if(isActive)jobFinished(params,retry)}
  }
  return true
 }
 override fun onStopJob(params:JobParameters):Boolean {work?.cancel();return true}
 override fun onDestroy(){scope.cancel();super.onDestroy()}
}
