package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
class MultitrackReadSessionTest {
 private fun audio():File=File(Files.createTempDirectory("read-session").toFile(),"source.wav").also{f->RandomAccessFile(f,"rw").use{out->out.write(ByteArray(44));repeat(10){out.write(0);out.write(64)};WavIO.header(out,20,48000,1,16)}}
 private fun source(id:String)=MultitrackProject.Source(id,"content://provider/$id",10,48000,1)
 @Test fun repeatedReadsReuseHandleAndEvictionIsBounded(){val f=audio();var opened=0;var live=0;var peak=0;var closed=0;val opener=MultitrackSourceAccess.Opener{opened++;live++;peak=maxOf(peak,live);val stream=FileInputStream(f);DocumentWavSource(stream.channel){live--;closed++;stream.close()}};val session=MultitrackSourceAccess.ReadSession(opener,2);repeat(5){session.reader.read(source("a"),0,1)};assertEquals(1,opened);session.reader.read(source("b"),0,1);session.reader.read(source("c"),0,1);assertEquals(2,peak);assertEquals(1,closed);session.close();session.close();assertEquals(opened,closed);assertEquals(0,live);try{session.reader.read(source("a"),0,1);fail()}catch(_:IllegalStateException){}}
 @Test fun everyHandleClosesEvenIfOneReleaseFails(){val f=audio();var closes=0;val session=MultitrackSourceAccess.ReadSession(MultitrackSourceAccess.Opener{val stream=FileInputStream(f);DocumentWavSource(stream.channel){closes++;stream.close();throw IOException("close")}},2);session.reader.read(source("a"),0,1);session.reader.read(source("b"),0,1);try{session.close();fail()}catch(e:IOException){assertEquals(1,e.suppressed.size)};assertEquals(2,closes);session.close()}
 @Test fun rangeFailureStillClosesOwnedHandleThroughUse(){val f=audio();var closed=false;try{MultitrackSourceAccess.ReadSession(MultitrackSourceAccess.Opener{val stream=FileInputStream(f);DocumentWavSource(stream.channel){closed=true;stream.close()}}).use{it.reader.read(source("a"),100,1)};fail()}catch(_:IllegalArgumentException){};assertTrue(closed)}
}
