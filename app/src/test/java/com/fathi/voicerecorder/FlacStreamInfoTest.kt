package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
class FlacStreamInfoTest {
 private fun fixture(name:String)=requireNotNull(javaClass.getResourceAsStream("/flac-timeline/$name")).use{it.readBytes()}
 @Test fun independentHostMonoFixtureMatchesExactCountAndMd5(){val info=FlacStreamInfo.read(fixture("16000-1-257.flac").inputStream());assertEquals(16000,info.rate);assertEquals(1,info.channels);assertEquals(16,info.bits);assertEquals(257L,info.declaredFrames);assertEquals("f5734cbec05b389405824e3227f7d856",info.pcmMd5)}
 @Test fun stereoOddLengthFixtureRetainsExactFrames(){val bytes=fixture("48000-2-5003.flac");val stream=bytes.inputStream();val info=FlacStreamInfo.read(stream);assertEquals(48000,info.rate);assertEquals(2,info.channels);assertEquals(5003L,info.declaredFrames);assertEquals("d550a581ed2be2fac4d9844cb2be0e7d",info.pcmMd5);assertEquals(bytes.size-info.metadataBytes,stream.available());assertTrue(stream.available()>0)}
 @Test fun truncationAndInvalidMarkerFail(){val b=fixture("16000-1-257.flac");for(n in listOf(0,4,8,41))try{FlacStreamInfo.read(b.copyOf(n).inputStream());fail()}catch(_:Exception){};b[0]=0;try{FlacStreamInfo.read(b.inputStream());fail()}catch(_:IllegalArgumentException){}}
 @Test fun oversizedMetadataFailsBeforeAllocation(){val bytes=byteArrayOf(102,76,97,67,0,127,-1,-1);try{FlacStreamInfo.read(bytes.inputStream());fail()}catch(_:IllegalArgumentException){}}
 @Test fun declaredZeroIsUnknownNotAnExactTimelineCertificate(){val b=fixture("16000-1-257.flac");b[21]=(b[21].toInt() and 240).toByte();for(i in 22..25)b[i]=0;assertEquals(0L,FlacStreamInfo.read(b.inputStream()).declaredFrames)}
}
