package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class AudioArrangementHistoryTest {
 @Test fun undoRedoRestoresPlanAndSelectionExactly(){val a=AudioEditList.whole(100).split(0,40);val history=AudioArrangementHistory(a,1);val b=a.move(1,-1);history.commit(b,0);assertEquals(AudioArrangementHistory.State(a,1),history.undo());assertEquals(AudioArrangementHistory.State(b,0),history.redo())}
 @Test fun branchingClearsRedoButNotFailedChanges(){val a=AudioEditList.whole(100);val history=AudioArrangementHistory(a);history.commit(a.split(0,40),1);history.undo();try{history.commit(a,4);fail()}catch(_:IllegalArgumentException){};assertTrue(history.canRedo);history.commit(a.split(0,60),0);assertFalse(history.canRedo)}
 @Test fun noOpDoesNotConsumeHistoryOrEraseRedo(){val a=AudioEditList.whole(100);val h=AudioArrangementHistory(a);val b=a.split(0,40);h.commit(b,0);h.undo();assertFalse(h.commit(a,0));assertTrue(h.canRedo);assertFalse(h.canUndo)}
 @Test fun capacityBoundsOldStates(){val a=AudioEditList.whole(100);val h=AudioArrangementHistory(a,0,2);h.commit(a.trim(0,0,90),0);h.commit(a.trim(0,0,80),0);h.commit(a.trim(0,0,70),0);assertEquals(80L,h.undo().plan.frames);assertEquals(90L,h.undo().plan.frames);assertFalse(h.canUndo)}
 @Test fun selectionBeforeEditIsRestored(){val a=AudioEditList.whole(100).split(0,40);val h=AudioArrangementHistory(a);h.select(1);h.commit(a.duplicate(1),2);assertEquals(1,h.undo().selected)}
}
