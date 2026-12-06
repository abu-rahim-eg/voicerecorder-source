package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
import kotlin.math.*
class PlosiveCandidatesTest {
 private fun fixture(burst:Boolean=false,continuous:Boolean=false,short:Boolean=false,bits:Int=32):File {val rate=16000;val count=if(short)800 else 32000;val file=File(Files.createTempDirectory("lf-candidates").toFile(),"in.wav")
  RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(count){f->val gain=if(continuous || (burst && f in 16000..16799)).7 else 0.0;val x=sin(2*PI*60*f/rate)*gain;val encoded=when(bits){16->(x*32768).toInt();24->(x*8388608).toInt();else->x.toFloat().toBits()};repeat(bits/8){out.write(encoded ushr(it*8))}};WavIO.header(out,count.toLong()*bits/8,rate,1,bits)};return file}
 @Test fun briefStrongLfBurstIsOnlyAProposalAndInputUnchanged(){for(bits in listOf(16,24,32)){val file=fixture(burst=true,bits=bits);val before=file.readBytes();val r=PlosiveCandidates.search(file);assertTrue(r.candidates.isNotEmpty());assertTrue(r.candidates.all{it.startMs in 990..1060 && it.endMs<=1140});assertArrayEquals(before,file.readBytes())}}
 @Test fun silenceContinuousBassAndShortFileRefused(){assertTrue(PlosiveCandidates.search(fixture()).candidates.isEmpty());assertTrue(PlosiveCandidates.search(fixture(continuous=true)).candidates.isEmpty());assertTrue(PlosiveCandidates.search(fixture(continuous=true,short=true)).candidates.isEmpty())}
 @Test fun cancellation(){try{PlosiveCandidates.search(fixture(burst=true)){true};fail()}catch(_:java.util.concurrent.CancellationException){}}
}
