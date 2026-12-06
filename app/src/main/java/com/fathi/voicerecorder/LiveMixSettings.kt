package com.fathi.voicerecorder

/** Live mixer settings. Every setting has a default, a range and a reset. Values outside the range are refused. */
internal object LiveMixSettings {
 enum class Key(val id:String,val label:String,val default:Int,val min:Int,val max:Int,val unit:String,val help:String) {
  CHUNK_SECONDS("chunk_seconds","Seconds processed per piece",5,1,30," seconds","Live filters work on pieces of this length. Shorter pieces react faster to an edit but cost more processing."),
  CHUNKS_AHEAD("chunks_ahead","Pieces prepared ahead",2,1,6," pieces","How many pieces are prepared before the playhead. More pieces mean fewer waits but more memory."),
  RAM_CACHE_MB("ram_cache_mb","Memory cache",128,32,512," MB","Memory used to keep prepared audio. Older pieces are dropped first."),
  DISK_CACHE_MB("disk_cache_mb","Temporary storage cache",500,100,4096," MB","Temporary storage used to keep rendered pieces. Old pieces are removed first."),
  EDIT_BACKUP_SECONDS("edit_backup_seconds","Back up after an edit",1,0,10," seconds","After an edit pauses playback, it resumes this many seconds earlier. Zero resumes exactly where it paused."),
  IDLE_RESUME_SECONDS("idle_resume_seconds","Idle time before automatic resume",5,2,30," seconds","Playback resumes by itself after you stop editing for this long."),
  AUTO_RESUME("auto_resume","Resume automatically after an edit",1,0,1,"","1 means on, 0 means off."),
  WAIT_MODE("wait_mode","When filters are not ready",0,0,1,"","0 waits and says so. 1 plays the unfiltered sound meanwhile and says so.");
  fun valid(v:Int)=v in min..max
 }
 fun interface Backing {
  fun getInt(key:String,default:Int):Int
 }
 interface MutableBacking:Backing {
  fun putInt(key:String,value:Int)
  fun remove(key:String)
 }
 class MemoryBacking:MutableBacking {
  private val map=mutableMapOf<String,Int>()
  override fun getInt(key:String,default:Int)=map[key] ?: default
  override fun putInt(key:String,value:Int){map[key]=value}
  override fun remove(key:String){map.remove(key)}
 }
 class Store(private val backing:MutableBacking) {
  fun get(key:Key):Int{val v=backing.getInt(key.id,key.default);return if(key.valid(v))v else key.default}
  fun set(key:Key,value:Int){require(key.valid(value)){key.label+" must be "+key.min+" to "+key.max};backing.putInt(key.id,value)}
  fun reset(key:Key){backing.remove(key.id)}
  fun resetAll(){Key.values().forEach{backing.remove(it.id)}}
  fun isDefault(key:Key)=get(key)==key.default
  fun all():Map<Key,Int> = Key.values().associateWith{get(it)}
 }
 fun store(context:android.content.Context):Store {
  val prefs=context.applicationContext.getSharedPreferences("live_mixer",android.content.Context.MODE_PRIVATE)
  return Store(object:MutableBacking{
   override fun getInt(key:String,default:Int)=prefs.getInt(key,default)
   override fun putInt(key:String,value:Int){prefs.edit().putInt(key,value).apply()}
   override fun remove(key:String){prefs.edit().remove(key).apply()}
  })
 }
}
