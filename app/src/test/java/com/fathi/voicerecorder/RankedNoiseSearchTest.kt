package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files
import kotlin.math.*
class RankedNoiseSearchTest {
 private fun fixture(kind:Int,secondLoud:Boolean=false):File {val file=File(Files.createTempDirectory("ranked-noise").toFile(),"input.wav");val random=java.util.Random(7)
  RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(48000){i->repeat(2){c->val v=when(kind){0->0f;1->(.008*sin(2*PI*500*i/16000)).toFloat();else->((random.nextDouble()*2-1)*if(secondLoud && c==1).5 else .008).toFloat()};val bits=v.toBits();repeat(4){out.write(bits ushr(it*8))}}};WavIO.header(out,48000*8L,16000,2,32)};return file}
 @Test fun stationaryBroadbandNoiseHasAuditionCandidatesAndInputIsUnchanged(){val file=fixture(2);val before=file.readBytes();val candidates=RankedNoiseSearch.search(file,NoiseProfileSearch.Settings());assertTrue(candidates.isNotEmpty());assertTrue(candidates.size<=5);assertTrue(candidates.all{it.rmsDb< -35 && it.flatness>=.2});assertArrayEquals(before,file.readBytes());for(a in candidates)for(b in candidates)if(a!=b)assertTrue(abs(a.startMs-b.startMs)>=500)}
 @Test fun silenceToneAndLoudSecondChannelAreNotQualified(){assertTrue(RankedNoiseSearch.search(fixture(0),NoiseProfileSearch.Settings()).isEmpty());assertTrue(RankedNoiseSearch.search(fixture(1),NoiseProfileSearch.Settings()).isEmpty());assertTrue(RankedNoiseSearch.search(fixture(2,true),NoiseProfileSearch.Settings()).isEmpty())}
 @Test fun cancellationAndInsufficientLength(){val file=fixture(2);assertTrue(RankedNoiseSearch.search(file,NoiseProfileSearch.Settings(4000)).isEmpty());try{RankedNoiseSearch.search(file,NoiseProfileSearch.Settings()){true};fail()}catch(_:java.util.concurrent.CancellationException){}}
}
