package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class MultitrackRelinkTest {
 private val a=MultitrackProject.ContentIdentity(100,"a".repeat(64))
 private val b=MultitrackProject.ContentIdentity(100,"b".repeat(64))
 private fun project()=MultitrackProject("P",48000,listOf(MultitrackProject.Source("s","/old.wav",10,48000,1,a)),listOf(MultitrackProject.Track("t","T",listOf(MultitrackProject.Clip("c","s",0,10,0)))))
 private fun resolver(identity:MultitrackProject.ContentIdentity)=MultitrackSources.Resolver{_,_->MultitrackSources.Observed(identity,10,48000,1)}
 @Test fun previewLeavesOriginalAndCommitPreservesClipDecisions(){val p=project();val proposal=MultitrackRelink.prepare(p,"s","content://provider/new",resolver(b));assertEquals("/old.wav",p.sources.single().reference);val q=MultitrackRelink.commit(p,proposal,resolver(b));assertEquals(p.tracks,q.tracks);assertEquals("content://provider/new",q.sources.single().reference);assertEquals(b,q.sources.single().identity)}
 @Test fun sourceChangedAfterPreviewCannotCommit(){val p=project();val proposal=MultitrackRelink.prepare(p,"s","content://provider/new",resolver(a));try{MultitrackRelink.commit(p,proposal,resolver(b));fail()}catch(_:IllegalStateException){};assertEquals(a,p.sources.single().identity)}
 @Test fun changedProjectNeedsFreshPreview(){val p=project();val proposal=MultitrackRelink.prepare(p,"s","content://provider/new",resolver(a));try{MultitrackRelink.commit(p.copy(name="Changed"),proposal,resolver(a));fail()}catch(_:IllegalArgumentException){}}
 @Test fun mismatchedFormatCannotBeProposed(){try{MultitrackRelink.prepare(project(),"s","content://provider/new",MultitrackSources.Resolver{_,_->MultitrackSources.Observed(a,11,48000,1)});fail()}catch(_:IllegalArgumentException){}}
}
