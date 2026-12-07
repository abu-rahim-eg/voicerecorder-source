package com.fathi.voicerecorder

import android.os.Environment
import java.io.File

/**
 * One English root for everything he keeps: Studio Pro, with a section per kind of file.
 * Nothing is ever moved or deleted. The folders earlier versions used stay readable through the legacy helpers here.
 */
internal object StudioPro {
 const val ROOT="Studio Pro"
 /** A folder the app can use, plus the reason when it had to fall back to an older one. */
 data class Place(val dir:File,val reason:String?)

 private val checked=mutableMapOf<String,Place>()

 fun root()=File(Environment.getExternalStorageDirectory(),ROOT)

 /** Where recordings were written before this root. Read only, never written, never cleaned. */
 fun legacyRecordings():File{
  val base=Environment.getExternalStorageDirectory()
  val old=File(base,"\u062a\u0633\u062c\u064a\u0644\u0627\u062a")
  return if(old.isDirectory)old else File(base,"Recordings")
 }
 /** Where earlier versions installed models. Read only. */
 fun legacyModels():File=File(Environment.getExternalStorageDirectory(),"\u0645\u0633\u062c\u0644 \u0627\u0644\u0635\u0648\u062a")

 fun recordings():Place=place("Recordings",legacyRecordings())
 fun projects():Place=place("Projects",null)
 fun samples():Place=place("Samples",null)
 fun models():Place=place("Models",null)
 fun exports():Place=place("Exports",null)

 @Synchronized private fun place(section:String,fallback:File?):Place{
  checked[section]?.let{return it}
  val dir=File(root(),section)
  val reason=whyUnusable(dir)
  val result=when {
   reason==null->Place(dir,null)
   fallback!=null && fallback.isDirectory->Place(fallback,"Studio Pro/"+section+" cannot be used because "+reason+", so the older folder "+fallback.name+" is used instead. Nothing was moved or deleted.")
   else->Place(dir,reason)
  }
  checked[section]=result
  return result
 }

 /** Null when the folder exists, or was created, and accepts a new file; otherwise the reason in words. */
 fun whyUnusable(dir:File):String? {
  if(!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory)return "the folder could not be created"
  val probe=File(dir,".studio_pro_write_check")
  return try {
   if(probe.exists() && !probe.delete())return "the folder refused to replace its test file"
   if(!probe.createNewFile())return "the folder refused a new file"
   if(!probe.delete())return "the folder refused to remove its test file"
   null
  } catch(e:Exception){"the folder refused a new file: "+(e.message ?: e.javaClass.simpleName)}
 }

 /** Forgets the cached answer, so a folder that was fixed is tried again. */
 @Synchronized fun recheck(){checked.clear()}
}
