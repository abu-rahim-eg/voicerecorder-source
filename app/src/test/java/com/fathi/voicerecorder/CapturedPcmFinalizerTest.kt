package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

class CapturedPcmFinalizerTest {
    private fun fixture(): Pair<File,File> {
        val root=Files.createTempDirectory("captured-pcm").toFile();val pcm=File(root,"temp_encoded.wav")
        RandomAccessFile(pcm,"rw").use { out ->out.write(ByteArray(44));out.write(byteArrayOf(1,2,3,4));WavIO.header(out,4,44100,1,16) }
        return pcm to File(root,"saved.flac")
    }
    @Test fun successDeletesPcmOnlyAfterExporterPublished() {
        val (pcm,out)=fixture()
        val r=CapturedPcmFinalizer.finish(pcm,out,true,{false}) { assertTrue(pcm.exists());assertFalse(out.exists());out.writeText("published") }
        assertTrue(r is CapturedPcmFinalizer.Result.Saved);assertFalse(pcm.exists());assertEquals("published",out.readText())
    }
    @Test fun codecFailureRetainsExactPcmUnderVisibleName() {
        val (pcm,out)=fixture();val before=pcm.readBytes()
        val r=CapturedPcmFinalizer.finish(pcm,out,true,{false}) { error("codec failure") } as CapturedPcmFinalizer.Result.Retained
        assertTrue(r.pcm.name.startsWith("recovered_"));assertArrayEquals(before,r.pcm.readBytes());assertFalse(out.exists())
    }
    @Test fun missingOrEmptyEncoderOutputCannotDeletePcm() {
        for(empty in listOf(false,true)) {
            val (pcm,out)=fixture();val before=pcm.readBytes()
            val r=CapturedPcmFinalizer.finish(pcm,out,true,{false}) { if(empty) out.writeBytes(byteArrayOf()) } as CapturedPcmFinalizer.Result.Retained
            assertArrayEquals(before,r.pcm.readBytes())
        }
    }
    @Test fun failedCaptureDoesNotRunEncoder() {
        val (pcm,out)=fixture();var ran=false
        val r=CapturedPcmFinalizer.finish(pcm,out,false,{false}) { ran=true }
        assertFalse(ran);assertTrue(r is CapturedPcmFinalizer.Result.Retained);assertFalse(out.exists())
    }
    @Test fun occupiedOutputIsNeverEncodedOverOrDeleted() {
        val (pcm,out)=fixture();out.writeText("older");var ran=false
        val r=CapturedPcmFinalizer.finish(pcm,out,true,{false}) { ran=true }
        assertFalse(ran);assertTrue(r is CapturedPcmFinalizer.Result.Retained);assertEquals("older",out.readText())
    }
    @Test fun explicitDiscardDeletesOnlyCurrentPcm() {
        val (pcm,out)=fixture();out.writeText("older");var ran=false
        val r=CapturedPcmFinalizer.finish(pcm,out,true,{true}) { ran=true }
        assertTrue(r is CapturedPcmFinalizer.Result.Discarded);assertFalse(ran);assertFalse(pcm.exists());assertEquals("older",out.readText())
    }
    @Test fun interruptedEncoderWithoutDiscardPreservesPcm() {
        val (pcm,out)=fixture();val before=pcm.readBytes()
        val r=CapturedPcmFinalizer.finish(pcm,out,true,{false}) { throw CancellationException("service interrupted") } as CapturedPcmFinalizer.Result.Retained
        assertArrayEquals(before,r.pcm.readBytes());assertFalse(out.exists())
    }
    @Test fun lateDiscardAfterSuccessfulPublicationKeepsEncodedOutput() {
        val(pcm,out)=fixture();var discard=false
        val result=CapturedPcmFinalizer.finish(pcm,out,true,{discard}){out.writeText("published");discard=true}
        assertTrue(result is CapturedPcmFinalizer.Result.Saved);assertEquals("published",out.readText());assertFalse(pcm.exists())
    }
    @Test fun discardDuringFailedEncodingNeverDeletesOccupiedOutput() {
        val(pcm,out)=fixture();var discard=false
        val result=CapturedPcmFinalizer.finish(pcm,out,true,{discard}){out.writeText("concurrent destination");discard=true;throw CancellationException("cancelled")}
        assertTrue(result is CapturedPcmFinalizer.Result.Discarded);assertEquals("concurrent destination",out.readText());assertFalse(pcm.exists())
    }
    @Test fun failedEncoderAfterPublishingPreservesBothEvidenceFiles() {
        val(pcm,out)=fixture();val before=pcm.readBytes()
        val result=CapturedPcmFinalizer.finish(pcm,out,true,{false}){out.writeText("published before error");throw java.io.IOException("late failure")} as CapturedPcmFinalizer.Result.Retained
        assertArrayEquals(before,result.pcm.readBytes());assertEquals("published before error",out.readText())
    }
}
