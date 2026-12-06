package com.fathi.voicerecorder

/** A retired draft closes only after every playback pair releases its lease. */
internal class PreviewLease(private val cleanup: ()->Unit) {
 private var users=0
 private var retired=false
 private var closed=false
 @Synchronized fun acquire(): ()->Unit {
  check(!retired && !closed);users++
  var released=false
  return { synchronized(this) { if(!released) {released=true;users--;closeIfUnused()} } }
 }
 @Synchronized fun retire() {retired=true;closeIfUnused()}
 private fun closeIfUnused() {if(retired && users==0 && !closed){closed=true;cleanup()}}
}
