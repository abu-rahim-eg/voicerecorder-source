package com.fathi.voicerecorder

import android.os.Environment
import java.io.File

/**
 * One English root for everything he keeps: Studio Pro, with a section per kind of file.
 * Nothing is ever moved or deleted. The folders earlier versions used stay readable through the legacy helpers here.
 * A folder that cannot be used is never a silent change: the reason is kept in words by [notices] for the screen to show.
 */
internal object StudioPro {
 const val ROOT="Studio Pro"
 /** A folder the app can use, plus the reason when it had to fall back to an older one. */
 data class Place(val dir:File,val reason:String?)

 private val checked=mutableMapOf<String,Place>()
 private val reasons=mutableMapOf<String,String>()

 /** Unit tests point this at a temporary folder. The app leaves it null and uses shared storage. */
 internal var rootOverride:File? = null

 fun root():File = rootOverride ?: File(Environment.getExternalStorageDirectory(),ROOT)

 /** Where recordings were written before this root. Read only, never written, never cleaned. */
 fun legacyRecordings():File{
  val base=Environment.getExternalStorageDirectory()
  val old=File(base,"تسجيلات")
  return if(old.isDirectory)old else File(base,"Recordings")
 }
 /** Where earlier versions installed models. Read only. */
 fun legacyModels():File=File(Environment.getExternalStorageDirectory(),"مسجل الصوت")

 fun recordings():Place=place("Recordings",legacyRecordings())
 fun projects():Place=place("Projects",null)
 fun samples():Place=place("Samples",null)
 fun models():Place=place("Models",null)
 fun exports():Place=place("Exports",null)

 /** Every section whose folder had to fall back or could not be used, in words a person can hear. */
 @Synchronized fun notices():List<String> = reasons.values.toList()

 @Synchronized internal fun place(section:String,fallback:File?):Place{
  checked[section]?.let{return it}
  val dir=File(root(),section)
  val reason=whyUnusable(dir)
  val result=when {
   reason==null->Place(dir,null)
   fallback!=null && fallback.isDirectory->Place(fallback,"Studio Pro/"+section+" cannot be used because "+reason+", so the older folder at "+fallback.absolutePath+" is used instead. Nothing is moved.")
   else->Place(dir,reason)
  }
  checked[section]=result
  val reasonText=result.reason
  if(reasonText==null)reasons.remove(section) else reasons[section]="Studio Pro/"+section+": "+reasonText
  return result
 }

 /** Null when the folder exists, or was created, and accepts a new file; otherwise the reason in words.
  * The test file has a name of its own, so a file that was already there is never touched. */
 fun whyUnusable(dir:File):String? {
  if(!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory)return "the folder could not be created"
  val probe=File(dir,".studio_pro_write_check_"+java.util.UUID.randomUUID().toString().take(8))
  return try {
   if(!probe.createNewFile())return "the folder refused a new file"
   if(!probe.delete())return "the folder refused to remove its test file"
   null
  } catch(e:Exception){"the folder refused a new file: "+(e.message ?: "the app could not say why")}
 }

 /** Forgets the cached answer, so a folder that was fixed is tried again. */
 @Synchronized fun recheck(){checked.clear();reasons.clear()}
}
