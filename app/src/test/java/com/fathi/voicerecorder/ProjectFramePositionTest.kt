package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class ProjectFramePositionTest {
 private fun project()=MultitrackProject("P",48000,listOf(MultitrackProject.Source("s","/original.wav",100,48000,1)),listOf(MultitrackProject.Track("t","T",List(30){MultitrackProject.Clip("c$it","s",0,100,it*100L)})))
 @Test fun selectedPageUsesSameOrderingAsTimeline(){val p=project();assertEquals(0,ProjectFramePosition.pageFor(p,"c0"));assertEquals(1,ProjectFramePosition.pageFor(p,"c29"));val q=p.move("c29",0L);assertEquals(0,ProjectFramePosition.pageFor(q,"c29"));try{ProjectFramePosition.pageFor(p,"missing");fail()}catch(_:IllegalArgumentException){}}
}
