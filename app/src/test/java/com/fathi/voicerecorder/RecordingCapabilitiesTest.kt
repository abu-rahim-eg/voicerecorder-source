package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
class RecordingCapabilitiesTest{
 @Test fun providerMutationsAndImplicitCopiesRemainUnavailable(){for(location in listOf(RecordingCapabilities.Location.PRIMARY_URI,RecordingCapabilities.Location.LINKED_URI))for(op in listOf(RecordingCapabilities.Operation.EDIT_IN_PLACE,RecordingCapabilities.Operation.CONTINUE,RecordingCapabilities.Operation.RENAME,RecordingCapabilities.Operation.DELETE,RecordingCapabilities.Operation.EXPLICIT_EDIT_COPY)){val d=RecordingCapabilities.decide(location,op);assertFalse(d.allowed);assertTrue(d.reason.isNotBlank())}}
 @Test fun primaryReadOnlyRoutesAreSupportedNotAutomatic(){for(op in listOf(RecordingCapabilities.Operation.OPEN,RecordingCapabilities.Operation.SHARE,RecordingCapabilities.Operation.VERIFY))assertTrue(RecordingCapabilities.decide(RecordingCapabilities.Location.PRIMARY_URI,op).allowed)}
 @Test fun localSupportStillRequiresExistingValidation(){for(op in RecordingCapabilities.Operation.values()){val d=RecordingCapabilities.decide(RecordingCapabilities.Location.LOCAL_FILE,op);assertTrue(d.allowed);assertTrue(d.reason.contains("validation"))}}
}
