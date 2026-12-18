package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Bounded RIFF parsing and streaming replacement. Never deletes the original first. */
object WavIO {
    data class Info(val sampleRate: Int, val channels: Int, val bits: Int,
                    val encoding: Int, val dataOffset: Long, val dataSize: Long) {
        val frameSize: Int get() = channels * bits / 8
    }
    private interface ReadAccess {
        fun length():Long
        val filePointer:Long
        fun seek(position:Long)
        fun readUnsignedByte():Int
        fun readFully(bytes:ByteArray)
    }
    private fun u16(r: ReadAccess): Int = r.readUnsignedByte() or (r.readUnsignedByte() shl 8)
    private fun u32(r: ReadAccess): Long = u16(r).toLong() or (u16(r).toLong() shl 16)
    private fun tag(r: ReadAccess): String = ByteArray(4).also { r.readFully(it) }.toString(Charsets.US_ASCII)
    private fun le16(r: RandomAccessFile, n: Int) { r.write(n); r.write(n ushr 8) }
    private fun le32(r: RandomAccessFile, n: Long) { le16(r, n.toInt()); le16(r, (n ushr 16).toInt()) }

    fun read(file: File): Info = RandomAccessFile(file, "r").use { input ->
        parse(object:ReadAccess {
            override fun length()=input.length()
            override val filePointer get()=input.filePointer
            override fun seek(position:Long) {input.seek(position)}
            override fun readUnsignedByte()=input.readUnsignedByte()
            override fun readFully(bytes:ByteArray) {input.readFully(bytes)}
        })
    }
    /** Reads a provider-owned seekable channel directly. Caller retains ownership and position. */
    fun read(channel:java.nio.channels.SeekableByteChannel):Info {
        val position=channel.position()
        var primary:Throwable?=null
        try {
            channel.position(0)
            return parse(object:ReadAccess {
                override fun length()=channel.size()
                override val filePointer get()=channel.position()
                override fun seek(position:Long) {channel.position(position)}
                override fun readUnsignedByte():Int {val one=ByteArray(1);readFully(one);return one[0].toInt() and 255}
                override fun readFully(bytes:ByteArray) {
                    val buffer=java.nio.ByteBuffer.wrap(bytes);var empty=0
                    while(buffer.hasRemaining()) {
                        val count=channel.read(buffer)
                        if(count<0)throw java.io.EOFException("Truncated WAV document")
                        if(count==0)check(++empty<=16) {"WAV document made no progress"} else empty=0
                    }
                }
            })
        } catch(t:Throwable) {primary=t;throw t}
        finally {
            val failure=primary
            if(failure!=null)ResourceCleanup.afterFailure(failure,{channel.position(position)})
            else channel.position(position)
        }
    }
    private fun parse(r:ReadAccess):Info {
        require(r.length() >= 44 && tag(r) == "RIFF") { "Not a RIFF WAV file" }
        val end = u32(r) + 8
        require(end <= r.length() && end >= 44 && tag(r) == "WAVE") { "Invalid RIFF size/type" }
        var rate = 0; var channels = 0; var bits = 0; var encoding = 0
        var offset = -1L; var size = 0L; var foundFmt = false
        while (r.filePointer + 8 <= end) {
            val name = tag(r); val length = u32(r); val start = r.filePointer
            require(length <= end - start) { "Truncated WAV chunk" }
            when (name) {
                "fmt " -> {
                    require(!foundFmt && length >= 16) { "Invalid fmt chunk" }
                    foundFmt = true
                    encoding = u16(r); channels = u16(r); rate = u32(r).toInt()
                    val byteRate = u32(r); val align = u16(r); bits = u16(r)
                    if (encoding == 0xFFFE) {
                        // WAVE_FORMAT_EXTENSIBLE, what most recorders write for 24-bit and float: the real format is
                        // the first two bytes of the sub-format GUID, and the rest of the extension is not needed here.
                        require(length >= 40) { "Invalid extensible fmt chunk" }
                        u16(r); u16(r); u32(r)
                        encoding = u16(r)
                        r.readFully(ByteArray(14))
                    }
                    require(channels in 1..2 && rate in 8000..192000 &&
                        ((encoding == 1 && bits in listOf(16, 24)) || (encoding == 3 && bits == 32))) {
                        "Unsupported WAV encoding"
                    }
                    require(align == channels * bits / 8 && byteRate == rate.toLong() * align) { "Invalid WAV alignment" }
                }
                "data" -> { require(offset < 0) { "Multiple data chunks unsupported" }; offset = start; size = length }
            }
            val next = start + length + (length and 1)
            // Older recorder versions omitted terminal padding for an odd-sized data chunk.
            require(next <= end || (start + length == end && name == "data")) { "Missing chunk padding" }
            r.seek(minOf(next, end))
        }
        require(r.filePointer == end) { "Incomplete trailing WAV chunk" }
        require(foundFmt && offset >= 0 && size % (channels * bits / 8) == 0L) { "Missing/unaligned WAV data" }
        return Info(rate, channels, bits, encoding, offset, size)
    }

    fun header(r: RandomAccessFile, length: Long, rate: Int, channels: Int, bits: Int) {
        require(rate in 8000..192000 && channels in 1..2 && bits in listOf(16, 24, 32)) {
            "Unsupported WAV output format"
        }
        require(length >= 0 && length % (channels * bits / 8) == 0L) { "Unaligned WAV output data" }
        val pad = length and 1
        require(length in 0..(0xffffffffL - 36 - pad)) { "WAV reached the RIFF size limit" }
        r.seek(0); r.writeBytes("RIFF"); le32(r, 36 + length + pad); r.writeBytes("WAVEfmt ")
        le32(r, 16); le16(r, if (bits == 32) 3 else 1); le16(r, channels)
        le32(r, rate.toLong()); le32(r, rate.toLong() * channels * bits / 8)
        le16(r, channels * bits / 8); le16(r, bits); r.writeBytes("data"); le32(r, length)
    }

    fun merge(existing: File, addition: File, before: Boolean, expectedOriginalHash: String? = null, cancelled: ()->Boolean = {false}) {
        fun checkCancel(){if(cancelled())throw java.util.concurrent.CancellationException("WAV merge cancelled")}
        checkCancel()
        require(existing.canonicalFile != addition.canonicalFile) { "Cannot merge a recording into itself" }
        val a = read(existing); val b = read(addition)
        require(a.copy(dataOffset = 0, dataSize = 0) == b.copy(dataOffset = 0, dataSize = 0)) { "WAV formats differ" }
        require(b.dataSize > 0) { "No audio to append" }
        val mergedLength = a.dataSize + b.dataSize
        require(mergedLength <= 0xffffffffL - 36 - (mergedLength and 1)) {
            "Merged WAV would exceed the RIFF size limit"
        }
        val originalSnapshot=VerifiedWavSource.capture(existing,cancelled)
        val additionSnapshot=VerifiedWavSource.capture(addition,cancelled)
        check(originalSnapshot.info==a && additionSnapshot.info==b) { "WAV format changed before merge" }
        val originalIdentity = originalSnapshot.identity
        require(expectedOriginalHash == null || originalIdentity.sha256 == expectedOriginalHash) {
            "Original recording changed since continuation started"
        }
        val additionIdentity = additionSnapshot.identity
        val output = File.createTempFile("temp_merge_", ".wav", existing.parentFile)
        try {
            RandomAccessFile(output, "rw").use { out ->
                out.write(ByteArray(44))
                val sources = if (before) listOf(addition to b, existing to a) else listOf(existing to a, addition to b)
                val buffer = ByteArray(64 * 1024)
                for ((file, info) in sources) RandomAccessFile(file, "r").use { input ->
                    input.seek(info.dataOffset); var remaining = info.dataSize
                    while (remaining > 0) {
                        checkCancel()
                        val count = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                        check(count > 0) { "Unexpected end of audio data" }
                        out.write(buffer, 0, count); remaining -= count
                    }
                }
                if ((mergedLength and 1) != 0L) out.write(0)
                header(out, mergedLength, a.sampleRate, a.channels, a.bits)
                out.fd.sync()
            }
            read(output)
            check(DraftJournal.identity(existing,cancelled) == originalIdentity) {
                "Original recording changed while preparing the merge"
            }
            check(DraftJournal.identity(addition,cancelled) == additionIdentity) {
                "Additional recording changed while preparing the merge"
            }
            checkCancel()
            // Same-directory atomic rename. If unsupported, fail safely with original intact.
            Files.move(output.toPath(), existing.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { output.delete() }
    }
}
