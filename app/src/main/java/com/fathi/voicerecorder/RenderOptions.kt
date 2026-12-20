package com.fathi.voicerecorder

import java.io.File

/** Render window choices. Every choice has a default. "Remember my settings" decides whether the choices survive the window. */
internal object RenderOptions {
 data class Choice(val format:FrozenFileExport.Format=DEFAULT_FORMAT,val rate:Int=0,val quality:Int=0,val name:String="")
 val DEFAULT_FORMAT=FrozenFileExport.Format.WAV
 val RATES=listOf(0,16000,44100,48000)
 fun rateLabel(r:Int)=if(r==0)"Keep project rate" else r.toString()+" Hz"
 fun qualities(f:FrozenFileExport.Format):List<Int> = when(f){
  FrozenFileExport.Format.MP3->listOf(128,192,256,320)
  FrozenFileExport.Format.AAC->listOf(96,128,192,256)
  FrozenFileExport.Format.OPUS->listOf(32,64,96,128)
  FrozenFileExport.Format.FLAC16,FrozenFileExport.Format.FLAC24->listOf(0,3,5,8)
  else->emptyList()
 }
 fun defaultQuality(f:FrozenFileExport.Format):Int=when(f){
  FrozenFileExport.Format.MP3->192;FrozenFileExport.Format.AAC->128;FrozenFileExport.Format.OPUS->96
  FrozenFileExport.Format.FLAC16,FrozenFileExport.Format.FLAC24->5;else->0
 }
 fun qualityLabel(f:FrozenFileExport.Format,q:Int)=when(f){
  FrozenFileExport.Format.FLAC16,FrozenFileExport.Format.FLAC24->"FLAC compression level "+q
  FrozenFileExport.Format.MP3,FrozenFileExport.Format.AAC,FrozenFileExport.Format.OPUS->q.toString()+" kbps"
  else->"Not used for this format"
 }
 fun normalized(c:Choice):Choice{
  val list=qualities(c.format)
  val q=if(list.isEmpty())0 else if(c.quality in list)c.quality else defaultQuality(c.format)
  return c.copy(quality=q,rate=if(c.rate in RATES)c.rate else 0)
 }
 fun nextFormat(f:FrozenFileExport.Format):FrozenFileExport.Format{val all=FrozenFileExport.Format.values();return all[(f.ordinal+1)%all.size]}
 fun nextQuality(f:FrozenFileExport.Format,q:Int):Int{val l=qualities(f);return if(l.isEmpty())0 else l[(l.indexOf(q)+1).mod(l.size)]}
 fun nextRate(r:Int)=RATES[(RATES.indexOf(r)+1).mod(RATES.size)]
 /** Plain file name from the project name. No path parts, no control characters, never empty. */
 fun cleanName(raw:String,fallback:String="Render"):String{
  val s=raw.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")," ").replace(Regex("\\s+")," ").trim().trim('.').take(100).trim()
  return if(s.isBlank())fallback else s
 }
 fun defaultName(projectName:String?)=cleanName(ProjectSession.title(projectName),"New project")
 /** A new file in [folder]. An existing file is never replaced: " (2)", " (3)" are tried. */
 fun target(folder:File,name:String,ext:String):File{
  val base=cleanName(name)
  var f=File(folder,base+"."+ext);var n=2
  while(f.exists()){f=File(folder,base+" ("+n+")."+ext);n++;require(n<10000){"No free file name"}}
  return f
 }
 fun validateFolder(f:File):String?{
  if(!f.isAbsolute)return "Choose a full folder path that starts with a slash"
  if(f.exists() && !f.isDirectory)return "That path is a file, not a folder"
  return null
 }
 fun summary(c:Choice,folder:File,file:File)="Rendered "+file.name+" to "+folder.absolutePath+". Format "+c.format.label+", "+SpokenFormat.rate(c.rate)+(if(qualities(c.format).isEmpty())"" else ", "+qualityLabel(c.format,c.quality))+"."

 /** Stored choices. Strings and numbers, so tests run without Android. */
 interface Backing{fun getString(k:String):String?;fun putString(k:String,v:String);fun getInt(k:String,d:Int):Int;fun putInt(k:String,v:Int);fun remove(k:String)}
 class Memory:Backing{
  private val m=mutableMapOf<String,Any>()
  override fun getString(k:String)=m[k] as String?
  override fun putString(k:String,v:String){m[k]=v}
  override fun getInt(k:String,d:Int)=(m[k] as Int?) ?: d
  override fun putInt(k:String,v:Int){m[k]=v}
  override fun remove(k:String){m.remove(k)}
 }
 class Store(private val b:Backing,private val defaultFolder:()->File){
  fun remember():Boolean=b.getInt("remember",1)==1
  fun setRemember(on:Boolean){b.putInt("remember",if(on)1 else 0)}
  fun folder():File=b.getString("folder")?.takeIf{validateFolder(File(it))==null}?.let(::File) ?: defaultFolder()
  fun isDefaultFolder()=b.getString("folder")==null
  fun setFolder(path:String){val f=File(path.trim());val problem=validateFolder(f);require(problem==null){problem!!};b.putString("folder",f.path)}
  fun resetFolder(){b.remove("folder")}
  /** The saved choices, or defaults when remembering is off. Name is never remembered: it follows the project. */
  fun load():Choice{
   if(!remember())return Choice()
   val f=b.getString("format")?.let{n->FrozenFileExport.Format.values().firstOrNull{it.name==n}} ?: DEFAULT_FORMAT
   return normalized(Choice(f,b.getInt("rate",0),b.getInt("quality",defaultQuality(f))))
  }
  fun save(c:Choice){if(remember()){val n=normalized(c);b.putString("format",n.format.name);b.putInt("rate",n.rate);b.putInt("quality",n.quality)}}
  fun resetChoices(){b.remove("format");b.remove("rate");b.remove("quality")}
  fun resetAll(){resetChoices();resetFolder();b.remove("remember")}
 }
 fun store(context:android.content.Context):Store{
  val prefs=context.applicationContext.getSharedPreferences("render_window",android.content.Context.MODE_PRIVATE)
  return Store(object:Backing{
   override fun getString(k:String)=prefs.getString(k,null)
   override fun putString(k:String,v:String){prefs.edit().putString(k,v).apply()}
   override fun getInt(k:String,d:Int)=prefs.getInt(k,d)
   override fun putInt(k:String,v:Int){prefs.edit().putInt(k,v).apply()}
   override fun remove(k:String){prefs.edit().remove(k).apply()}
  }){File(android.os.Environment.getExternalStorageDirectory(),"Studio Pro/Renders")}
 }
}
