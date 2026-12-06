package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.*
class MultibandDiskTest {
 private fun fixture():Pair<File,File>{val root=Files.createTempDirectory("mb-disk").toFile();val file=File(root,"source.wav");RandomAccessFile(file,"rw").use{r->r.write(ByteArray(44));val b=ByteBuffer.allocate(12000*8).order(ByteOrder.LITTLE_ENDIAN);repeat(12000){val x=(2*sin(2*PI*1000*it/48000)).toFloat();b.putFloat(x);b.putFloat(-x)};r.write(b.array());WavIO.header(r,12000*8L,48000,2,32)};return file to root}
 @Test fun limiterCapsDiskOutputWithoutFrameOrStereoChange(){val(input,root)=fixture();val before=input.readBytes();val out=File(root,"out.wav");val report=MultibandCompressor.render(input,out,MultibandCompressor.Parameters(bands=List(3){MultibandCompressor.Band(ratio=1.0)},outputDb=6.0,limiter=true,ceilingDb=-2.0));val info=WavIO.read(out);assertEquals(2,info.channels);assertEquals(12000L,info.dataSize/info.frameSize);assertEquals(48000,info.sampleRate);assertArrayEquals(before,input.readBytes());val b=ByteBuffer.wrap(out.readBytes()).order(ByteOrder.LITTLE_ENDIAN);var peak=0.0;for(i in 0 until 12000){val left=b.getFloat(info.dataOffset.toInt()+i*8);val right=b.getFloat(info.dataOffset.toInt()+i*8+4);assertEquals(left,-right,.000001f);peak=max(peak,abs(left.toDouble()))};assertTrue(peak<=10.0.pow(-2.0/20)+.000001);assertTrue(report.samplePeak<=10.0.pow(-2.0/20)+.000001)}
 @Test fun cancellationDoesNotPublishOrChangeInput(){val(input,root)=fixture();val before=input.readBytes();val out=File(root,"out.wav");try{MultibandCompressor.render(input,out,MultibandCompressor.Parameters()){true};fail()}catch(_:java.util.concurrent.CancellationException){};assertFalse(out.exists());assertArrayEquals(before,input.readBytes())}
 @Test fun destinationCollisionNeverOverwrites(){val(input,root)=fixture();val out=File(root,"out.wav").apply{writeText("keep")};try{MultibandCompressor.render(input,out,MultibandCompressor.Parameters());fail()}catch(_:IllegalArgumentException){};assertEquals("keep",out.readText())}
 @Test fun reportFlowsThroughSharedAudition(){val(input,root)=fixture();val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.MULTIBAND));val snapshot=OrderedEffectsAudition.render(null,input,root,chain);assertTrue(snapshot.reports.single().contains("band 1"));assertTrue(snapshot.reports.single().contains("band 3"));snapshot.verify();assertEquals(12000L,WavIO.read(snapshot.pairs.first().result).let{it.dataSize/it.frameSize})}
}
