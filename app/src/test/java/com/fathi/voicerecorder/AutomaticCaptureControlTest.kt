package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test

class AutomaticCaptureControlTest {
 private fun controller()=AutomaticCaptureControl(AutomaticCaptureControl.Settings(-30,2,5),8000)
 @Test fun armWaitsForThresholdAndEqualityStarts(){val c=controller();c.arm();assertEquals(AutomaticCaptureControl.Transition.NONE,c.observe(-31.0,160));assertEquals(AutomaticCaptureControl.Transition.RESUME,c.observe(-30.0,160));assertEquals(AutomaticCaptureControl.State.RECORDING,c.state)}
 @Test fun quietDelayIsFrameBasedAndLoudWindowResets(){val c=controller();c.arm();c.observe(-20.0,160);repeat(99){assertEquals(AutomaticCaptureControl.Transition.NONE,c.observe(-90.0,160))};c.observe(-20.0,160);repeat(99){assertEquals(AutomaticCaptureControl.Transition.NONE,c.observe(Double.NEGATIVE_INFINITY,160))};assertEquals(AutomaticCaptureControl.Transition.PAUSE,c.observe(-90.0,160));assertEquals(AutomaticCaptureControl.State.AUTO_PAUSED,c.state);assertEquals(AutomaticCaptureControl.Transition.RESUME,c.observe(-20.0,160))}
 @Test fun manualPauseCannotBeOverriddenByLoudInput(){val c=controller();c.arm();c.observe(-20.0,160);c.manualPause();assertEquals(AutomaticCaptureControl.Transition.NONE,c.observe(0.0,160));assertEquals(AutomaticCaptureControl.State.MANUAL_PAUSED,c.state);c.manualResume();assertEquals(AutomaticCaptureControl.State.RECORDING,c.state);c.disarm();assertEquals(AutomaticCaptureControl.Transition.NONE,c.observe(0.0,160))}
 @Test fun delayAndRetainedSilenceAreSeparate(){val p=AutomaticCaptureControl.Settings(-90,1,60);assertEquals(1,p.quietSeconds);assertEquals(60,p.retainedSilenceSeconds)}
 @Test fun invalidLevelsAndSettingsRefused(){try{AutomaticCaptureControl.Settings(-91,1,1);fail()}catch(_:IllegalArgumentException){};val c=controller();try{c.observe(Double.NaN,160);fail()}catch(_:IllegalArgumentException){}}
}
