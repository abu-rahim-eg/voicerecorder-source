package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class FlacMalformedMetadataTest {
    private fun streamInfo() = requireNotNull(javaClass.getResourceAsStream("/flac-timeline/16000-1-257.flac")).use { it.readBytes().copyOfRange(8, 42) }
    private fun block(type: Int, last: Boolean, payload: ByteArray) = byteArrayOf(
        (type or if (last) 128 else 0).toByte(), (payload.size shr 16).toByte(),
        (payload.size shr 8).toByte(), payload.size.toByte()) + payload
    private fun stream(vararg blocks: ByteArray) = ByteArrayOutputStream().apply {
        write(byteArrayOf(102, 76, 97, 67)); blocks.forEach { write(it) }
    }.toByteArray()
    private fun refused(bytes: ByteArray) {
        try { FlacStreamInfo.read(bytes.inputStream()) } catch (_: IllegalArgumentException) { return } catch (_: java.io.EOFException) { return }
        fail("Expected malformed metadata refusal")
    }
    @Test fun firstBlockMustBeStreamInfo() {
        for (type in listOf(1, 2, 3, 4, 6, 127)) refused(stream(block(type, true, streamInfo())))
    }
    @Test fun streamInfoLengthMustBeExactly34() {
        for (size in listOf(0, 1, 33, 35, 4096)) refused(stream(block(0, true, ByteArray(size))))
    }
    @Test fun duplicateStreamInfoAndInvalidTypeAreRefused() {
        for (type in listOf(0, 127)) refused(stream(block(0, false, streamInfo()), block(type, true, streamInfo())))
    }
    @Test fun zeroRateAndOutOfRangeBitsAreRefused() {
        val zeroRate = streamInfo(); zeroRate[10] = 0; zeroRate[11] = 0; zeroRate[12] = (zeroRate[12].toInt() and 15).toByte()
        refused(stream(block(0, true, zeroRate)))
        val lowBits = streamInfo(); lowBits[12] = (lowBits[12].toInt() and 254).toByte(); lowBits[13] = (lowBits[13].toInt() and 15).toByte()
        refused(stream(block(0, true, lowBits)))
    }
    @Test fun everyTruncatedMetadataPrefixFails() {
        val bytes = stream(block(0, false, streamInfo()), block(1, false, ByteArray(5001)), block(4, true, ByteArray(23)))
        for (length in bytes.indices) refused(bytes.copyOf(length))
        assertEquals(bytes.size, FlacStreamInfo.read(bytes.inputStream()).metadataBytes)
    }
    @Test fun cumulativeMetadataLimitIncludesMarkerAndHeaders() {
        val remaining = 1024 * 1024 - 46
        val accepted = stream(block(0, false, streamInfo()), block(1, true, ByteArray(remaining)))
        assertEquals(1024 * 1024, FlacStreamInfo.read(accepted.inputStream()).metadataBytes)
        refused(stream(block(0, false, streamInfo()), block(1, true, ByteArray(remaining + 1))))
        refused(stream(block(0, false, streamInfo()), block(1, false, ByteArray(remaining))))
    }
    @Test fun chunkedInputSkipsBlocksAndStopsBeforeAudio() {
        val metadata = stream(block(0, false, streamInfo()), block(1, false, ByteArray(9001)), block(2, true, ByteArray(0)))
        val bytes = metadata + byteArrayOf(11, 22, 33)
        val input = object : ByteArrayInputStream(bytes) {
            var closed = false
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(3, len))
            override fun close() { closed = true; super.close() }
        }
        assertEquals(metadata.size, FlacStreamInfo.read(input).metadataBytes)
        assertFalse(input.closed); assertEquals(11, input.read()); assertEquals(2, input.available())
    }
    @Test fun failingReadDoesNotCloseCallerOwnedStream() {
        val input = object : ByteArrayInputStream(byteArrayOf(102, 76, 97, 67)) {
            var closed = false
            override fun close() { closed = true; super.close() }
        }
        try { FlacStreamInfo.read(input); fail() } catch (_: java.io.EOFException) { }
        assertFalse(input.closed)
    }
}
