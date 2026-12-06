package com.fathi.voicerecorder

/** Search over the command list. Every typed word must appear in the command name, its help, or its menu name. Names that start with a word come first. */
internal object CommandSearch {
 data class Hit(val command:MultitrackCommands.Cmd,val menu:String)
 fun menuOf(c:MultitrackCommands.Cmd):String=MultitrackCommands.MENUS.firstOrNull{c in it.second}?.first ?: "Other"
 fun search(query:String,exclude:Set<MultitrackCommands.Cmd> = emptySet()):List<Hit>{
  val words=query.lowercase(java.util.Locale.US).split(Regex("[^a-z0-9]+")).filter{it.isNotEmpty()}
  val all=MultitrackCommands.Cmd.values().filter{it !in exclude}.map{Hit(it,menuOf(it))}
  if(words.isEmpty())return all.sortedBy{it.command.label.lowercase(java.util.Locale.US)}
  fun text(h:Hit)=(h.command.label+" "+h.command.help+" "+h.menu).lowercase(java.util.Locale.US)
  fun score(h:Hit):Int{val label=h.command.label.lowercase(java.util.Locale.US);return words.count{label.startsWith(it)}*2+words.count{label.contains(it)}}
  return all.filter{h->words.all{it in text(h)}}.sortedWith(compareByDescending<Hit>{score(it)}.thenBy{it.command.label.lowercase(java.util.Locale.US)})
 }
}
