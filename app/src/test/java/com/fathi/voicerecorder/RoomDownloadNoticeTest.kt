package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class RoomDownloadNoticeTest{
 @Test fun firstUseAndOldAcknowledgementsRequireNotice(){assertFalse(RoomDownloadNotice.accepted(null));assertFalse(RoomDownloadNotice.accepted(""));assertFalse(RoomDownloadNotice.accepted("room-personal-comparison-v0"));assertFalse(RoomDownloadNotice.accepted(RoomDownloadNotice.key()+"changed"))}
 @Test fun acknowledgementIsPinnedToExactSourceModelAndNotice(){val key=RoomDownloadNotice.key();assertTrue(RoomDownloadNotice.accepted(key));assertTrue(key.contains(RoomModel.SHA));assertTrue(key.contains(RoomModel.URL));assertTrue(key.contains(RoomDownloadNotice.REVISION))}
 @Test fun purposeDoesNotClaimLicenceExemptionOrDistributionClearance(){assertTrue(RoomDownloadNotice.PURPOSE.contains("personal"));assertTrue(RoomDownloadNotice.PURPOSE.contains("not doing this for commerce or distribution"));assertTrue(RoomDownloadNotice.WARNING.contains("not a licence exemption"));assertTrue(RoomDownloadNotice.WARNING.contains("have not been cleared"))}
}
