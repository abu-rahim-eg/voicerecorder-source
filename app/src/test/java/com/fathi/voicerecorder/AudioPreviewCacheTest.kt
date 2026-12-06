package com.fathi.voicerecorder

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class AudioPreviewCacheTest {
 private fun fixture():Pair<File,File>{val root=Files.createTempDirectory("previewcache").toFile();val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));repeat(1000){out.writeInt(Integer.reverseBytes(.25f.toBits()))};WavIO.header(out,4000,48000,1,32)};return root to input}
 @Test fun identicalSourceAndDecisionsReuseExactSnapshot(){val(root,input)=fixture();try{val chain=OrderedAudioEffects();val cache=AudioPreviewCache(root);val key=cache.key(DraftJournal.identity(input),48000,1,AudioEditList.whole(1000),chain);val preview=OrderedEffectsAudition.render(null,input,root,chain);assertNull(cache.find(key,root));assertTrue(cache.remember(key,preview));assertSame(preview,cache.find(key,root));assertEquals(1,cache.count)}finally{root.deleteRecursively()}}
 @Test fun sourceSettingsAndArrangementEachChangeKey(){val(root,input)=fixture();try{val cache=AudioPreviewCache(root);val id=DraftJournal.identity(input);val plan=AudioEditList.whole(1000);val fx=OrderedAudioEffects();val key=cache.key(id,48000,1,plan,fx);assertNotEquals(key,cache.key(id.copy(sha256="b".repeat(64)),48000,1,plan,fx));assertNotEquals(key,cache.key(id,48000,1,plan.trim(0,0,500),fx));assertNotEquals(key,cache.key(id,48000,1,plan,fx.add(listOf(OrderedAudioEffects.Kind.NORMALIZE))))}finally{root.deleteRecursively()}}
 @Test fun corruptedStageMissesWithoutDeletingFilesInUse(){val(root,input)=fixture();try{val fx=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN,OrderedAudioEffects.Kind.GAIN));val preview=OrderedEffectsAudition.render(null,input,root,fx);val cache=AudioPreviewCache(root);assertTrue(cache.remember("key",preview));val file=preview.pairs[1].result;RandomAccessFile(file,"rw").use{it.seek(44);it.writeInt(0)};assertNull(cache.find("key",root));assertTrue(file.exists());assertEquals(0,cache.count)}finally{root.deleteRecursively()}}
 @Test fun entryAndByteCapsDoNotDeleteActivePreviews(){val(root,input)=fixture();try{val preview=OrderedEffectsAudition.render(null,input,root,OrderedAudioEffects());val cache=AudioPreviewCache(root,1,1000000);assertTrue(cache.remember("a",preview));assertFalse(cache.remember("b",preview));val tiny=AudioPreviewCache(root,1,1);assertFalse(tiny.remember("a",preview));cache.forget();assertEquals(0,cache.count);assertTrue(preview.directory.exists())}finally{root.deleteRecursively()}}
 @Test fun siblingWorkspaceCannotBorrowOrIndexAnotherOwnersFiles(){val(root,input)=fixture();val child=File(root,"child").apply{mkdirs()};try{
  val parentPreview=OrderedEffectsAudition.render(null,input,root,OrderedAudioEffects());val childPreview=OrderedEffectsAudition.render(null,input,child,OrderedAudioEffects())
  val cache=AudioPreviewCache(root);assertTrue(cache.remember("parent",parentPreview));assertNull(cache.find("parent",child));assertFalse(cache.remember("child",childPreview));assertSame(parentPreview,cache.find("parent",root));assertTrue(parentPreview.directory.exists());assertTrue(childPreview.directory.exists())
 }finally{root.deleteRecursively()}}
}
