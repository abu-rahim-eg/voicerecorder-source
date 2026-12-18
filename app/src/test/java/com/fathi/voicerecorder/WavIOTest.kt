package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class WavIOTest {
    private fun folder() = Files.createTempDirectory("wav-tests").toFile()
    private fun wav(dir: File, name: String, data: ByteArray, bits: Int = 16, channels: Int = 1): File {
        val f = File(dir, name)
        RandomAccessFile(f, "rw").use {
            it.write(ByteArray(44)); it.write(data)
            if (data.size % 2 != 0) it.write(0)
            WavIO.header(it, data.size.toLong(), 44100, channels, bits)
        }
        return f
    }
    private fun pcm(f: File): ByteArray {
        val info = WavIO.read(f)
        return RandomAccessFile(f, "r").use { r -> r.seek(info.dataOffset); ByteArray(info.dataSize.toInt()).also { r.readFully(it) } }
    }
    /** WAVE_FORMAT_EXTENSIBLE, which most recorders write for 24-bit and float: the real format is in the GUID. */
    private fun extensible(dir: File, name: String, data: ByteArray, bits: Int, sub: Int): File {
        val f = File(dir, name)
        val pad = data.size and 1
        RandomAccessFile(f, "rw").use { r ->
            fun w16(n: Int) { r.write(n); r.write(n ushr 8) }
            fun w32(n: Long) { w16(n.toInt()); w16((n ushr 16).toInt()) }
            r.setLength(0)
            r.writeBytes("RIFF"); w32((4 + 8 + 40 + 8 + data.size + pad).toLong()); r.writeBytes("WAVE")
            r.writeBytes("fmt "); w32(40)
            w16(0xFFFE); w16(1); w32(44100); w32(44100L * bits / 8); w16(bits / 8); w16(bits)
            w16(22); w16(bits); w32(4)
            w32(sub.toLong()); r.write(byteArrayOf(0, 0, 0x10, 0, 0x80.toByte(), 0, 0, 0xAA.toByte(), 0, 0x38, 0x9B.toByte(), 0x71))
            r.writeBytes("data"); w32(data.size.toLong()); r.write(data); if (pad == 1) r.write(0)
        }
        return f
    }
    @Test fun extensiblePcmAndFloatAreRead() {
        val dir = folder()
        val pcm24 = extensible(dir, "pcm24.wav", ByteArray(6), 24, 1)
        val p = WavIO.read(pcm24)
        assertEquals(1, p.encoding); assertEquals(24, p.bits); assertEquals(44100, p.sampleRate); assertEquals(6L, p.dataSize)
        val float32 = extensible(dir, "float32.wav", ByteArray(8), 32, 3)
        val q = WavIO.read(float32)
        assertEquals(3, q.encoding); assertEquals(32, q.bits); assertEquals(8L, q.dataSize)
    }
    @Test fun validPcmAndFloat() {
        val dir = folder()
        for (bits in listOf(16,24,32)) {
            val f = wav(dir, "$bits.wav", ByteArray(bits / 8 * 2), bits)
            val info = WavIO.read(f)
            assertEquals(bits, info.bits); assertEquals(if (bits==32) 3 else 1, info.encoding)
        }
    }
    @Test fun appendAndPrependPreserveOrder() {
        val d = folder(); val a=wav(d,"a.wav",byteArrayOf(1,2,3,4)); val b=wav(d,"b.wav",byteArrayOf(5,6))
        WavIO.merge(a,b,false); assertArrayEquals(byteArrayOf(1,2,3,4,5,6),pcm(a))
        WavIO.merge(a,b,true); assertArrayEquals(byteArrayOf(5,6,1,2,3,4,5,6),pcm(a))
    }
    @Test fun nonCanonicalChunksAndPadding() {
        val d=folder(); val a=wav(d,"a.wav",byteArrayOf(1,2)); val b=wav(d,"b.wav",byteArrayOf(3,4))
        val old=a.readBytes()
        val extra=byteArrayOf(74,85,78,75,1,0,0,0,99,0)
        a.writeBytes(old.copyOfRange(0,36)+extra+old.copyOfRange(36,old.size))
        RandomAccessFile(a,"rw").use { it.seek(4); it.write(byteArrayOf(48,0,0,0)) }
        assertEquals(54L,WavIO.read(a).dataOffset)
        WavIO.merge(a,b,false); assertArrayEquals(byteArrayOf(1,2,3,4),pcm(a))
    }
    @Test fun invalidInputNeverChangesOriginal() {
        val d=folder(); val a=wav(d,"a.wav",byteArrayOf(1,2)); val b=File(d,"b.wav").also { it.writeText("not WAV") }; val original=a.readBytes()
        try { WavIO.merge(a,b,false); fail("must reject") } catch (_: Exception) {}
        assertArrayEquals(original,a.readBytes())
    }
    @Test fun mismatchedFormatsNeverChangeOriginal() {
        val d=folder();val a=wav(d,"a.wav",byteArrayOf(1,2));val b=wav(d,"b.wav",ByteArray(4),32);val old=a.readBytes()
        try { WavIO.merge(a,b,false); fail("must reject") } catch (_: Exception) {}
        assertArrayEquals(old,a.readBytes())
    }
    @Test fun truncationRejected() {
        val d=folder(); val a=wav(d,"a.wav",ByteArray(4));a.writeBytes(a.readBytes().dropLast(1).toByteArray())
        try { WavIO.read(a); fail("must reject") } catch (_: IllegalArgumentException) {}
    }
    @Test fun odd24BitMergeHasCorrectDataAndPadding() {
        val d=folder();val a=wav(d,"a.wav",byteArrayOf(1,2,3),24);val b=wav(d,"b.wav",byteArrayOf(4,5,6),24)
        assertEquals(48,a.length().toInt());WavIO.merge(a,b,false)
        assertArrayEquals(byteArrayOf(1,2,3,4,5,6),pcm(a));assertEquals(50,a.length().toInt())
    }
    @Test fun emptyAdditionRejected() {
        val d=folder();val a=wav(d,"a.wav",byteArrayOf(1,2));val b=wav(d,"b.wav",byteArrayOf());val old=a.readBytes()
        try { WavIO.merge(a,b,false); fail("must reject") } catch (_: IllegalArgumentException) {}
        assertArrayEquals(old,a.readBytes())
    }
    @Test fun oversizedHeaderRejected() {
        val f=File(folder(),"huge.wav")
        RandomAccessFile(f,"rw").use { try { WavIO.header(it,0xffffffffL,44100,1,16);fail("must reject") } catch (_: IllegalArgumentException) {} }
    }
    @Test fun legacyOddDataWithoutPadAccepted() {
        val d=folder(); val a=wav(d,"a.wav",byteArrayOf(1,2,3),24)
        RandomAccessFile(a,"rw").use { it.setLength(47);it.seek(4);it.write(byteArrayOf(39,0,0,0)) }
        assertArrayEquals(byteArrayOf(1,2,3),pcm(a))
    }
    @Test fun invalidOutputHeaderDoesNotMutateFile() {
        val f=File(folder(),"unchanged.wav");val before=byteArrayOf(1,2,3,4)
        val invalid=listOf(
            listOf(2L,0L,1L,16L), listOf(2L,44100L,0L,16L),
            listOf(2L,44100L,3L,16L), listOf(2L,44100L,1L,8L),
            listOf(1L,44100L,1L,16L), listOf(-2L,44100L,1L,16L))
        for (v in invalid) {
            f.writeBytes(before)
            RandomAccessFile(f,"rw").use { out ->
                try { WavIO.header(out,v[0],v[1].toInt(),v[2].toInt(),v[3].toInt());fail("must reject") }
                catch (_:IllegalArgumentException) {}
            }
            assertArrayEquals(before,f.readBytes())
        }
    }
    @Test fun oversizedMergeRejectedBeforeCopyingOrReplacing() {
        val d=folder();val a=File(d,"large.wav");val b=wav(d,"b.wav",ByteArray(128))
        val dataSize=0xffffffffL-37L
        RandomAccessFile(a,"rw").use { out ->
            WavIO.header(out,dataSize,44100,1,16);out.setLength(44+dataSize)
        }
        val header=ByteArray(44)
        RandomAccessFile(a,"r").use { it.readFully(header) }
        try {
            try { WavIO.merge(a,b,false);fail("must reject before large copy") }
            catch (_:IllegalArgumentException) {}
            assertEquals(44+dataSize,a.length())
            val after=ByteArray(44);RandomAccessFile(a,"r").use { it.readFully(after) }
            assertArrayEquals(header,after)
            assertEquals(setOf("large.wav","b.wav"),d.list()!!.toSet())
        } finally { a.delete() }
    }
    @Test fun malformedChunkLengthsAndDuplicateFormatRejectedReadOnly() {
        val d=folder();val f=wav(d,"base.wav",byteArrayOf(1,2));val valid=f.readBytes()
        val cases=mutableListOf<ByteArray>()
        cases+=valid.copyOf().apply { for (i in 16..19) this[i]=(-1).toByte() }
        cases+=valid.copyOf().apply { this[32]=0;this[33]=0 }
        cases+=valid.copyOf().apply { this[40]=3 }
        val duplicate=valid.copyOfRange(0,36)+valid.copyOfRange(12,36)+valid.copyOfRange(36,valid.size)
        duplicate[4]=(duplicate.size-8).toByte();cases+=duplicate
        for (bytes in cases) {
            f.writeBytes(bytes)
            try { WavIO.read(f);fail("must reject malformed chunks") } catch (_:IllegalArgumentException) {}
            assertArrayEquals(bytes,f.readBytes())
        }
    }
    @Test fun seededHeaderMutationsStayBoundedAndNeverWriteInput() {
        val d=folder();val f=wav(d,"fuzz.wav",ByteArray(32));val valid=f.readBytes()
        val random=java.util.Random(9421)
        repeat(1000) {
            val mutated=valid.copyOf()
            repeat(1+random.nextInt(4)) { mutated[random.nextInt(44)]=random.nextInt(256).toByte() }
            f.writeBytes(mutated)
            try {
                val info=WavIO.read(f)
                assertTrue(info.dataOffset >= 0 && info.dataSize <= f.length())
                assertTrue(info.dataOffset+info.dataSize <= f.length())
                assertEquals(0L,info.dataSize%info.frameSize)
            } catch (_:IllegalArgumentException) {} catch (_:java.io.EOFException) {}
            assertArrayEquals(mutated,f.readBytes())
        }
    }
    @Test fun continuationRefusesChangedTargetAndKeepsBothRecordings() {
        val d=folder();val original=wav(d,"a.wav",byteArrayOf(1,2));val addition=wav(d,"b.wav",byteArrayOf(3,4))
        val expected=DraftJournal.identity(original).sha256
        wav(d,"a.wav",byteArrayOf(7,8));val changed=original.readBytes();val extra=addition.readBytes()
        try { WavIO.merge(original,addition,false,expected);fail("must reject changed target") }
        catch (_:IllegalArgumentException) {}
        assertArrayEquals(changed,original.readBytes());assertArrayEquals(extra,addition.readBytes())
        assertEquals(setOf("a.wav","b.wav"),d.list()!!.toSet())
    }
    @Test fun mergeCannotAccidentallyDoubleSameInputPath() {
        val d=folder();val original=wav(d,"a.wav",byteArrayOf(1,2));val before=original.readBytes()
        try { WavIO.merge(original,original,false);fail("must reject same input") }
        catch (_:IllegalArgumentException) {}
        assertArrayEquals(before,original.readBytes())
    }

    @Test fun incompleteTrailingChunkInsideRiffRejectedWithoutChangingInput() {
        val d=folder();val f=wav(d,"trailing.wav",byteArrayOf(1,2));val original=f.readBytes()
        for (count in 1..7) {
            val malformed=original+ByteArray(count) { 65 }
            malformed[4]=(malformed.size-8).toByte();f.writeBytes(malformed)
            try { WavIO.read(f);fail("must reject incomplete chunk header") }
            catch (_:IllegalArgumentException) {}
            assertArrayEquals(malformed,f.readBytes())
        }
    }
    @Test fun emptyAncillaryChunkAfterDataRemainsReadable() {
        val d=folder();val f=wav(d,"ancillary.wav",byteArrayOf(1,2))
        val bytes=f.readBytes()+byteArrayOf(74,85,78,75,0,0,0,0)
        bytes[4]=(bytes.size-8).toByte();f.writeBytes(bytes)
        assertArrayEquals(byteArrayOf(1,2),pcm(f));assertEquals(2L,WavIO.read(f).dataSize)
    }
    @Test fun cancelledMergeRetainsBothFilesAndRemovesStage(){
        for(staged in listOf(false,true)){
            val d=folder();val a=wav(d,"a.wav",ByteArray(131072){1});val b=wav(d,"b.wav",ByteArray(131072){2});val before=a.readBytes();val addition=b.readBytes()
            try{WavIO.merge(a,b,false,cancelled={if(staged)d.list()!!.any{it.startsWith("temp_merge_")}else true});fail()}catch(_:java.util.concurrent.CancellationException){}
            assertArrayEquals(before,a.readBytes());assertArrayEquals(addition,b.readBytes());assertEquals(setOf("a.wav","b.wav"),d.list()!!.toSet())
        }
    }
}
