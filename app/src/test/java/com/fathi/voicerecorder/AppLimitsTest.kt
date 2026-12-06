package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class AppLimitsTest {
 private fun store()=AppLimits.Store(AppLimits.Memory())
 @Test fun defaultsAreInRangeAndMatchOldConstants(){
  for(k in AppLimits.Key.values())assertTrue(k.label,k.valid(k.default))
  assertEquals(16,AppLimits.Key.RESERVE_MB.default);assertEquals(64,AppLimits.Key.UNDO_PROJECTS.default);assertEquals(200,AppLimits.Key.SNAPSHOT_FILES.default)
  assertEquals(24,AppLimits.Key.MODEL_CHECK_HOURS.default);assertEquals(1024,AppLimits.Key.EXPORT_JOBS_MB.default)
  assertEquals(16L*1024*1024,AudioStorageBudget.RESERVE);assertEquals(5,FileFade.PREVIEW_SECONDS);assertEquals(100,CrossfadePlan.DEFAULT_MS)
 }
 @Test fun setResetAndRefuseOutOfRange(){
  val s=store();s.set(AppLimits.Key.FADE_PREVIEW,9);assertEquals(9,s.get(AppLimits.Key.FADE_PREVIEW));assertFalse(s.isDefault(AppLimits.Key.FADE_PREVIEW))
  assertThrows(IllegalArgumentException::class.java){s.set(AppLimits.Key.FADE_PREVIEW,99)}
  s.reset(AppLimits.Key.FADE_PREVIEW);assertTrue(s.isDefault(AppLimits.Key.FADE_PREVIEW))
  s.set(AppLimits.Key.RESERVE_MB,100);s.set(AppLimits.Key.UNDO_PROJECTS,9);s.resetAll();assertTrue(s.all().all{(k,v)->v==k.default})
 }
 @Test fun liveStoreChangesTheUsedValue(){
  val s=store();AppLimits.use(s)
  try{s.set(AppLimits.Key.RESERVE_MB,32);assertEquals(32L*1024*1024,AudioStorageBudget.RESERVE);s.set(AppLimits.Key.MODEL_CHECK_HOURS,1);assertEquals(3600000L,ModelUpdatePolicy.INTERVAL)}
  finally{AppLimits.use(store())}
 }
}
