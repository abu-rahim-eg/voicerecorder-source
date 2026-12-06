package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class ProjectOperationOwnerTest {
 @Test fun disposalDefersCleanupUntilOwnedWorkCompletes(){var cleanup=0;var cancels=0;val owner=ProjectOperationOwner({cleanup++},{throw AssertionError(it)});val token=owner.begin()!!;owner.attach(token){cancels++};owner.dispose();assertEquals(1,cancels);assertEquals(0,cleanup);assertFalse(owner.current(token));owner.complete(token);owner.dispose();assertEquals(1,cleanup)}
 @Test fun disposeBeforeAttachCancelsOnAttachmentAndWaits(){var cleanup=0;var cancelled=false;val owner=ProjectOperationOwner({cleanup++},{});val t=owner.begin()!!;owner.dispose();assertEquals(0,cleanup);owner.attach(t){cancelled=true};assertTrue(cancelled);owner.complete(t);assertEquals(1,cleanup)}
 @Test fun staleCompletionCannotReleaseNewOperation(){var cleanup=0;val owner=ProjectOperationOwner({cleanup++},{});val a=owner.begin()!!;assertNull(owner.begin());owner.complete(a);val b=owner.begin()!!;owner.complete(a);assertTrue(owner.current(b));owner.dispose();assertEquals(0,cleanup);owner.complete(b);assertEquals(1,cleanup)}
 @Test fun noWorkDisposalCleansOnceAndRejectsNewWork(){var cleanup=0;val owner=ProjectOperationOwner({cleanup++},{});owner.dispose();owner.dispose();assertEquals(1,cleanup);assertNull(owner.begin())}
 @Test fun cancellationAndCleanupFailuresAreReportedWithoutSkippingCompletion(){val failures=mutableListOf<Throwable>();val owner=ProjectOperationOwner({error("cleanup")},{failures+=it});val t=owner.begin()!!;owner.attach(t){error("cancel")};owner.dispose();assertEquals(listOf("cancel"),failures.map{it.message});owner.complete(t);assertEquals(listOf("cancel","cleanup"),failures.map{it.message})}
 @Test fun synchronousCancellationCompletionCleansOnlyOnce(){var cleanup=0;val owner=ProjectOperationOwner({cleanup++},{});val t=owner.begin()!!;owner.attach(t){owner.complete(t)};owner.dispose();owner.complete(t);assertEquals(1,cleanup)}
}
