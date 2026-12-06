package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CancellationException
import kotlin.math.abs

/** Offline seekable WAV sources, read in place. No source copies or implicit decode/resample.
 * Distinct unclipped stereo float master; report sample peak/overrange, not LUFS or true peak. */
internal object MultitrackWavRender {
 data class Report(val frames:Long,val samplePeak:Double,val overrangeSamples:Long)
 fun render(project:MultitrackProject,output:File,eq:MultitrackEq=project.eq,cancelled:()->Boolean={false},
            startFrame:Long=0L,endFrame:Long=-1L):Report {
  return renderWithSources(project,output,MultitrackSourceAccess.local,eq,cancelled,startFrame,endFrame)
 }
 /** startFrame and endFrame are the start and end of the mix he set in the bar. endFrame below zero renders the whole project. */
 fun renderWithSources(project:MultitrackProject,output:File,opener:MultitrackSourceAccess.Opener,
                      eq:MultitrackEq=project.eq,cancelled:()->Boolean={false},
                      startFrame:Long=0L,endFrame:Long=-1L):Report {
  require(project.effects.isEmpty){"Ordered filters require the offline effects renderer"}
  project.validate();eq.validate(project);val total=project.durationFrames
  require(total>0) {"Mixdown duration exceeds WAV bounds or is empty"}
  // The mix begins at his start box and the rendered file ends at his end box.
  val region=MixRegion.of(total,startFrame,endFrame) ?: throw IllegalArgumentException("Mixdown duration exceeds WAV bounds or is empty")
  val from=region.first;val to=region.second;val frames=to-from
  require(frames>0 && frames<=(0xffffffffL-36)/8) {"Mixdown duration exceeds WAV bounds or is empty"}
  require(!output.exists() && !Files.isSymbolicLink(output.toPath())) {"Choose a new mixdown filename"}
  fun verify() {
   check(MultitrackSources.inspect(project,MultitrackSourceAccess.resolver(opener),cancelled).all{it.status==MultitrackSources.Status.READY}) {"Project sources are missing, changed, unpinned or unsupported"}
  }
  verify()
  for(source in project.sources)if(source.reference.startsWith('/')) {
   require(output.canonicalFile!=File(source.reference).canonicalFile) {"Mixdown cannot replace a source"}
  }
  var peak=0.0;var overrange=0L
  TemporaryAudioFile.withFile(".multitrack_",".wav.part",output.absoluteFile.parentFile) {temp->
   MultitrackSourceAccess.ReadSession(opener).use{reads->
   val session=MultitrackMixer.Session(project,reads.reader,eq)
   RandomAccessFile(temp,"rw").use {out->
    out.write(ByteArray(44));var at=from
    val bytes=ByteArray(2048*8);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    while(at<to) {
     if(cancelled())throw CancellationException("Mixdown cancelled")
     val count=minOf(2048L,to-at).toInt();val samples=session.read(at,count,cancelled)
     for(i in samples.indices) {val x=samples[i];peak=maxOf(peak,abs(x.toDouble()));if(abs(x)>1f)overrange++;buffer.putFloat(i*4,x)}
     out.write(bytes,0,samples.size*4);at+=count
    }
    WavIO.header(out,frames*8,project.rate,2,32);out.fd.sync()
   }
   }
   val info=WavIO.read(temp);check(info.dataSize==frames*8 && temp.length()==frames*8+44)
   verify()
   if(cancelled())throw CancellationException("Mixdown cancelled")
   Files.move(temp.toPath(),output.toPath())
  }
  return Report(frames,peak,overrange)
 }
}
