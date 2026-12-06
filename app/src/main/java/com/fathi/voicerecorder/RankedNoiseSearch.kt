package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.*
import java.util.concurrent.CancellationException
import kotlin.math.*

/** Independent bounded-memory candidate scan informed by A2 AutoNoiseAnalyzer.
 * These are engineering heuristics, not probabilities or proof that speech is absent.
 * Both channels must be flat/stationary enough. Zero-energy windows are not a noise profile.
 * Returns at most five nonoverlapping windows for explicit audition and acceptance. */
internal object RankedNoiseSearch {
 data class Candidate(val startMs:Long,val durationMs:Int,val rmsDb:Double,val flatness:Double,val spectralChange:Double,val levelSpreadDb:Double,val score:Double)
 fun search(input:File,p:NoiseProfileSearch.Settings,cancelled:()->Boolean={false}):List<Candidate> {
  p.validate();val info=WavIO.read(input);require(info.sampleRate%50==0)
  val identity=DraftJournal.identity(input,cancelled);val frames=info.sampleRate/50;val count=p.durationMs/20
  var fft=1;while(fft<frames)fft*=2
  val real=DoubleArray(fft);val imag=DoubleArray(fft);val window=DoubleArray(frames){if(frames==1)1.0 else .5-.5*cos(2*PI*it/(frames-1))}
  val previous=Array(info.channels){DoubleArray(fft/2)};var havePrevious=false
  val levels=DoubleArray(count);val flats=DoubleArray(count);val changes=DoubleArray(count)
  var block=0L;val best=ArrayList<Candidate>()
  val bytes=ByteArray(frames*info.frameSize);val buffer=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
  RandomAccessFile(input,"r").use{source->source.seek(info.dataOffset);var left=info.dataSize
   while(left>=bytes.size){if(cancelled())throw CancellationException("Ranked noise search cancelled");source.readFully(bytes);left-=bytes.size
    var energy=0.0;var flat=1.0;var change=0.0
    repeat(info.channels){channel->real.fill(0.0);imag.fill(0.0);var sum=0.0
     repeat(frames){f->val o=f*info.frameSize+channel*info.bits/8;val x=when(info.bits){16->buffer.getShort(o)/32768.0;24->((bytes[o].toInt() and 255) or ((bytes[o+1].toInt() and 255) shl 8) or (bytes[o+2].toInt() shl 16))/8388608.0;else->buffer.getFloat(o).toDouble()};require(x.isFinite());sum+=x*x;real[f]=x*window[f]}
     energy=max(energy,sum/frames);AudioFft.transform(real,imag)
     var power=0.0;var logs=0.0
     for(k in 1..fft/2){val v=real[k]*real[k]+imag[k]*imag[k];power+=v;logs+=ln(max(v,1e-30))}
     val bins=fft/2;val mean=power/bins;flat=min(flat,if(mean<=1e-25)0.0 else exp(logs/bins)/mean)
     var flux=0.0
     for(k in 1..bins){val normalized=if(power>1e-25)(real[k]*real[k]+imag[k]*imag[k])/power else 0.0;flux+=abs(normalized-previous[channel][k-1]);previous[channel][k-1]=normalized}
     change=max(change,if(havePrevious)flux/2 else 1.0)
    }
    havePrevious=true;val slot=(block%count).toInt();levels[slot]=if(energy==0.0)-300.0 else 10*log10(energy);flats[slot]=flat;changes[slot]=change;block++
    if(block>=count){val high=levels.maxOrNull()!!;val low=levels.minOrNull()!!;val avgFlat=flats.average();val avgChange=changes.average();val spread=high-low
     if(high<=p.maximumRmsDb && low> -120 && avgFlat>=.2 && avgChange<=.65 && spread<=6.0){
      val rms=10*log10(levels.sumOf{10.0.pow(it/10)}/count);val score=avgFlat-avgChange-spread/12
      val candidate=Candidate((block-count)*20,p.durationMs,rms,avgFlat,avgChange,spread,score)
      // Keep only a bounded top set; overlapping candidates compete for one place.
      val overlaps=best.filter{abs(it.startMs-candidate.startMs)<p.durationMs}
      if(overlaps.isEmpty() || overlaps.all{candidate.score>it.score}){best.removeAll(overlaps.toSet());best.add(candidate);best.sortWith(compareByDescending<Candidate>{it.score}.thenBy{it.startMs});while(best.size>5)best.removeAt(best.lastIndex)}
     }
    }
   }
  }
  check(DraftJournal.identity(input,cancelled)==identity){"Noise search input changed"};if(cancelled())throw CancellationException("Ranked noise search cancelled")
  return best.toList()
 }
}
