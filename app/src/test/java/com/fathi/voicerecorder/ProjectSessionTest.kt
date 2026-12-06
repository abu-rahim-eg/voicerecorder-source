package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class ProjectSessionTest {
 private fun rec(n:String)=Recording(File("/tmp/"+n),n,1,1,n.substringAfterLast('.'),0)
 @Test fun offeredWavsAreTakenInOrderOnceAndOthersIgnored(){
  ProjectSession.clear()
  ProjectSession.offer(rec("a.wav"));ProjectSession.offer(rec("a.wav"));ProjectSession.offer(rec("b.mp3"));ProjectSession.offer(rec("c.wav"))
  assertEquals(2,ProjectSession.size());assertEquals("a.wav",ProjectSession.take()!!.name);assertEquals("c.wav",ProjectSession.take()!!.name);assertNull(ProjectSession.take())
 }
 @Test fun clearEmptiesPending(){ProjectSession.offer(rec("x.wav"));ProjectSession.clear();assertEquals(0,ProjectSession.size())}
 @Test fun titleIsNewProjectUntilNamed(){
  assertEquals("New project",ProjectSession.title(null));assertEquals("New project",ProjectSession.title("Untitled project"));assertEquals("Interview",ProjectSession.title("Interview"))
  assertEquals("Close project and return to the main screen",ProjectSession.CLOSE_LABEL)
 }
}
