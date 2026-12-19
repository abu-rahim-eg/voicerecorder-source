package com.fathi.voicerecorder

/** Every command the multi-track menu bar, toolbar and quick bar can run. The bars only exist on the multi-track screen. */
internal object MultitrackCommands {
 enum class Cmd(val label:String,val help:String){
  PLAY("Play","Play from the cursor"),STOP("Stop","Stop where it is and say the position"),FROM_LAST_STOP("From last stop","Play from the last stop, two seconds earlier"),
  CURSOR_HERE("Cursor here","Put the cursor at the playhead"),LOOP_IN("Loop in","Set the loop start at the playhead"),LOOP_OUT("Loop out","Set the loop end at the playhead"),LOOP("Loop","Region loop on or off"),
  AB("A/B with and without filters","Switch between with filters and without filters at the same position"),STATUS("Status","Say the position, percent, and muted and solo tracks"),
  RECORD("Record","Close the project and go to the Record tab"),
  COPY("Copy clips","Copy the selected clips"),CUT("Cut clips","Copy the selected clips and remove them, leaving a gap"),PASTE("Paste clips","Paste at the cursor"),DELETE_RIPPLE("Delete and close the gap","Remove the selected clips and shift later clips earlier"),SPLIT_ALL("Split selected tracks at cursor","Split every clip under the cursor on the selected tracks"),
  NUDGE("Nudge by exact amount","Move the selection by a typed amount"),SELECT_TIMES("Select by times","Select the clips between two typed times"),
  UNDO("Undo","Undo the last project change"),REDO("Redo","Redo the change you undid"),SPLIT("Split at cursor","Split the selected clip at the cursor"),CLEAR_SELECTION("Clear selection","Select nothing"),
  ADD_WAV("Add WAV track","Add a recording as a track"),ADD_EMPTY("Add empty track","Add a track with no clips"),ADD_EXTERNAL("Add external WAV in place","Add a WAV from another app without copying it"),
  MASTER_FILTERS("Master filter list","Open the filters on the master"),MASTER_ADD("Add effect to the master","Add a filter to the master"),MASTER_EQ("Edit master EQ","Open the master equalizer"),
  DUCKING("Ducking","Lower the music while the voice speaks"),CLIP_PANEL("Clip panel","One window for the selected clip: move, edges, gain, split, copy and more"),CLIP_EDGES("Edit clip edges","Change where one clip starts and ends, by time, percent, sliders or plus and minus"),SENDS("Sends and buses","Send tracks to a bus track with a level per send"),GROUPS("Track groups","Make groups of tracks and mute, solo or change gain for a whole group"),METER("Spoken meter","Say the level of the next two seconds"),TIMELINE("Timeline summary","Describe the timeline in words"),BYPASS("Hear with one filter bypassed","Listen with one chosen filter switched off"),
  SAVE("Save project","Open the Save window"),OPEN_FOLDER("Open project from the Project folder","List ZIP and project files in the Project folder"),OPEN_SAVED("Open saved project","List privately saved decisions"),
  RENDER("Render","Open the Render window"),SAVE_MASTER("Save separate mixed master","Write one float WAV of the mix"),CLOSE("Close project","Close the project and return to the main screen"),
  REPAIR_CLICK("Repair a click at the cursor","Split a short piece around the cursor and give it the click repair filter. Select a clip, or a track, and put the cursor on the click"),PAUSE_SPLIT("Split at pauses","Open a window that splits the selected clip at every pause and can export the pieces as separate files"),BOUNCE_CLIP("Bounce clip to a new file","Save the selected clip, with its gain, fades and filters, as a new WAV file. The project and the original stay as they are"),INSERT_SILENCE("Insert silence at the cursor","Insert a typed length of silence at the cursor and move later clips later"),WHERE_AM_I("Where am I","Say the cursor time, the clip under it on each track, the selection and the loop"),
  GO_TO_TIME("Go to time","Type a time in hours, minutes, seconds and hundredths, such as 00.01,02,50, and put the cursor there"),NEXT_EDGE("Next clip edge","Put the cursor on the next clip start or end, on the selected tracks or all tracks"),PREV_EDGE("Previous clip edge","Put the cursor on the previous clip start or end, on the selected tracks or all tracks"),MOVE_TO_CURSOR("Move selection to cursor","The earliest selected clip lands on the cursor and the others keep their gaps"),TRACK_NEXT("Move selection to next track","Move the selected clips one track down, keeping their start times"),TRACK_PREV("Move selection to previous track","Move the selected clips one track up, keeping their start times"),TRACK_SHIFT("Shift selection by tracks","Type how many tracks to move the selected clips, down or up, keeping each clip's start time"),SELECT_FROM_CURSOR("Select from cursor onward","Select every clip that starts at or after the cursor, on the selected tracks or on all tracks"),INSERT_FILE("Insert a file at the cursor","Pick one or more audio files and put the first exactly at the cursor, on the selected track or a new track. With ripple on, later clips move later to make room; with ripple off the file overlays"),LOOP_CLIP("Loop the clip while editing","Play the open or selected clip on a loop so you hear each change at once. Run it again to turn it off"),FIND_COMMAND("Find a command","Search every command by words, then run it"),
  DUPLICATE_CLIP("Duplicate clip","Copy the selected clip right after itself, or at the cursor"),CROSSFADE_JOINT("Fade across a joint","Fade the first clip out and the next clip in by a typed time. Clips do not move"),SET_GAP("Set gap between clips","Type the silent gap between two clips. The second clip and later clips move by the ripple rules"),
  RIPPLE_STATUS("Ripple status","Say the ripple setting for the project and each track, and which tracks an edit on the selection would move"),PREVIEW_DELETE("Preview delete and close the gap","Say what deleting the selected clips and closing the gap would move, without changing anything"),
  CLIP_DETAILS("Clip details","Show and copy everything about the selected clip, and type its start and length"),
  HELP("Help topics","What each menu and bar does"),
  ;
  val id:String get()=name
 }
 val MENUS:List<Pair<String,List<Cmd>>> = listOf(
  "File" to listOf(Cmd.SAVE,Cmd.OPEN_FOLDER,Cmd.OPEN_SAVED,Cmd.RENDER,Cmd.SAVE_MASTER,Cmd.CLOSE),
  "Edit" to listOf(Cmd.UNDO,Cmd.REDO,Cmd.SPLIT,Cmd.SPLIT_ALL,Cmd.CLIP_PANEL,Cmd.CLIP_EDGES,Cmd.CLIP_DETAILS,Cmd.COPY,Cmd.CUT,Cmd.PASTE,Cmd.DELETE_RIPPLE,Cmd.PREVIEW_DELETE,Cmd.NUDGE,Cmd.PAUSE_SPLIT,Cmd.REPAIR_CLICK,Cmd.BOUNCE_CLIP,Cmd.INSERT_SILENCE,Cmd.DUPLICATE_CLIP,Cmd.CROSSFADE_JOINT,Cmd.SET_GAP,Cmd.INSERT_FILE,Cmd.MOVE_TO_CURSOR,Cmd.TRACK_NEXT,Cmd.TRACK_PREV,Cmd.TRACK_SHIFT,Cmd.SELECT_FROM_CURSOR,Cmd.LOOP_CLIP,Cmd.WHERE_AM_I,Cmd.SELECT_TIMES,Cmd.CLEAR_SELECTION),
  "Track" to listOf(Cmd.GROUPS,Cmd.DUCKING,Cmd.SENDS,Cmd.ADD_WAV,Cmd.ADD_EMPTY,Cmd.ADD_EXTERNAL,Cmd.MASTER_FILTERS,Cmd.MASTER_ADD,Cmd.MASTER_EQ),
  "View" to listOf(Cmd.STATUS,Cmd.RIPPLE_STATUS,Cmd.METER,Cmd.TIMELINE,Cmd.AB,Cmd.BYPASS),
  "Tools" to listOf(Cmd.PLAY,Cmd.STOP,Cmd.FROM_LAST_STOP,Cmd.CURSOR_HERE,Cmd.GO_TO_TIME,Cmd.NEXT_EDGE,Cmd.PREV_EDGE,Cmd.LOOP_IN,Cmd.LOOP_OUT,Cmd.LOOP,Cmd.RECORD),
  "Help" to listOf(Cmd.FIND_COMMAND,Cmd.HELP)
 )
 val TOOLBAR=listOf(Cmd.PLAY,Cmd.STOP,Cmd.RECORD,Cmd.LOOP,Cmd.CURSOR_HERE,Cmd.SPLIT,Cmd.UNDO,Cmd.REDO,Cmd.RENDER,Cmd.STATUS)
 val QUICK_DEFAULT=listOf(Cmd.PLAY,Cmd.STOP,Cmd.STATUS,Cmd.UNDO,Cmd.RENDER)
 fun fromId(id:String)=Cmd.values().firstOrNull{it.id==id}

 /** Menu commands registered by the screen parts that own them. Missing ones answer "not available now". */
 class Hub{
  private val handlers=HashMap<Cmd,()->Unit>()
  var cursor:()->Long={0L}
  var loopEdges:()->List<Long> = {emptyList()}
  var moveCursor:(Long)->Unit={}
  /** Turn the clip loop on for a range, or off with null. Returns the sentence to speak. */
  var clipLoop:(ClipLoop.Range?,Boolean)->String={_,_->"Player is not ready"}
  var adjustRegion:(Long,Long)->String={_,_->"No transport"}
  fun set(c:Cmd,h:()->Unit){handlers[c]=h}
  fun clear(c:Cmd){handlers.remove(c)}
  fun has(c:Cmd)=handlers.containsKey(c)
  fun run(c:Cmd):Boolean{val h=handlers[c] ?: return false;h();return true}
 }

 /** The quick bottom bar: add, remove, move, reset. Stored as comma separated ids. Unknown ids are dropped. */
 class QuickBar(private val get:()->String?,private val put:(String?)->Unit){
  fun items():List<Cmd> = get()?.split(',')?.filter{it.isNotBlank()}?.mapNotNull(::fromId)?.distinct() ?: QUICK_DEFAULT
  private fun save(l:List<Cmd>){put(l.joinToString(",")  { it.id })}
  fun add(c:Cmd){val l=items();if(c !in l)save(l+c)}
  fun remove(c:Cmd){save(items()-c)}
  fun move(c:Cmd,by:Int){val l=items().toMutableList();val i=l.indexOf(c);if(i<0)return;val j=(i+by).coerceIn(0,l.size-1);l.removeAt(i);l.add(j,c);save(l)}
  fun reset(){put(null)}
  fun isDefault()=items()==QUICK_DEFAULT
  fun available()=Cmd.values().filter{it !in items()}
 }
 fun quickBar(context:android.content.Context):QuickBar{
  val prefs=context.applicationContext.getSharedPreferences("quick_bar",android.content.Context.MODE_PRIVATE)
  return QuickBar({prefs.getString("items",null)},{v->prefs.edit().apply{if(v==null)remove("items") else putString("items",v)}.apply()})
 }

 /** The clip to split at the cursor: the single selected clip under it, or the only clip of the selected track under it. */
 fun splitTarget(p:MultitrackProject,s:MultitrackEdits.Selection,cursor:Long):Pair<String,Long>?{
  val candidates=p.tracks.flatMap{t->t.clips.filter{(it.id in s.clips || t.id in s.tracks) && cursor>it.position && cursor<it.position+it.frames}}
  val one=candidates.singleOrNull() ?: return null
  return one.id to (cursor-one.position)
 }
 val HELP_TEXT="Menu bar: File saves, opens and renders. Edit has undo, redo, split, split all selected tracks, copy, cut, paste, delete and close the gap, nudge by an exact typed amount, select by typed times and clear selection. Track opens track groups and ducking, adds tracks and opens master filters. View says the status, speaks the meter level on demand, describes the timeline and switches between with and without filters. Tools has the transport: play, stop, cursor and loop, and Record. Help opens this list. The toolbar below the menu bar has the ten most used buttons. The quick bar at the bottom has your own choice; change it in Settings, Quick bar."
}
