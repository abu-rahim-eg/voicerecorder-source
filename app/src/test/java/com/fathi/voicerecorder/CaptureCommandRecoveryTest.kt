package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test

class CaptureCommandRecoveryTest {
 @Test fun failedCommandDoesNotStopExistingWorkerForeground(){var reported=false;var left=false;CaptureCommandRecovery.handle(true,{reported=true},{left=true});assertTrue(reported);assertFalse(left)}
 @Test fun idleCommandFailureReleasesForeground(){var reported=false;var left=false;CaptureCommandRecovery.handle(false,{reported=true},{left=true});assertTrue(reported);assertTrue(left)}
 @Test fun failedDiagnosticStillReleasesIdleForeground(){var left=false;try{CaptureCommandRecovery.handle(false,{error("log failed")},{left=true});fail()}catch(_:IllegalStateException){};assertTrue(left)}
 @Test fun failedDiagnosticCannotStopActiveForeground(){var left=false;try{CaptureCommandRecovery.handle(true,{error("log failed")},{left=true});fail()}catch(_:IllegalStateException){};assertFalse(left)}
}
