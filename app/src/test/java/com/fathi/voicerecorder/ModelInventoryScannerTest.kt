package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException

class ModelInventoryScannerTest {
    private val pin get() = ModelStoragePolicy.installed.first { it.name == InstalledModelCatalog.gtcrn.asset }
    private fun bytes() = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }.resolve(pin.name).readBytes()
    private fun candidate(open: () -> java.io.InputStream?) = ModelInventoryScanner.Candidate(pin, "explicit-test-location", true, open)
    @Test fun verifiedPinnedBytesCloseOwnedStream() {
        var closed = false
        val stream = object : ByteArrayInputStream(bytes()) { override fun close() { closed = true; super.close() } }
        assertEquals(ModelPlacementInventory.Status.VERIFIED, ModelInventoryScanner.scan(listOf(candidate { stream })).single().status)
        assertTrue(closed)
    }
    @Test fun missingAndUnavailableStayDistinct() {
        assertEquals(ModelPlacementInventory.Status.MISSING, ModelInventoryScanner.scan(listOf(candidate { null })).single().status)
        for (failure in listOf(IOException("unavailable"), SecurityException("denied"))) {
            assertEquals(ModelPlacementInventory.Status.UNAVAILABLE, ModelInventoryScanner.scan(listOf(candidate { throw failure })).single().status)
        }
    }
    @Test fun shortCorruptAndExcessBytesFailWithoutFallback() {
        val original = bytes()
        for (data in listOf(original.copyOf(original.size - 1), original + byteArrayOf(0), original.copyOf().also { it[23] = (it[23].toInt() xor 1).toByte() })) {
            var opens = 0
            assertEquals(ModelPlacementInventory.Status.CORRUPT, ModelInventoryScanner.scan(listOf(candidate { opens++; data.inputStream() })).single().status)
            assertEquals(1, opens)
        }
    }
    @Test fun cancellationClosesStreamAndReturnsNoPartialReport() {
        var reads = 0; var closed = false
        val stream = object : ByteArrayInputStream(bytes()) {
            override fun read(b: ByteArray, off: Int, len: Int): Int { reads++; return super.read(b, off, len) }
            override fun close() { closed = true; super.close() }
        }
        try { ModelInventoryScanner.scan(listOf(candidate { stream })) { reads > 0 }; fail() } catch (_: CancellationException) { }
        assertTrue(closed)
    }
    @Test fun closeFailureMeansUnavailableNotVerified() {
        val stream = object : ByteArrayInputStream(bytes()) { override fun close() { throw IOException("close failed") } }
        assertEquals(ModelPlacementInventory.Status.UNAVAILABLE, ModelInventoryScanner.scan(listOf(candidate { stream })).single().status)
    }
    @Test fun zeroProgressReadsStillAdvanceAndVerify() {
        val stream = object : ByteArrayInputStream(bytes()) { override fun read(b: ByteArray, off: Int, len: Int) = 0 }
        assertEquals(ModelPlacementInventory.Status.VERIFIED, ModelInventoryScanner.scan(listOf(candidate { stream })).single().status)
    }
    @Test fun oversizedSourceReadIsBoundedAtPinPlusOne() {
        var read = 0
        val stream = object : java.io.InputStream() {
            override fun read(): Int { read++; return 0 }
            override fun read(b: ByteArray, off: Int, len: Int): Int { read += len; b.fill(0, off, off + len); return len }
        }
        assertEquals(ModelPlacementInventory.Status.CORRUPT, ModelInventoryScanner.scan(listOf(candidate { stream })).single().status)
        assertEquals(pin.bytes + 1, read)
    }
    @Test fun duplicateAndUnknownPinsFailBeforeOpening() {
        var opens = 0; val c = candidate { opens++; null }
        for (items in listOf(listOf(c, c), listOf(c.copy(artifact = pin.copy(sha = "0".repeat(64)))))) {
            try { ModelInventoryScanner.scan(items); fail() } catch (_: IllegalArgumentException) { }
        }
        assertEquals(0, opens)
    }
    @Test fun readFailureClosesStreamAndReturnsUnavailable() {
        var closed=false
        val stream=object:java.io.InputStream(){
            override fun read():Int=throw IOException("read failed")
            override fun close(){closed=true}
        }
        assertEquals(ModelPlacementInventory.Status.UNAVAILABLE,ModelInventoryScanner.scan(listOf(candidate{stream})).single().status)
        assertTrue(closed)
    }
    @Test fun cancelledBeforeScanDoesNotOpenAnyCandidate() {
        var opens=0
        try{ModelInventoryScanner.scan(listOf(candidate{opens++;null})){true};fail()}catch(_:CancellationException){}
        assertEquals(0,opens)
    }
    @Test fun openerCancellationIsNeverUnavailable() {
        try{ModelInventoryScanner.scan(listOf(candidate{throw CancellationException("stop")}));fail()}catch(_:CancellationException){}
    }
    @Test fun closeFailureDoesNotReplacePrimaryCancellation() {
        var reads=0
        val stream=object:ByteArrayInputStream(bytes()){
            override fun read(b:ByteArray,off:Int,len:Int):Int{reads++;return super.read(b,off,len)}
            override fun close(){throw IOException("close failed")}
        }
        try{ModelInventoryScanner.scan(listOf(candidate{stream})){reads>0};fail()}catch(e:CancellationException){assertEquals(1,e.suppressed.size);assertTrue(e.suppressed.single() is IOException)}
    }
}
