package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class ModelInventoryLocationTest {
 @Test fun sameIdentifierKeepsStableBoundedKeyWithoutRawUri(){
  val source="content://provider/tree/personal-folder"
  val label=ModelInventoryLocation.selectedRoom(source)
  assertEquals(label,ModelInventoryLocation.selectedRoom(source));assertTrue(label.length<128)
  assertFalse(label.contains("content://"));assertFalse(label.contains("personal-folder"))
 }
 @Test fun changedSelectedFolderIsNotFalselySameLocation(){
  val a=ModelInventoryLocation.selectedRoom("content://provider/tree/a")
  val b=ModelInventoryLocation.selectedRoom("content://provider/tree/b")
  assertNotEquals(a,b)
  fun snapshot(at:Long,label:String)=ModelInventoryHistory.capture(at,listOf(ModelPlacementInventory.Observation("room.onnx",label,true,ModelPlacementInventory.Status.VERIFIED)))
  assertEquals(setOf(ModelInventoryHistory.Kind.ADDED,ModelInventoryHistory.Kind.NOT_OBSERVED),ModelInventoryHistory.compare(snapshot(1,a),snapshot(2,b)).changes.map{it.kind}.toSet())
 }
 @Test fun emptyAndOversizedIdentifiersAreRejected(){
  for(value in listOf(" ","a".repeat(16385))){try{ModelInventoryLocation.selectedRoom(value);fail()}catch(_:IllegalArgumentException){}}
 }
}
