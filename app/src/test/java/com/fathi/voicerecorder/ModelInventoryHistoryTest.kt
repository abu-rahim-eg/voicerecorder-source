package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ModelInventoryHistoryTest {
    private fun row(location:String="asset",authoritative:Boolean=true,status:ModelPlacementInventory.Status=ModelPlacementInventory.Status.VERIFIED)=ModelPlacementInventory.Observation("model.onnx",location,authoritative,status)
    @Test fun equalStatusesAreHistoricalSameNotFreshVerification(){
        val before=ModelInventoryHistory.capture(1,listOf(row()));val now=ModelInventoryHistory.capture(2,listOf(row()))
        val result=ModelInventoryHistory.compare(before,now)
        assertEquals(1L,result.previousAtMillis);assertEquals(2L,result.currentAtMillis)
        assertEquals(ModelInventoryHistory.Kind.SAME,result.changes.single().kind)
    }
    @Test fun statusAndAuthorityChangesAreBothReported(){
        val before=ModelInventoryHistory.capture(1,listOf(row()))
        for(current in listOf(row(status=ModelPlacementInventory.Status.UNAVAILABLE),row(authoritative=false))){
            assertEquals(ModelInventoryHistory.Kind.CHANGED,ModelInventoryHistory.compare(before,ModelInventoryHistory.capture(2,listOf(current))).changes.single().kind)
        }
    }
    @Test fun absentObservationIsNotInferredMissingOrDeleted(){
        val result=ModelInventoryHistory.compare(ModelInventoryHistory.capture(1,listOf(row())),ModelInventoryHistory.capture(2,emptyList())).changes.single()
        assertEquals(ModelInventoryHistory.Kind.NOT_OBSERVED,result.kind);assertNull(result.current);assertNotNull(result.previous)
    }
    @Test fun locationChangeIsExplicitAddedAndNotObserved(){
        val result=ModelInventoryHistory.compare(ModelInventoryHistory.capture(1,listOf(row("a"))),ModelInventoryHistory.capture(2,listOf(row("b"))))
        assertEquals(listOf(ModelInventoryHistory.Kind.NOT_OBSERVED,ModelInventoryHistory.Kind.ADDED),result.changes.map{it.kind})
    }
    @Test fun snapshotDefensivelyCopiesInput(){
        val input=mutableListOf(row());val snapshot=ModelInventoryHistory.capture(1,input);input.clear()
        assertEquals(1,snapshot.observations.size)
        try{(snapshot.observations as MutableList).clear();fail()}catch(_:UnsupportedOperationException){}
    }
    @Test fun invalidDuplicateAndOversizedSnapshotsFail(){
        for(rows in listOf(listOf(row(),row()),listOf(row(" ")),listOf(row("x".repeat(1025))),List(129){row(it.toString())})){
            try{ModelInventoryHistory.capture(1,rows);fail()}catch(_:IllegalArgumentException){}
        }
        try{ModelInventoryHistory.capture(0,emptyList());fail()}catch(_:IllegalArgumentException){}
    }
    @Test fun reversedTimeRefusesComparison(){
        try{ModelInventoryHistory.compare(ModelInventoryHistory.capture(2,emptyList()),ModelInventoryHistory.capture(1,emptyList()));fail()}catch(_:IllegalArgumentException){}
    }
}
