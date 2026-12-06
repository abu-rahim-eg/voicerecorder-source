package com.fathi.voicerecorder

import java.io.File

/** Named filter-list templates, for example "Room hiss". Starters ship with the app and cannot be deleted.
 * Your own templates are files in the Filter folder, shared by all projects. Applying a template adds its
 * filters to the end of the current list with new ids. It never replaces or removes what is there. */
internal object NoiseTemplates {
 const val EXT=".fxlist"
 const val MAX_BYTES=1024*1024
 data class Starter(val name:String,val help:String,val kinds:List<OrderedAudioEffects.Kind>)
 val STARTERS=listOf(
  Starter("Room hiss","Neural denoise, then a noise gate for the quiet parts",listOf(OrderedAudioEffects.Kind.GTCRN,OrderedAudioEffects.Kind.NOISE_GATE)),
  Starter("Mains hum","Removes 50 or 60 Hz hum",listOf(OrderedAudioEffects.Kind.HUM)),
  Starter("Clicks and pops","Isolated click repair",listOf(OrderedAudioEffects.Kind.CLICK)),
  Starter("Echoey room","Neural room dereverb",listOf(OrderedAudioEffects.Kind.ROOM)))
 fun dir(root:File)=File(root,"Filter")
 fun safeName(name:String)=DuckHelp.safeName(name)
 private fun file(root:File,name:String)=File(dir(root),safeName(name)+EXT)
 fun list(root:File):List<String> = dir(root).listFiles{f->f.isFile && f.name.endsWith(EXT)}?.map{it.name.removeSuffix(EXT)}?.sorted() ?: emptyList()
 /** Saves the whole list. Refuses an empty list and a name already used by a starter. */
 fun save(root:File,name:String,chain:OrderedAudioEffects):File {
  require(chain.items.isNotEmpty()){"The filter list is empty. Add filters first"}
  val n=safeName(name);require(STARTERS.none{it.name.equals(n,true)}){"That name belongs to a starter template. Choose another name"}
  val d=dir(root);check(d.isDirectory || d.mkdirs()){"Could not create the Filter folder"}
  val bytes=OrderedEffectsFile.encode(chain.copy(bypass=false));require(bytes.size<=MAX_BYTES){"Template too large"}
  val f=file(root,n);f.writeBytes(bytes);return f
 }
 fun load(root:File,name:String):OrderedAudioEffects {
  val f=file(root,name);require(f.isFile && f.length()<=MAX_BYTES){"No saved template with that name"}
  return OrderedEffectsFile.decode(f.readBytes())
 }
 fun delete(root:File,name:String):Boolean=file(root,name).delete()
 fun starter(name:String):OrderedAudioEffects {
  val s=requireNotNull(STARTERS.firstOrNull{it.name==name}){"Unknown starter"};return OrderedAudioEffects().add(s.kinds)
 }
 /** Adds the template's filters after the current ones. Every added filter gets a new id. */
 fun addTo(chain:OrderedAudioEffects,template:OrderedAudioEffects):OrderedAudioEffects {
  require(template.items.isNotEmpty()){"The template has no filters"}
  require(chain.items.size+template.items.size<=64){"At most 64 filters in one list"}
  val added=template.items.map{it.copy(id="f"+java.util.UUID.randomUUID().toString().replace("-",""))}
  return chain.copy(items=chain.items+added)
 }
 fun summary(t:OrderedAudioEffects)=t.items.joinToString(", "){it.kind.label}
}
