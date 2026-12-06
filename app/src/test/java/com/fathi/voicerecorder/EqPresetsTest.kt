package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class EqPresetsTest {
    private fun root() = Files.createTempDirectory("presets-test").toFile()
    @Test fun newPresetRoundtripIncludesAddedBandsWithoutOverwrite() {
        val directory=File(root(),"presets");val store=EqPresets(directory);val engine=EqEngine()
        engine.addBand().apply { gainDb=3f;enabled=false;solo=true }
        val snapshot=EqSnapshot.capture(engine)
        assertTrue(store.saveNew("Voice",snapshot));assertFalse(store.saveNew("Voice",EqSnapshot.capture(EqEngine())))
        assertEquals(snapshot,store.load("Voice"));assertEquals(listOf("Voice"),store.list().map { it.name })
    }
    @Test fun replacementRequiresExactExistingIdentityAndPreservesOnMismatch() {
        val directory=File(root(),"presets");val store=EqPresets(directory)
        val before=EqSnapshot.capture(EqEngine());store.saveNew("One",before)
        val file=store.list().single().file;val identity=DraftJournal.identity(file)
        val engine=EqEngine().apply { outputGainDb=-4f };val next=EqSnapshot.capture(engine)
        assertFalse(store.replace("One",identity.copy(sha256="0".repeat(64)),next));assertEquals(before,store.load("One"))
        assertTrue(store.replace("One",identity,next));assertEquals(next,store.load("One"))
        assertFalse(store.replace("One",identity,before));assertEquals(next,store.load("One"))
    }
    @Test fun invalidNamesCannotEscapeOrCreatePresets() {
        val root=root();val store=EqPresets(File(root,"presets"));val snapshot=EqSnapshot.capture(EqEngine())
        for (name in listOf("", " ","..","../outside","a/b","a\\b"," name","name\n")) {
            try { store.saveNew(name,snapshot);fail("must reject") } catch (_:IllegalArgumentException) {}
        }
        assertTrue(root.list()!!.isEmpty())
    }
    @Test fun corruptPresetIsNotAppliedAndInvalidSaveRetainsOldBytes() {
        val directory=File(root(),"presets");val store=EqPresets(directory);val engine=EqEngine()
        val original=EqSnapshot.capture(engine);store.saveNew("One",original)
        val file=store.list().single().file;val before=file.readBytes();val identity=DraftJournal.identity(file)
        try { store.replace("One",identity,original.copy(outputGainDb=Float.NaN));fail("must reject") }
        catch (_:IllegalArgumentException) {}
        assertArrayEquals(before,file.readBytes());assertEquals(listOf("One.eqpreset"),directory.list()!!.toList())
        file.writeText("bad")
        try { store.load("One").applyTo(engine);fail("must reject") } catch (_:IllegalArgumentException) {}
        assertEquals(original,EqSnapshot.capture(engine))
    }
    @Test fun symlinkOutsidePresetDirectoryRejected() {
        val root=root();val directory=File(root,"presets").apply { mkdirs() };val outside=File(root,"outside").apply { writeText("keep") }
        Files.createSymbolicLink(File(directory,"Outside.eqpreset").toPath(),outside.toPath())
        val store=EqPresets(directory);assertTrue(store.list().isEmpty())
        try { store.load("Outside");fail("must reject") } catch (_:IllegalArgumentException) {}
        assertEquals("keep",outside.readText())
    }
    @Test fun sameDirectorySymlinkIsNeverLoadedOrReplaced() {
        val directory=File(root(),"presets");val store=EqPresets(directory);val snapshot=EqSnapshot.capture(EqEngine())
        store.saveNew("Real",snapshot);val real=File(directory,"Real.eqpreset");val bytes=real.readBytes()
        Files.createSymbolicLink(File(directory,"Alias.eqpreset").toPath(),real.toPath())
        try { store.load("Alias");fail() } catch(_: IllegalArgumentException) {}
        try { store.saveNew("Alias",snapshot);fail() } catch(_: IllegalArgumentException) {}
        try { store.replace("Alias",DraftJournal.identity(real),snapshot);fail() } catch(_: IllegalArgumentException) {}
        assertArrayEquals(bytes,real.readBytes());assertEquals(listOf("Real"),store.list().map { it.name })
    }
    @Test fun linkedDirectoryIsNotListedReadOrWritten() {
        val root=root();val real=File(root,"real").apply { mkdirs() };val link=File(root,"link")
        Files.createSymbolicLink(link.toPath(),real.toPath());val store=EqPresets(link)
        try { store.list();fail() } catch(_: IllegalArgumentException) {}
        try { store.saveNew("No",EqSnapshot.capture(EqEngine()));fail() } catch(_: IllegalArgumentException) {}
        assertTrue(real.list()!!.isEmpty())
    }
    @Test fun byteLimitEnforcedDuringReadNotOnlyInitialFileLength() {
        val input=object: java.io.InputStream() {
            var supplied=0
            override fun read(): Int=if(supplied++<1024*1024+1) 65 else -1
            override fun read(b: ByteArray,off: Int,len: Int): Int {
                if(supplied>=1024*1024+1) return -1
                val n=minOf(len,1024*1024+1-supplied);b.fill(65,off,off+n);supplied+=n;return n
            }
        }
        try { EqPresets.readBounded(input);fail() } catch(_: IllegalArgumentException) {}
        assertTrue(input.supplied<=1024*1024+8192)
    }
    @Test fun malformedUtf8IsRejectedInsteadOfReplacementCharacters() {
        val directory=File(root(),"presets").apply { mkdirs() };val file=File(directory,"Bad.eqpreset")
        file.writeBytes(byteArrayOf(0xc3.toByte(),0x28));val before=file.readBytes()
        try { EqPresets(directory).load("Bad");fail() } catch(_: java.nio.charset.CharacterCodingException) {}
        assertArrayEquals(before,file.readBytes())
        assertEquals("Voice",EqPresets.readBounded("Voice".byteInputStream()))
    }
}
