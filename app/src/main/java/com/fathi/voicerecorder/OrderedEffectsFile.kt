package com.fathi.voicerecorder

import java.io.*

/** Explicit bounded schema for ordered effect decisions. No Java object serialization.
 * Independent from project/UI wiring so compatibility can be checked before adoption. */
internal object OrderedEffectsFile {
 private const val MAGIC=0x56465831
 private const val MAX_BYTES=8*1024*1024
 fun encode(chain:OrderedAudioEffects):ByteArray {
  val bytes=ByteArrayOutputStream()
  DataOutputStream(bytes).use{o->
   o.writeInt(MAGIC);o.writeInt(15);o.writeBoolean(chain.bypass);o.writeInt(chain.items.size)
   for(i in chain.items){
    i.validate();o.writeUTF(i.id);o.writeUTF(i.kind.name);o.writeBoolean(i.bypass);o.writeInt(i.mix)
    val eq=i.eq.encode().toByteArray(Charsets.UTF_8);require(eq.size<=1024*1024){"The equaliser settings are too large to save. Nothing was changed."};o.writeInt(eq.size);o.write(eq)
    val d=i.dynamics;o.writeUTF(d.kind.name)
    listOf(d.thresholdDb,d.ratio,d.attackMs,d.releaseMs,d.kneeDb,d.makeupDb,d.driveDb,d.frequencyHz,d.maximumReductionDb,d.ceilingDb).forEach{o.writeDouble(it)}
    o.writeBoolean(d.truePeakGuard);o.writeDouble(d.lookaheadMs);o.writeInt(d.oversampling);o.writeUTF(d.detector.name);o.writeDouble(d.rmsWindowMs);o.writeUTF(d.deessMode.name);o.writeDouble(d.mix)
    o.writeDouble(i.click.thresholdDb);o.writeDouble(i.click.contrast);o.writeInt(i.click.radius);o.writeInt(i.click.amount)
    o.writeDouble(i.hum.fundamentalHz);o.writeInt(i.hum.harmonics);o.writeDouble(i.hum.q);o.writeInt(i.hum.amount)
    val r=i.interval;o.writeLong(r.startMs);o.writeLong(r.endMs);o.writeUTF(r.mode.name);o.writeInt(r.reductionDb);o.writeInt(r.cutoffHz);o.writeInt(r.fadeMs);o.writeInt(r.amount)
    val s=i.silero;o.writeFloat(s.threshold);o.writeFloat(s.releaseThreshold);o.writeInt(s.minimumSpeechMs);o.writeInt(s.minimumSilenceMs);o.writeInt(s.paddingMs);o.writeDouble(s.attenuationDb);o.writeInt(s.mix);o.writeInt(s.attackMs);o.writeInt(s.releaseMs)
    val g=i.gaps;o.writeDouble(g.thresholdDb);o.writeInt(g.minimumMs);o.writeInt(g.retainedMs);o.writeInt(g.amount);o.writeInt(g.fadeMs)
    o.writeDouble(i.gainDb);o.writeUTF(i.normalization.mode.name);o.writeDouble(i.normalization.target);o.writeBoolean(i.normalization.ceilingDbtp!=null);i.normalization.ceilingDbtp?.let{o.writeDouble(it)}
    o.writeLong(i.startMs);o.writeLong(i.endMs)
    val df=i.deepFilter;o.writeFloat(df.attenuationDb);o.writeBoolean(df.postFilter);o.writeFloat(df.beta);o.writeFloat(df.minimumSnr);o.writeFloat(df.maximumErbSnr);o.writeFloat(df.maximumDfSnr)
    val ng=i.noiseGate;listOf(ng.thresholdDb,ng.hysteresisDb,ng.attackMs,ng.holdMs,ng.releaseMs,ng.reductionDb).forEach{o.writeDouble(it)}
    val mb=i.multiband;o.writeInt(mb.lowHz);o.writeInt(mb.highHz);o.writeInt(mb.slope)
    for(b in mb.bands){listOf(b.thresholdDb,b.ratio,b.attackMs,b.releaseMs,b.kneeDb,b.makeupDb).forEach{o.writeDouble(it)};o.writeBoolean(b.bypass);o.writeBoolean(b.solo);o.writeBoolean(b.stereoLink)}
    o.writeUTF(mb.detector.name);o.writeInt(mb.rmsMs);o.writeInt(mb.mix);o.writeDouble(mb.outputDb);o.writeBoolean(mb.autoMakeup);o.writeBoolean(mb.linkBands);o.writeInt(mb.detectorHighpassHz);o.writeInt(mb.lookaheadMs);o.writeBoolean(mb.limiter);o.writeDouble(mb.ceilingDb)
    o.writeInt(i.fade.inMs);o.writeInt(i.fade.outMs);o.writeBoolean(i.fade.curve==FileFade.Curve.EQUAL_POWER)
    o.writeLong(i.trimStartMs);o.writeLong(i.trimEndMs)
    o.writeInt(i.tempoPercent);o.writeInt(i.pitchQuarters);o.writeBoolean(i.keepPitch)
    o.writeInt(i.balancePercent);o.writeLong(i.crossfade.pointMs);o.writeInt(i.crossfade.lengthMs);o.writeBoolean(i.crossfade.equalPower)
    o.writeInt(i.pan.ranges.size);for(r in i.pan.ranges){o.writeBoolean(r.side==PanRangeMute.Side.RIGHT);o.writeInt(r.startPct);o.writeInt(r.endPct);o.writeInt(r.depthDb);o.writeBoolean(r.enabled)};o.writeInt(i.pan.attackMs);o.writeInt(i.pan.releaseMs);o.writeInt(i.pan.edgePct)
    val de=i.deess
    for(t in de.targets){o.writeBoolean(t.on);o.writeDouble(t.freqHz);o.writeInt(t.width.ordinal);listOf(t.thresholdDb,t.ratio,t.maxReductionDb,t.attackMs,t.releaseMs).forEach{o.writeDouble(it)};o.writeInt(t.mixPct);o.writeBoolean(t.listen);o.writeInt(t.detector.ordinal);o.writeDouble(t.holdMs);o.writeDouble(t.kneeDb);o.writeBoolean(t.programRelease);o.writeBoolean(t.autoMakeup)}
    o.writeInt(de.detect.ordinal);o.writeDouble(de.lookaheadMs);o.writeInt(de.stereoLinkPct);o.writeBoolean(de.midSide);o.writeBoolean(de.oversample)
    val li=i.lim;o.writeInt(li.algorithm);o.writeDouble(li.ceilingDb);o.writeBoolean(li.truePeak);o.writeDouble(li.lookaheadMs);o.writeDouble(li.attackMs);o.writeBoolean(li.autoRelease);o.writeDouble(li.releaseMs);o.writeInt(li.linkPct);o.writeBoolean(li.midSide);o.writeInt(li.oversample);o.writeDouble(li.inputGainDb);o.writeBoolean(li.unity);o.writeBoolean(li.dcFilter);o.writeBoolean(li.audition);o.writeInt(li.dither);o.writeBoolean(li.noiseShaping);o.writeInt(li.mixPct)
    require(bytes.size()<=MAX_BYTES){"These filter settings are too large to save. Nothing was changed."}
   }
  }
  return bytes.toByteArray()
 }
 fun decode(bytes:ByteArray):OrderedAudioEffects {
  require(bytes.size<=MAX_BYTES){"These filter settings are too large to open. Nothing was changed."}
  return DataInputStream(ByteArrayInputStream(bytes)).use{d->
   require(d.readInt()==MAGIC){"This is not a Studio Pro filter settings file. Nothing was changed."};val version=d.readInt();require(version in 1..15){"These filter settings were saved by a newer version of Studio Pro. Nothing was changed."};val bypass=version>=2 && d.readBoolean()
   val count=d.readInt();require(count in 0..64){"This file has a filter count Studio Pro cannot read. Nothing was changed."}
   val items=List(count){
    val id=d.readUTF();val kind=OrderedAudioEffects.Kind.valueOf(d.readUTF());val bypass=d.readBoolean();val mix=d.readInt()
    val length=d.readInt();require(length in 0..1024*1024 && length<=d.available()){ "The saved equaliser settings in this file are damaged. Nothing was changed." }
    val eqBytes=ByteArray(length);d.readFully(eqBytes);val eq=EqSnapshot.decode(eqBytes.toString(Charsets.UTF_8))
    val storedDynamics=DynamicsAudio.Parameters(DynamicsAudio.Kind.valueOf(d.readUTF()),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readBoolean(),d.readDouble(),d.readInt(),DynamicsAudio.Detector.valueOf(d.readUTF()),d.readDouble(),DynamicsAudio.DeessMode.valueOf(d.readUTF()),d.readDouble())
    val mappedOversampling=if(storedDynamics.oversampling<=2)1 else 8
    val dynamic=if(storedDynamics.oversampling==mappedOversampling) storedDynamics
     else if(storedDynamics.kind==DynamicsAudio.Kind.SATURATION) storedDynamics.copy(oversampling=mappedOversampling,notice="This saturation was saved with "+storedDynamics.oversampling+" times oversampling. It now uses "+(if(mappedOversampling==1)"oversampling off" else "eight times oversampling")+".")
     else storedDynamics.copy(oversampling=mappedOversampling)
    val click=ClickRepair.Parameters(d.readDouble(),d.readDouble(),d.readInt(),d.readInt())
    val hum=HumRepair.Parameters(d.readDouble(),d.readInt(),d.readDouble(),d.readInt())
    val interval=IntervalRepair.Parameters(d.readLong(),d.readLong(),IntervalRepair.Mode.valueOf(d.readUTF()),d.readInt(),d.readInt(),d.readInt(),d.readInt())
    val silero=SileroAudio.Parameters(d.readFloat(),d.readFloat(),d.readInt(),d.readInt(),d.readInt(),d.readDouble(),d.readInt(),d.readInt(),d.readInt())
    val gaps=GapShortening.Parameters(d.readDouble(),d.readInt(),d.readInt(),d.readInt(),d.readInt())
    val gain=d.readDouble();val mode=Normalization.Mode.valueOf(d.readUTF());val target=d.readDouble();val ceiling=if(d.readBoolean())d.readDouble()else null
    val start=d.readLong();val end=d.readLong();val df=if(version>=3)DeepFilterSettings(d.readFloat(),d.readBoolean(),d.readFloat(),d.readFloat(),d.readFloat(),d.readFloat())else DeepFilterSettings()
    val gate=if(version>=4)NoiseGateAudio.Parameters(d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble())else NoiseGateAudio.Parameters()
    val mb=if(version>=5){val low=d.readInt();val high=d.readInt();val slope=d.readInt();val bands=List(3){MultibandCompressor.Band(d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readBoolean(),d.readBoolean(),d.readBoolean())};MultibandCompressor.Parameters(low,high,slope,bands,DynamicsAudio.Detector.valueOf(d.readUTF()),d.readInt(),d.readInt(),d.readDouble(),d.readBoolean(),d.readBoolean(),d.readInt(),d.readInt(),d.readBoolean(),d.readDouble())}else MultibandCompressor.Parameters()
    val fade=if(version>=6)FileFade.Params(d.readInt(),d.readInt(),if(d.readBoolean())FileFade.Curve.EQUAL_POWER else FileFade.Curve.LINEAR)else FileFade.Params()
    val trimStart=if(version>=7)d.readLong() else 0L;val trimEnd=if(version>=7)d.readLong() else 0L
    val tempoPercent=if(version>=8)d.readInt() else 100;val pitchQuarters=if(version>=8)d.readInt() else 0;val keepPitch=if(version>=8)d.readBoolean() else true
    val balance=if(version>=9)d.readInt() else 0
    val crossfade=if(version>=10)CrossfadeAudio.Params(d.readLong(),d.readInt(),d.readBoolean()) else CrossfadeAudio.Params()
    val pan=if(version>=11){val rangeCount=d.readInt();require(rangeCount in 0..PanRangeMute.MAX_RANGES){"This file has a pan range count Studio Pro cannot read. Nothing was changed."}
     val ranges=List(rangeCount){PanRangeMute.Range(if(d.readBoolean())PanRangeMute.Side.RIGHT else PanRangeMute.Side.LEFT,d.readInt(),d.readInt(),d.readInt(),d.readBoolean())}
     PanRangeMute.Parameters(ranges,d.readInt(),d.readInt(),d.readInt())} else PanRangeMute.Parameters()
    fun target(extended:Boolean):Deesser.Target{
     val on=d.readBoolean();val freq=d.readDouble();val width=Deesser.Width.values()[d.readInt().also{require(it in 0..2){"The saved de-esser width is not one Studio Pro knows. Nothing was changed."}}]
     val thr=d.readDouble();val ratio=d.readDouble();val maxRed=d.readDouble();val attack=d.readDouble();val release=d.readDouble();val mix=d.readInt();val listen=d.readBoolean()
     if(!extended)return Deesser.Target(on,freq,width,thr,ratio,maxRed,attack,release,mix,listen)
     val det=Deesser.LevelDetector.values()[d.readInt().also{require(it in 0..1){"The saved de-esser detector is not one Studio Pro knows. Nothing was changed."}}]
     return Deesser.Target(on,freq,width,thr,ratio,maxRed,attack,release,mix,listen,det,d.readDouble(),d.readDouble(),d.readBoolean(),d.readBoolean())
    }
    val deess=if(version>=15){val sh=target(true);val sTarget=target(true);val mode=d.readInt();require(mode in 0..1){"The saved de-esser detection mode is not one Studio Pro knows. Nothing was changed."}
      val q=Deesser.Parameters(sh,sTarget,Deesser.Detect.values()[mode],d.readDouble(),d.readInt(),d.readBoolean(),d.readBoolean());q.validate();q}
     else if(version>=14){val sh=target(false);val sTarget=target(false);val mode=d.readInt();require(mode in 0..1){"The saved de-esser detection mode is not one Studio Pro knows. Nothing was changed."}
      val q=Deesser.Parameters(sh,sTarget,Deesser.Detect.values()[mode],d.readDouble(),d.readInt(),d.readBoolean(),d.readBoolean())
      val opened=if(kind==OrderedAudioEffects.Kind.DEESSER)q.copy(notice="De-esser opened from a file with 25 controls. Detector, hold, knee, release behaviour and make-up are now set for each target and start at peak, no hold, 6 decibels of knee, fixed release and no make-up.") else q
      opened.validate();opened}
     else if(version>=12){val old=Deesser.Legacy(d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),Deesser.Detect.valueOf(d.readUTF()),d.readBoolean(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readDouble(),d.readInt(),d.readBoolean(),d.readBoolean(),d.readBoolean(),d.readInt())
      if(kind==OrderedAudioEffects.Kind.DEESSER)Deesser.migrate(old).also{it.validate()} else Deesser.Parameters()}
     else if(kind==OrderedAudioEffects.Kind.DEESSER)Deesser.fromLegacy(dynamic) else Deesser.Parameters()
    val lim=if(version>=13){val q=Limiter.Parameters(d.readInt(),d.readDouble(),d.readBoolean(),d.readDouble(),d.readDouble(),d.readBoolean(),d.readDouble(),d.readInt(),d.readBoolean(),d.readInt(),d.readDouble(),d.readBoolean(),d.readBoolean(),d.readBoolean(),d.readInt(),d.readBoolean(),d.readInt());q.validate();q}
     else if(kind==OrderedAudioEffects.Kind.LIMITER)Limiter.fromLegacy(storedDynamics) else Limiter.Parameters()
    OrderedAudioEffects.Item(id,kind,bypass,mix,eq,dynamic,click,hum,interval,silero,gaps,gain,Normalization.Request(mode,target,ceiling),start,end,df,gate,mb,fade,trimStart,trimEnd,tempoPercent,pitchQuarters,keepPitch,balance,crossfade,pan,deess,lim)
   }
   require(d.read()==-1){"This file has extra data after the filter settings. Nothing was changed."}
   OrderedAudioEffects(items,bypass)
  }
 }
}
