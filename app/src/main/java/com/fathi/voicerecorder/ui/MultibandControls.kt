package com.fathi.voicerecorder.ui
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.*
@Composable
internal fun MultibandControls(p:MultibandCompressor.Parameters,onChange:(MultibandCompressor.Parameters)->Unit){
 Column {
  Text("Three-band compressor. Crossovers change phase even at unity compression; dry mix uses matching crossover phase, not untouched original. Entire-list/tool bypass is separate. Preview before saving. Per-band gain-reduction report is maximum over rendered audio,not a live meter.")
  for(name in listOf("Voice","Podcast","Music"))TextButton(onClick={onChange(MultibandCompressor.preset(name))}){Text("Load "+name+" starting preset")}
  Text("Presets are input-dependent starting values, not loudness targets. Loading resets other multiband settings, auto makeup off.")
  EffectValueControl("Low/mid crossover",p.lowHz,20..20000," Hz",true){onChange(p.copy(lowHz=it))}
  EffectValueControl("Mid/high crossover",p.highHz,40..30000," Hz",true){onChange(p.copy(highHz=it))}
  for(slope in listOf(12,24,48))TextButton(onClick={onChange(p.copy(slope=slope))}){Text((if(p.slope==slope)"Selected " else "")+slope+" decibels per octave")}
  DynamicsAudio.Detector.values().forEach{d->TextButton(onClick={onChange(p.copy(detector=d))}){Text((if(p.detector==d)"Selected " else "")+d.name+" detector")}}
  if(p.detector==DynamicsAudio.Detector.RMS)EffectValueControl("RMS detector time",p.rmsMs,1..200," ms",true){onChange(p.copy(rmsMs=it))}
  BypassControl("Link threshold, ratio, times, knee and makeup edits across bands",p.linkBands){onChange(p.copy(linkBands=it))}
  p.bands.forEachIndexed{index,b->
   Text(listOf("Low","Mid","High")[index]+" band")
   BypassControl("Bypass compression band "+(index+1),b.bypass){onChange(p.copy(bands=p.bands.mapIndexed{i,v->if(i==index)v.copy(bypass=it)else v}))}
   BypassControl("Solo band "+(index+1),b.solo){onChange(p.copy(bands=p.bands.mapIndexed{i,v->if(i==index)v.copy(solo=it)else v}))}
   BypassControl("Link stereo detector band "+(index+1),b.stereoLink){onChange(p.copy(bands=p.bands.mapIndexed{i,v->if(i==index)v.copy(stereoLink=it)else v}))}
   fun update(next:MultibandCompressor.Band){onChange(p.replaceBand(index,next))}
   EffectValueControl("Band threshold",b.thresholdDb.toInt(),-80..0," decibels",true){update(b.copy(thresholdDb=it.toDouble()))}
   EffectValueControl("Band ratio",(b.ratio*10).toInt(),10..400," tenths to 1",true){update(b.copy(ratio=it/10.0))}
   EffectValueControl("Band attack",b.attackMs.toInt(),0..1000," ms",true){update(b.copy(attackMs=it.toDouble()))}
   EffectValueControl("Band release",b.releaseMs.toInt(),1..5000," ms",true){update(b.copy(releaseMs=it.toDouble()))}
   EffectValueControl("Band knee",b.kneeDb.toInt(),0..24," dB",true){update(b.copy(kneeDb=it.toDouble()))}
   EffectValueControl("Band makeup",b.makeupDb.toInt(),-24..24," dB",true){update(b.copy(makeupDb=it.toDouble()))}
  }
  EffectValueControl("Parallel wet mix",p.mix,0..100,"%",true){onChange(p.copy(mix=it))}
  EffectValueControl("Output gain",p.outputDb.toInt(),-60..24," dB",true){onChange(p.copy(outputDb=it.toDouble()))}
  BypassControl("Auto makeup estimate",p.autoMakeup){onChange(p.copy(autoMakeup=it))}
  Text("Auto makeup adds half the static 0 decibels gain reduction estimate per band, not measured loudness normalization. It can raise noise/peaks.")
  EffectValueControl("Detector-only high-pass, 0 means off",p.detectorHighpassHz,0..2000," Hz",true){onChange(p.copy(detectorHighpassHz=it))}
  EffectValueControl("Compensated look-ahead",p.lookaheadMs,0..50," ms",true){onChange(p.copy(lookaheadMs=it))}
  BypassControl("Final linked sample-ceiling limiter",p.limiter){onChange(p.copy(limiter=it))}
  if(p.limiter)EffectValueControl("Final sample ceiling",p.ceilingDb.toInt(),-24..0," decibels, sample peak",true){onChange(p.copy(ceilingDb=it.toDouble()))}
  Text("Final limiter is 5 ms look-ahead, 100 ms release and sample safety cap after parallel mix/output gain. Not a true-peak guarantee or distortion-free promise. Independent stereo compression can shift the stereo image. Crossovers above 49% of rate are refused, never silently clamped.")
 }
}
