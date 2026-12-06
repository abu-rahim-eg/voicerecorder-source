package com.fathi.voicerecorder

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioEditListTest {
 private fun rejects(action:()->Unit){try{action();fail()}catch(_:IllegalArgumentException){}}
 @Test fun splitTrimDeleteReorderAreReferencesOnly(){val p=AudioEditList.whole(100);val split=p.split(0,40);assertEquals(listOf(AudioEditList.Segment(0,40),AudioEditList.Segment(40,60)),split.segments);val move=split.move(0,1);assertEquals(40,move.segments[0].from.toInt());assertEquals(100L,move.frames);assertEquals(70L,move.trim(0,10,40).frames);assertEquals(40L,move.remove(0).frames);assertEquals(160L,move.duplicate(0).frames);assertEquals(listOf(AudioEditList.Segment(0,100)),p.segments)}
 @Test fun invalidReferencesAndEmptyOutputRefused(){rejects{AudioEditList(100,emptyList())};rejects{AudioEditList(100,listOf(AudioEditList.Segment(99,2)))};rejects{AudioEditList.whole(100).remove(0)};rejects{AudioEditList.whole(100).split(0,100)};rejects{AudioEditList.whole(100).trim(0,50,50)};rejects{AudioEditList.whole(100).move(0,-1)}}
 @Test fun renderCopiesExactStereoSourceFramesInDecisionOrder(){val root=Files.createTempDirectory("edl").toFile();try{val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));repeat(10){i->listOf(i/10f,-i/10f).forEach{out.writeInt(Integer.reverseBytes(it.toBits()))}};WavIO.header(out,80,48000,2,32)};val before=input.readBytes();val output=File(root,"out.wav");AudioEditList(10,listOf(AudioEditList.Segment(5,2),AudioEditList.Segment(0,3))).render(input,output);val info=WavIO.read(output);assertEquals(2,info.channels);assertEquals(40L,info.dataSize);val bytes=output.readBytes();val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);listOf(5,6,0,1,2).forEachIndexed{i,v->assertEquals(v/10f,b.getFloat(info.dataOffset.toInt()+i*8),0f);assertEquals(-v/10f,b.getFloat(info.dataOffset.toInt()+i*8+4),0f)};assertArrayEquals(before,input.readBytes())}finally{root.deleteRecursively()}}
 private fun decisions()=AudioEditListFile.Decisions(DraftJournal.Identity("/audio/قديم.mp3",1234,"a".repeat(64)),48000,2,AudioEditList.whole(1000).split(0,400).move(0,1),OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE,OrderedAudioEffects.Kind.EQ)))
 @Test fun boundedVersionedDecisionsRoundTrip(){val value=decisions();assertEquals(value,AudioEditListFile.decode(AudioEditListFile.encode(value)))}
 @Test fun truncatedTrailingAndUnsupportedVersionRefused(){val encoded=AudioEditListFile.encode(decisions());rejects{AudioEditListFile.decode(encoded+byteArrayOf(1))};val wrong=encoded.copyOf();wrong[7]=42;rejects{AudioEditListFile.decode(wrong)};for(n in listOf(1,8,24)){try{AudioEditListFile.decode(encoded.copyOf(n));fail()}catch(_:Exception){}}}
 @Test fun saveDoesNotReplaceExistingProject(){val root=Files.createTempDirectory("edlfile").toFile();try{val file=File(root,"project.ved");val value=decisions();AudioEditListFile.saveNew(value,file);assertEquals(value,AudioEditListFile.read(file));rejects{AudioEditListFile.saveNew(value,file)}}finally{root.deleteRecursively()}}
}
