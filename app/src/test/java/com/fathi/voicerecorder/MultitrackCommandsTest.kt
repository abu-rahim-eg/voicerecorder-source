package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import com.fathi.voicerecorder.MultitrackCommands.Cmd

class MultitrackCommandsTest {
 private fun bar():MultitrackCommands.QuickBar{var v:String?=null;return MultitrackCommands.QuickBar({v},{v=it})}
 @Test fun menusToolbarAndDefaultsAreAsApproved(){
  assertEquals(listOf("File","Edit","Track","View","Tools","Help"),MultitrackCommands.MENUS.map{it.first})
  assertEquals(listOf("Play","Stop","Record","Loop","Cursor here","Split at cursor","Undo","Redo","Render","Status"),MultitrackCommands.TOOLBAR.map{it.label})
  assertEquals(listOf(Cmd.PLAY,Cmd.STOP,Cmd.STATUS,Cmd.UNDO,Cmd.RENDER),MultitrackCommands.QUICK_DEFAULT)
 }
 @Test fun everyCommandIsInSomeMenuAndHasHelp(){
  val inMenus=MultitrackCommands.MENUS.flatMap{it.second}.toSet()
  for(c in Cmd.values()){assertTrue(c.name,c in inMenus);assertTrue(c.help.isNotBlank())}
 }
 @Test fun quickBarAddRemoveMoveReset(){
  val b=bar();assertTrue(b.isDefault());b.add(Cmd.SPLIT);b.add(Cmd.SPLIT);assertEquals(6,b.items().size);assertFalse(b.isDefault())
  b.move(Cmd.SPLIT,-5);assertEquals(Cmd.SPLIT,b.items().first());b.move(Cmd.SPLIT,99);assertEquals(Cmd.SPLIT,b.items().last())
  b.remove(Cmd.PLAY);assertFalse(Cmd.PLAY in b.items());assertTrue(Cmd.PLAY in b.available())
  b.reset();assertEquals(MultitrackCommands.QUICK_DEFAULT,b.items());assertTrue(b.isDefault())
 }
 @Test fun emptyBarStaysEmptyAndUnknownIdsDropped(){
  var v:String?="PLAY,NOPE,STOP";val b=MultitrackCommands.QuickBar({v},{v=it});assertEquals(listOf(Cmd.PLAY,Cmd.STOP),b.items())
  b.remove(Cmd.PLAY);b.remove(Cmd.STOP);assertEquals(emptyList<Cmd>(),b.items())
 }
 @Test fun hubRunsRegisteredAndRefusesOthers(){
  val h=MultitrackCommands.Hub();var n=0;h.set(Cmd.PLAY){n++}
  assertTrue(h.run(Cmd.PLAY));assertEquals(1,n);assertFalse(h.run(Cmd.STOP));h.clear(Cmd.PLAY);assertFalse(h.run(Cmd.PLAY))
 }
 @Test fun splitTargetNeedsExactlyOneClipUnderCursor(){
  val src=MultitrackProject.Source("s",  "/s.wav",1000,48000,1)
  val p=MultitrackProject("P",48000,listOf(src),listOf(MultitrackProject.Track("t1","T1",listOf(MultitrackProject.Clip("a","s",0,500,100),MultitrackProject.Clip("b","s",0,200,700)))))
  assertEquals("a" to 50L,MultitrackCommands.splitTarget(p,MultitrackEdits.Selection(setOf("t1")),150))
  assertEquals("b" to 100L,MultitrackCommands.splitTarget(p,MultitrackEdits.Selection(clips=setOf("b")),800))
  assertNull(MultitrackCommands.splitTarget(p,MultitrackEdits.Selection(clips=setOf("a")),700));assertNull(MultitrackCommands.splitTarget(p,MultitrackEdits.Selection(),150))
  assertNull(MultitrackCommands.splitTarget(p,MultitrackEdits.Selection(setOf("t1")),100))
 }
}
