package com.fathi.voicerecorder

/** Where the rendered mix begins and ends. The mix begins at his start box and the file it renders ends at his end box.
 * An end of zero or below renders the whole project, which is what every audition and preview does. */
internal object MixRegion {
 /** The half-open frame range the rendered file covers, or null when the project is empty. */
 fun of(total:Long,startFrame:Long,endFrame:Long):Pair<Long,Long>? {
  if(total<=0L)return null
  val from=startFrame.coerceIn(0L,total-1)
  val to=if(endFrame<=0L)total else endFrame.coerceIn(from+1,total)
  return from to to
 }
}
