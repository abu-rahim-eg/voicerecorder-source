package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RecordingNamesTest {
    @Test fun rejectsPathInjectionAndControlCharactersWithoutAlteringOriginal() {
        val root=Files.createTempDirectory("names-test").toFile();val original=File(root,"input.wav").apply { writeText("keep") }
        for (name in listOf("", " ",".","..","../other","a/b","a\\b","a\nb","a\u0000b")) {
            assertNull(RecordingNames.renamedFile(original,name));assertEquals("keep",original.readText())
        }
    }
    @Test fun preservesUserUnicodeAndOriginalExtensionCase() {
        val root=Files.createTempDirectory("names-test").toFile();val original=File(root,"input.WAV")
        val name="\u062a\u0633\u062c\u064a\u0644 1"
        val target=RecordingNames.renamedFile(original," $name ")!!
        assertEquals("$name.WAV",target.name);assertEquals(root.canonicalFile,target.canonicalFile.parentFile)
    }
    @Test fun symlinkCannotRedirectRenameOutOfParent() {
        val root=Files.createTempDirectory("names-test").toFile();val original=File(root,"input.wav")
        val outside=File(root.parentFile,root.name+"outside.wav")
        Files.createSymbolicLink(File(root,"redirect.wav").toPath(),outside.toPath())
        assertNull(RecordingNames.renamedFile(original,"redirect"))
    }
    @Test fun reservedTemporaryPrefixCannotHideRenamedRecording() {
        val root=Files.createTempDirectory("names-reserved").toFile()
        try {
            val original=File(root,"input.wav").apply{writeText("keep")}
            for(name in listOf("temp_recording"," temp_hidden ","temp_"))assertNull(RecordingNames.renamedFile(original,name))
            assertEquals("keep",original.readText())
            assertEquals("temporary recording.wav",RecordingNames.renamedFile(original,"temporary recording")!!.name)
        } finally {root.deleteRecursively()}
    }

}
