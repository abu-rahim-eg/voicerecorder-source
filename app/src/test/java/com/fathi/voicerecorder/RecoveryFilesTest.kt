package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RecoveryFilesTest {
    @Test fun repeatedRecoveryKeepsEveryOriginalAndUsesVisibleUniqueNames() {
        val root=Files.createTempDirectory("recovery-test").toFile()
        val original=File(root,"original.wav").apply { writeText("original") }
        val existing=File(root,"recovered_same.wav").apply { writeText("older") }
        val first=File(root,"temp_same.wav").apply { writeText("first") }
        val a=RecoveryFiles.preserve(first)
        val second=File(root,"temp_same.wav").apply { writeText("second") }
        val b=RecoveryFiles.preserve(second)
        assertNotEquals(a,b);assertTrue(a.name.startsWith("recovered_"));assertTrue(b.name.startsWith("recovered_"))
        assertEquals("first",a.readText());assertEquals("second",b.readText())
        assertEquals("older",existing.readText());assertEquals("original",original.readText())
        assertFalse(first.exists());assertFalse(second.exists())
    }
    @Test fun encodedTemporaryIdsAreNotExposedInRecoveredName() {
        val root=Files.createTempDirectory("recovery-name").toFile()
        val temporary=File(root,"temp_encoded_74ac8a2c-a2b8-4bb3-a88f-123456789abc.wav").apply { writeText("audio") }
        val recovered=RecoveryFiles.preserve(temporary)
        assertTrue(recovered.name.matches(Regex("recovered_recording_[0-9-]+_[0-9-]+(?:_[0-9]+)?[.]wav")))
        assertFalse(recovered.name.contains("encoded"));assertFalse(recovered.name.contains("74ac8"))
        assertEquals("audio",recovered.readText())
    }
    @Test fun symlinkInputIsNotMovedOrFollowed() {
        val root=Files.createTempDirectory("recovery-test").toFile()
        val original=File(root,"original.wav").apply { writeText("keep") }
        val link=File(root,"temp_link.wav");Files.createSymbolicLink(link.toPath(),original.toPath())
        try { RecoveryFiles.preserve(link);fail("must reject") } catch (_:IllegalArgumentException) {}
        assertEquals("keep",original.readText());assertTrue(Files.isSymbolicLink(link.toPath()))
    }
}
