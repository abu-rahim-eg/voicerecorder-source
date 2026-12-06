package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CancellationException

class ModelArtifactsTest {
    private val data=ByteArray(150000) { (it % 127).toByte() }
    private fun root()=Files.createTempDirectory("model-test").toFile()
    private fun spec()=ModelArtifacts.Spec("fixture.bin",data.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) },
        "https://example.invalid/fixture","test-only","original synthetic fixture")
    @Test fun installsVerifiedFileThenSkipsOpenWhenAlreadyValid() {
        val root=root();val store=ModelArtifacts(root);val spec=spec();var opens=0
        assertEquals(ModelArtifacts.Status.MISSING,store.inspect(spec))
        assertTrue(store.install(spec) { opens++;ByteArrayInputStream(data) })
        assertEquals(ModelArtifacts.Status.VALID,store.inspect(spec))
        assertFalse(store.install(spec) { opens++;error("must not redownload") });assertEquals(1,opens)
        assertArrayEquals(data,File(root,spec.filename).readBytes())
    }
    @Test fun corruptDownloadNeverReplacesExistingBytes() {
        val root=root();val store=ModelArtifacts(root);val spec=spec();val file=File(root,spec.filename)
        val before=byteArrayOf(1,2,3);file.writeBytes(before)
        assertEquals(ModelArtifacts.Status.INVALID,store.inspect(spec))
        for (bad in listOf(data.dropLast(1).toByteArray(),data+byteArrayOf(1),data.copyOf().apply { this[0]=99 })) {
            try { store.install(spec) { ByteArrayInputStream(bad) };fail("must reject") }
            catch (_:IllegalArgumentException) {}
            assertArrayEquals(before,file.readBytes());assertEquals(listOf(spec.filename),root.list()!!.toList())
        }
    }
    @Test fun cancelCleansPendingButPreservesPriorFile() {
        val root=root();val store=ModelArtifacts(root);val spec=spec();val file=File(root,spec.filename)
        file.writeText("prior");var checks=0
        try { store.install(spec,{ ++checks > 1 }) { ByteArrayInputStream(data) };fail("must cancel") }
        catch (_:CancellationException) {}
        assertEquals("prior",file.readText());assertEquals(listOf(spec.filename),root.list()!!.toList())
    }
    @Test fun pathAndMetadataMustBeExplicitAndValid() {
        val s=spec()
        for (name in listOf("../outside","/outside","a\\b","..","")) {
            try { s.copy(filename=name);fail("must reject path") } catch (_:IllegalArgumentException) {}
        }
        for (invalid in listOf<() -> Unit>({ s.copy(bytes=0) },{ s.copy(sha256="bad") },
            { s.copy(revision="") },{ s.copy(license="") },{ s.copy(sourceUrl="http://example.invalid") })) {
            try { invalid();fail("must reject metadata") } catch (_:IllegalArgumentException) {}
        }
    }
    @Test fun symlinkCannotRedirectModelInstallation() {
        val root=root();val outside=File(root.parentFile,root.name+"-outside").apply { writeText("keep") }
        try {
            Files.createSymbolicLink(File(root,spec().filename).toPath(),outside.toPath())
            try { ModelArtifacts(root).install(spec()) { ByteArrayInputStream(data) };fail("must reject") }
            catch (_:IllegalArgumentException) {}
            assertEquals("keep",outside.readText())
        } finally { outside.delete() }
    }
    @Test fun misleadingSourceUrlShapesCannotCountAsPinnedOrigin() {
        for (url in listOf("https://", "https://user:password@example.invalid/model", "https:///path",
            "https://example.invalid/model#other", "https://bad host/model", "http://example.invalid/model")) {
            try { spec().copy(sourceUrl=url);fail("must reject invalid source") }
            catch (_:IllegalArgumentException) {}
        }
        assertEquals("https://example.invalid/model?revision=abc",spec().copy(sourceUrl="https://example.invalid/model?revision=abc").sourceUrl)
    }
}
