package com.fathi.voicerecorder

/** Adjustable limits and lengths. Every one has a default, a range and a reset. Before init (tests, first start) defaults apply. */
internal object AppLimits {
 enum class Key(val id:String,val label:String,val default:Int,val min:Int,val max:Int,val unit:String,val help:String) {
  RESERVE_MB("reserve_mb","Free space kept before work stops",16,4,512," MB","Temporary work is refused when less than this would be left."),
  UNDO_TOTAL_MB("undo_total_mb","Edit history total size",64,16,1024," MB","Total space for the saved edit history of all files."),
  UNDO_PROJECTS("undo_projects","Files with edit history",64,8,512," files","How many files keep an edit history."),
  SNAPSHOT_FILES("snapshot_files","Saved snapshots kept",200,20,1000," snapshots","Named snapshots are never removed silently. This is the most that can be kept."),
  SNAPSHOT_MB("snapshot_mb","Snapshot total size",32,8,512," MB","Total space for named snapshots."),
  CROSSFADE_PREVIEW("crossfade_preview","Crossfade preview length",3,1,15," seconds","Seconds heard before and after a join."),
  FADE_PREVIEW("fade_preview","Fade preview length",5,1,30," seconds","Seconds heard at the start or end when previewing fades."),
  DELETED_PREVIEW("deleted_preview","Deleted part preview length",5,1,30," seconds","Seconds heard around a deleted part."),
  FADE_DEFAULT_MS("fade_default_ms","Starting fade length",20,0,10000," ms","Fade length used when a fade panel opens for the first time."),
  CROSSFADE_DEFAULT_MS("crossfade_default_ms","Starting crossfade length",100,1,2000," ms","Crossfade length used when a crossfade panel opens for the first time."),
  MODEL_CHECK_HOURS("model_check_hours","Model update check interval",24,1,720," hours","How often the app checks for newer filter models."),
  LOW_BATTERY_PCT("low_battery_pct","Low battery warning level",20,5,50," percent","The app says the battery level aloud when it falls to this level while the app is running."),
  CRITICAL_BATTERY_PCT("critical_battery_pct","Very low battery warning level",10,2,30," percent","A second, more urgent spoken warning at this level."),
  KEEP_RUNNING("keep_running","Keep running in the background until Exit",1,0,1,"","1 keeps playback, recording and exports alive when you leave the app or lock the screen. 0 lets the system stop the app as usual."),
  EXPORT_JOBS_MB("export_jobs_mb","Export job storage limit",1024,128,16384," MB","Most space that queued export jobs may use. No job is deleted when it is reached.");
  fun valid(v:Int)=v in min..max
 }
 interface Backing { fun getInt(key:String,default:Int):Int; fun putInt(key:String,value:Int); fun remove(key:String) }
 class Memory:Backing {
  private val m=mutableMapOf<String,Int>()
  override fun getInt(key:String,default:Int)=m[key] ?: default
  override fun putInt(key:String,value:Int){m[key]=value}
  override fun remove(key:String){m.remove(key)}
 }
 class Store(private val b:Backing) {
  fun get(k:Key):Int{val v=b.getInt(k.id,k.default);return if(k.valid(v))v else k.default}
  fun set(k:Key,v:Int){require(k.valid(v)){k.label+" must be "+k.min+" to "+k.max};b.putInt(k.id,v)}
  fun reset(k:Key){b.remove(k.id)}
  fun resetAll(){Key.values().forEach{b.remove(it.id)}}
  fun isDefault(k:Key)=get(k)==k.default
  fun all():Map<Key,Int> = Key.values().associateWith{get(it)}
 }
 @Volatile private var store:Store=Store(Memory())
 @Volatile private var ready=false
 fun get(k:Key):Int=store.get(k)
 fun use(s:Store){store=s}
 fun store(context:android.content.Context):Store{
  val prefs=context.applicationContext.getSharedPreferences("app_limits",android.content.Context.MODE_PRIVATE)
  return Store(object:Backing{
   override fun getInt(key:String,default:Int)=prefs.getInt(key,default)
   override fun putInt(key:String,value:Int){prefs.edit().putInt(key,value).apply()}
   override fun remove(key:String){prefs.edit().remove(key).apply()}
  })
 }
 /** Safe to call from every entry point. */
 fun init(context:android.content.Context){if(!ready){synchronized(this){if(!ready){store=store(context);ready=true}}}}
}
