package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class ModelPlacementInventoryTest {
 @Test fun duplicateProposalPreservesLegacyUntilApproved(){val name=InstalledModelCatalog.gtcrn.asset;val r=ModelPlacementInventory.report(listOf(ModelPlacementInventory.Observation(name,"asset",true,ModelPlacementInventory.Status.VERIFIED),ModelPlacementInventory.Observation(name,"legacy",false,ModelPlacementInventory.Status.VERIFIED)));assertTrue(r.actions.any{it.contains("explicit cleanup approval")});assertEquals(2,r.rows.size)}
 @Test fun corruptAuthorityDoesNotRecommendAlternateFallback(){val name=InstalledModelCatalog.gtcrn.asset;val r=ModelPlacementInventory.report(listOf(ModelPlacementInventory.Observation(name,"asset",true,ModelPlacementInventory.Status.CORRUPT),ModelPlacementInventory.Observation(name,"legacy",false,ModelPlacementInventory.Status.VERIFIED)));assertTrue(r.actions.any{it.contains("Do not use alternate bytes silently")})}
 @Test fun unknownArtifactsArePreserved(){val r=ModelPlacementInventory.report(listOf(ModelPlacementInventory.Observation("unknown.onnx","legacy",false,ModelPlacementInventory.Status.VERIFIED)));assertTrue(r.actions.any{it.contains("Keep unknown")});assertTrue(r.rows.single().contains("manual review"))}
 @Test fun conflictingAuthorityNeedsDecision(){val name=InstalledModelCatalog.gtcrn.asset;val r=ModelPlacementInventory.report(listOf("a","b").map{ModelPlacementInventory.Observation(name,it,true,ModelPlacementInventory.Status.VERIFIED)});assertTrue(r.actions.any{it.contains("Resolve authoritative")})}
 @Test fun missingAlternateIsNotReportedAsDuplicate(){
  val name=InstalledModelCatalog.gtcrn.asset
  val report=ModelPlacementInventory.report(listOf(ModelPlacementInventory.Observation(name,"asset",true,ModelPlacementInventory.Status.VERIFIED),ModelPlacementInventory.Observation(name,"legacy",false,ModelPlacementInventory.Status.MISSING)))
  assertFalse(report.actions.any{it.contains("Possible legacy duplicates")})
 }
 @Test fun unavailableAlternatePreservesUnknownPresence(){
  val name=InstalledModelCatalog.gtcrn.asset
  val report=ModelPlacementInventory.report(listOf(ModelPlacementInventory.Observation(name,"asset",true,ModelPlacementInventory.Status.VERIFIED),ModelPlacementInventory.Observation(name,"legacy",false,ModelPlacementInventory.Status.UNAVAILABLE)))
  assertFalse(report.actions.any{it.contains("Possible legacy duplicates")});assertTrue(report.actions.any{it.contains("Duplicate presence is unknown")})
 }
 @Test fun corruptAlternateStillNeedsPreservation(){
  val name=InstalledModelCatalog.gtcrn.asset
  val report=ModelPlacementInventory.report(listOf(ModelPlacementInventory.Observation(name,"asset",true,ModelPlacementInventory.Status.VERIFIED),ModelPlacementInventory.Observation(name,"legacy",false,ModelPlacementInventory.Status.CORRUPT)))
  assertTrue(report.actions.any{it.contains("Possible legacy duplicates")})
 }
}
