package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class AppExitTest {
 @Test fun recordingIsFinishedBeforeClosing(){
  assertEquals(AppExit.Step.FINISH_RECORDING_FIRST,AppExit.plan(true));assertEquals(AppExit.Step.CLOSE_NOW,AppExit.plan(false))
  assertTrue(AppExit.spoken(AppExit.Step.FINISH_RECORDING_FIRST).contains("saving"))
 }
 @Test fun lowWarningOncePerDrop(){
  val w=BatteryWatch(20,10)
  assertNull(w.update(50,false));assertNull(w.update(21,false))
  assertEquals("Battery is low, 20 percent.",w.update(20,false));assertNull(w.update(19,false));assertNull(w.update(15,false))
 }
 @Test fun criticalWarnsAfterLowAndOnlyOnce(){
  val w=BatteryWatch(20,10);w.update(20,false)
  assertTrue(w.update(10,false)!!.startsWith("Battery is very low"));assertNull(w.update(9,false))
 }
 @Test fun criticalWithoutLowFirstAndRearmAfterCharging(){
  val w=BatteryWatch(20,10)
  assertTrue(w.update(8,false)!!.contains("very low"));assertNull(w.update(8,false))
  assertNull(w.update(8,true));assertNull(w.update(60,true))
  assertNotNull(w.update(19,false))
 }
 @Test fun chargingOrUnknownStaysSilent(){
  val w=BatteryWatch(20,10);assertNull(w.update(5,true));assertNull(w.update(-1,false))
 }
 @Test fun newSettingsHaveDefaults(){
  assertEquals(20,AppLimits.Key.LOW_BATTERY_PCT.default);assertEquals(10,AppLimits.Key.CRITICAL_BATTERY_PCT.default);assertEquals(1,AppLimits.Key.KEEP_RUNNING.default)
 }
}
