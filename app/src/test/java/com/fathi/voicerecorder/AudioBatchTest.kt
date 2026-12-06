package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
class AudioBatchTest {
 private fun fixture():Triple<File,File,List<File>>{val root=Files.createTempDirectory("batch-test").toFile();val work=File(root,"work").apply{mkdir()};val out=File(root,"out").apply{mkdir()};val files=(1..3).map{File(root,"source-$it.wav").apply{RandomAccessFile(this,"rw").use{r->r.write(ByteArray(44));r.write(ByteArray(400));WavIO.header(r,400,16000,1,32)}}};return Triple(work,out,files)}
 @Test fun copiesAreSeparateAndKeepSourcesExact(){val(w,o,f)=fixture();val before=f.map{it.readBytes()};val results=AudioBatch.run(AudioBatch.freeze(f),w,o,render={s,r,_->File(r,"out.wav").also{s.copyTo(it)}});assertEquals(3,results.count{it.destination!=null});f.forEachIndexed{i,x->assertArrayEquals(before[i],x.readBytes())};assertTrue(w.listFiles()!!.isEmpty());assertEquals(3,o.listFiles()!!.size)}
 @Test fun oneFailureDoesNotStopFollowingFiles(){val(w,o,f)=fixture();val results=AudioBatch.run(AudioBatch.freeze(f),w,o,render={s,r,_->if(s.name.contains("2"))error("unsupported");File(r,"out.wav").also{s.copyTo(it)}});assertEquals(2,results.count{it.destination!=null});assertTrue(results[1].failure!!.contains("unsupported"));assertTrue(w.listFiles()!!.isEmpty())}
 @Test fun sourceChangedAfterSelectionFailsOnlyThatFile(){val(w,o,f)=fixture();val selected=AudioBatch.freeze(f);f[0].appendText("changed");val results=AudioBatch.run(selected,w,o,render={s,r,_->File(r,"out.wav").also{s.copyTo(it)}});assertNull(results[0].destination);assertEquals(2,results.count{it.destination!=null})}
 @Test fun cancelKeepsCommittedCopiesAndSkipsRest(){val(w,o,f)=fixture();var cancel=false;try{AudioBatch.run(AudioBatch.freeze(f),w,o,{cancel},{_,_->cancel=true}){s,r,_->File(r,"out.wav").also{s.copyTo(it)}};fail()}catch(_:java.util.concurrent.CancellationException){};assertEquals(1,o.listFiles()!!.size);assertTrue(w.listFiles()!!.isEmpty())}
 @Test fun duplicateInputsRejected(){val(_,_,f)=fixture();try{AudioBatch.freeze(listOf(f[0],f[0]));fail()}catch(_:IllegalArgumentException){}}
 @Test fun escapedRendererOutputRefused(){val(w,o,f)=fixture();val results=AudioBatch.run(AudioBatch.freeze(f.take(1)),w,o,render={s,_,_->s});assertNull(results.single().destination);assertTrue(o.listFiles()!!.isEmpty())}
}
