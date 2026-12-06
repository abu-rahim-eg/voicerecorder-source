package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
class ProjectDraftRecoveryTest {
 private fun root()=Files.createTempDirectory("draft-recovery").toFile()
 private fun project(name:String="P")=MultitrackProject(name,48000,emptyList(),emptyList())
 @Test fun explicitRestoreRoundTripsDecisionsWithoutAudio(){val r=root();val store=ProjectDraftRecovery(r);val p=project();val entry=store.save(p);assertEquals(p,store.restore(entry.filename));assertEquals(listOf(entry),store.inspect().entries);assertEquals(0,store.inspect().unreadable)}
 @Test fun onlyLastThreeCheckpointsRemainAndForeignFilesSurvive(){val r=root();val foreign=File(r,"original.wav").apply{writeText("untouched")};val store=ProjectDraftRecovery(r);repeat(5){store.save(project("P$it"))};assertEquals(3,store.inspect().entries.size);assertEquals("untouched",foreign.readText());assertFalse(r.list()!!.any{it.endsWith(".part")})}
 @Test fun corruptedCheckpointCannotRestoreAndIsCounted(){val r=root();val store=ProjectDraftRecovery(r);val e=store.save(project());val f=File(r,e.filename);val bytes=f.readBytes();bytes[bytes.lastIndex]=(bytes.last()+1).toByte();f.writeBytes(bytes);try{store.restore(e.filename);fail()}catch(_:IllegalStateException){};assertTrue(store.inspect().entries.isEmpty());assertEquals(1,store.inspect().unreadable)}
 @Test fun truncationAndTraversalCannotRestore(){val r=root();val store=ProjectDraftRecovery(r);val e=store.save(project());File(r,e.filename).writeBytes(byteArrayOf(1));assertEquals(1,store.inspect().unreadable);try{store.restore("../"+e.filename);fail()}catch(_:IllegalArgumentException){}}
 @Test fun symlinksAreNotReadOrPruned(){val r=root();val target=File(root(),"foreign.vrd").apply{writeText("foreign")};val link=File(r,"draft_1_00000000-0000-0000-0000-000000000000.vrd");Files.createSymbolicLink(link.toPath(),target.toPath());val store=ProjectDraftRecovery(r);assertTrue(store.inspect().entries.isEmpty());try{store.restore(link.name);fail()}catch(_:IllegalArgumentException){};repeat(4){store.save(project())};assertEquals("foreign",target.readText());assertTrue(Files.isSymbolicLink(link.toPath()))}
 @Test fun absentInspectionDoesNotCreateDirectory(){val r=File(root(),"absent");assertTrue(ProjectDraftRecovery(r).inspect().entries.isEmpty());assertFalse(r.exists())}
}
