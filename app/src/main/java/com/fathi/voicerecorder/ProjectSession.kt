package com.fathi.voicerecorder

/** Recordings opened since the current project started. The Project tab adds each as a clean track: no EQ, no filters. */
internal object ProjectSession {
 private val pending=ArrayList<Recording>()
 @Synchronized fun offer(r:Recording){if(r.ext=="wav" && pending.none{it.file==r.file})pending.add(r)}
 @Synchronized fun take():Recording?=if(pending.isEmpty())null else pending.removeAt(0)
 @Synchronized fun clear(){pending.clear()}
 @Synchronized fun size()=pending.size
 const val NEW_NAME="New project"
 const val DEFAULT_PROJECT_NAME="Untitled project"
 fun title(name:String?)=if(name==null || name.isBlank() || name==DEFAULT_PROJECT_NAME)NEW_NAME else name
 const val CLOSE_LABEL="Close project and return to the main screen"
}
