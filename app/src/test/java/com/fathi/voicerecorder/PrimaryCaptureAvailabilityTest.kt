package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
class PrimaryCaptureAvailabilityTest{
 private fun entry()=PrimaryCaptureRegistry.Entry(UUID.randomUUID().toString(),"content://p/new","اسم.wav",100,"a".repeat(64),1,"/private/new.wav")
 @Test fun exactMetadataAcceptedWithoutClaimingHash(){val e=entry();PrimaryCaptureAvailability.validate(e,PrimaryCaptureAvailability.Metadata(e.name,e.bytes))}
 @Test fun changedUnknownOrMissingMetadataRefused(){val e=entry();for(m in listOf(PrimaryCaptureAvailability.Metadata("other.wav",100),PrimaryCaptureAvailability.Metadata(e.name,99),PrimaryCaptureAvailability.Metadata(null,100),PrimaryCaptureAvailability.Metadata(e.name,null))){try{PrimaryCaptureAvailability.validate(e,m);fail()}catch(_:IllegalStateException){}}}
}
