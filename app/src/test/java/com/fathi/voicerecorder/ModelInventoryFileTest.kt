package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class ModelInventoryFileTest {
    private val name get() = InstalledModelCatalog.gtcrn.asset
    private fun withRoot(block: (File) -> Unit) {
        val root = Files.createTempDirectory("inventory-file").toFile()
        try { block(root) } finally { root.deleteRecursively() }
    }
    private fun refused(block: () -> Unit) { try { block(); fail() } catch (_: IOException) { } }
    @Test fun missingPathDoesNotCreateDirectories() = withRoot { root ->
        assertNull(ModelInventoryFile.open(root, name)); assertTrue(root.listFiles()!!.isEmpty())
    }
    @Test fun explicitFileReadLeavesBytesUnchanged() = withRoot { root ->
        val folder = File(root, "النمازج").apply { mkdir() }; val file = File(folder, name).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertArrayEquals(byteArrayOf(1, 2, 3), ModelInventoryFile.open(root, name)!!.use { it.readBytes() })
        assertArrayEquals(byteArrayOf(1, 2, 3), file.readBytes())
    }
    @Test fun directoryAtModelPathIsUnavailable() = withRoot { root ->
        File(File(root, "النمازج").apply { mkdir() }, name).mkdir()
        refused { ModelInventoryFile.open(root, name) }
    }
    @Test fun targetAndParentSymlinksAreRefused() = withRoot { root ->
        val outside = File(root, "outside").apply { mkdir() }; val data = File(outside, name).apply { writeText("unchanged") }
        val folder = File(root, "النمازج").apply { mkdir() }; val link = File(folder, name)
        Files.createSymbolicLink(link.toPath(), data.toPath()); refused { ModelInventoryFile.open(root, name) }
        Files.delete(link.toPath()); folder.delete(); Files.createSymbolicLink(folder.toPath(), outside.toPath())
        refused { ModelInventoryFile.open(root, name) }; Files.delete(folder.toPath())
        assertEquals("unchanged", data.readText())
    }
    @Test fun unknownArtifactIsRejectedBeforePathUse() = withRoot { root ->
        try { ModelInventoryFile.open(root, "../unknown.onnx"); fail() } catch (_: IllegalArgumentException) { }
        assertTrue(root.listFiles()!!.isEmpty())
    }
}
