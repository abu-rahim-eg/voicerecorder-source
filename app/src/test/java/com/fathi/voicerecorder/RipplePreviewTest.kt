package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class RipplePreviewTest {
 private fun clip(id:String,frames:Long,pos:Long)=MultitrackProject.Clip(id,"s1",0,frames,pos)
 private fun base(ripple:MultitrackEdits.Ripple=MultitrackEdits.Ripple.ALL,music:Boolean?=null):MultitrackProject {
  val v=MultitrackProject.Track("t1","Voice",listOf(clip("a",8000,0),clip("b",8000,16000),clip("c",8000,32000)))
  val m=MultitrackProject.Track("t2","Music",listOf(clip("m",16000,16000)),ripple=music)
  return MultitrackProject("p",8000,listOf(MultitrackProject.Source("s1","/s.wav",100000,8000,1)),listOf(v,m),ripple=ripple)
 }
 private fun sel(vararg ids:String)=MultitrackEdits.Selection(clips=ids.toSet())
 @Test fun statusSpeaksProjectSettingAndEachTrack(){
  val s=RipplePreview.status(base(MultitrackEdits.Ripple.TRACK,false),sel("a"))
  assertTrue(s,s.contains("the edited track only"));assertTrue(s,s.contains("Voice: follows the project setting, which now means it moves"));assertTrue(s,s.contains("Music: off"));assertTrue(s,s.contains("moves Voice"))
 }
 @Test fun statusWithNothingSelectedAndOffProject(){
  val s=RipplePreview.status(base(MultitrackEdits.Ripple.OFF,true),MultitrackEdits.Selection())
  assertTrue(s,s.contains("Ripple for the project is off"));assertTrue(s,s.contains("Music: on"));assertTrue(s.contains("With nothing selected, an edit moves Music"))
 }
 @Test fun previewNudgeChangesNothingAndSpeaksWhatMoves(){
  val p=base();val before=p.toString();val s=RipplePreview.nudge(p,sel("b"),4000,MultitrackEdits.Ripple.ALL,emptySet())
  assertTrue(s,s.startsWith("Preview, nothing changed"));assertTrue(s,s.contains("later by 50 hundredths"));assertTrue(s.contains("Ripple on Voice"));assertEquals(before,p.toString())
 }
 @Test fun previewRefusalIsSpokenNotThrown(){
  val s=RipplePreview.nudge(base(),sel("a"),-100,MultitrackEdits.Ripple.ALL,emptySet());assertTrue(s,s.contains("would be refused"))
  val l=RipplePreview.deleteAndClose(base(),sel("a"),setOf("t1"));assertTrue(l,l.contains("would be refused: A locked track"))
 }
 @Test fun previewDeleteInsertSilenceAndGap(){
  val p=base();val d=RipplePreview.deleteAndClose(p,sel("b"),emptySet());assertTrue(d,d.contains("earlier by 1 second"));assertTrue(d.contains("Ripple on Voice"))
  val i=RipplePreview.insertSilence(p,sel("a"),4000,2000,emptySet());assertTrue(i,i.contains("1 clip would be split"));assertTrue(i.contains("Silence of 25 hundredths"))
  val g=RipplePreview.setGap(p,sel("a"),4000,MultitrackEdits.Ripple.ALL,emptySet());assertTrue(g,g.startsWith("Preview, nothing changed"));assertTrue(g,g.contains("Gap between clip 1 on track 1 and clip 2 on track 1"))
  assertEquals(16000L,p.tracks[0].clips[1].position)
 }
}
