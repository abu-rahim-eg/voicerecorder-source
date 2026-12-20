package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files

/** Versioned edit decisions, never embedded audio. New-file publication only, no overwrite. */
internal object MultitrackProjectFile {
 private const val MAGIC=0x56524d31
 private const val MAX_BYTES=16*1024*1024
 fun encode(project:MultitrackProject):ByteArray {
  project.validate()
  val bytes=object:ByteArrayOutputStream() {
   override fun write(value:Int) {require(size()<MAX_BYTES) {"This project is too large to save. It went past the size limit."};super.write(value)}
   override fun write(data:ByteArray,offset:Int,length:Int) {require(length<=MAX_BYTES-size()) {"This project is too large to save. It went past the size limit."};super.write(data,offset,length)}
  }
  DataOutputStream(bytes).use {out->
   val hasPair=project.mixStartFrame!=0L || project.mixEndFrame!=0L
   // 13 carries the pair as well as the per-track ripple, so a 13 always writes the ripple bytes too.
   val version=when{hasPair->13;project.tracks.any{it.ripple!=null}->12;else->11}
   out.writeInt(MAGIC);out.writeInt(version);out.writeUTF(project.name);out.writeInt(project.rate);out.writeDouble(project.masterGainDb)
   out.writeInt(project.sources.size)
   for(s in project.sources) {out.writeUTF(s.id);out.writeUTF(s.reference);out.writeLong(s.frames);out.writeInt(s.rate);out.writeInt(s.channels);out.writeBoolean(s.identity!=null);s.identity?.let{out.writeLong(it.bytes);out.writeUTF(it.sha256)}}
   out.writeInt(project.tracks.size)
   for(t in project.tracks) {
    out.writeUTF(t.id);out.writeUTF(t.name);out.writeDouble(t.gainDb);out.writeDouble(t.pan);out.writeBoolean(t.muted);out.writeBoolean(t.solo);out.writeInt(t.clips.size)
    for(c in t.clips) {out.writeUTF(c.id);out.writeUTF(c.sourceId);out.writeLong(c.sourceStart);out.writeLong(c.frames);out.writeLong(c.position);out.writeDouble(c.gainDb);out.writeBoolean(c.muted)}
   }
   fun snapshot(value:EqSnapshot) {val data=value.encode().toByteArray(Charsets.UTF_8);out.writeInt(data.size);out.write(data)}
   fun routes(values:Map<String,EqSnapshot>) {out.writeInt(values.size);for((id,value) in values.toSortedMap()){out.writeUTF(id);snapshot(value)}}
   routes(project.eq.clips);routes(project.eq.tracks);out.writeBoolean(project.eq.master!=null);project.eq.master?.let{snapshot(it)}
   fun filters(value:OrderedAudioEffects){val data=OrderedEffectsFile.encode(value);out.writeInt(data.size);out.write(data)}
   fun filterRoutes(values:Map<String,OrderedAudioEffects>){out.writeInt(values.size);for((id,value)in values.toSortedMap()){out.writeUTF(id);filters(value)}}
   filterRoutes(project.effects.clips);filterRoutes(project.effects.tracks);filters(project.effects.master)
   val faded=project.tracks.flatMap{it.clips}.filter{it.fadeInFrames!=0L || it.fadeOutFrames!=0L || it.fadeCurve!=ClipFades.Curve.LINEAR}
   out.writeInt(faded.size);for(clip in faded){out.writeUTF(clip.id);out.writeLong(clip.fadeInFrames);out.writeLong(clip.fadeOutFrames);out.writeUTF(clip.fadeCurve.name)}
   val custom=project.tracks.filter{it.quick!=null}
   out.writeInt(custom.size);for(t in custom){out.writeUTF(t.id);out.writeUTF(QuickFilters.encode(t.quick!!))}
   out.writeByte(project.ripple.ordinal)
   out.writeInt(project.duckRules.size)
   for(r in project.duckRules){
    out.writeUTF(r.id);out.writeUTF(r.name);out.writeBoolean(r.enabled)
    out.writeInt(r.triggers.size);for(t in r.triggers)out.writeUTF(t)
    out.writeInt(r.targets.size);for(t in r.targets){out.writeUTF(t.trackId);out.writeDouble(t.amountDb)}
    val q=r.params;out.writeDouble(q.amountDb);out.writeDouble(q.thresholdDb);out.writeInt(q.attackMs);out.writeInt(q.holdMs);out.writeInt(q.releaseMs);out.writeInt(q.lookAheadMs)
    out.writeInt(q.ignoreShortMs);out.writeInt(q.sentenceHoldMs);out.writeDouble(q.musicFloorDb);out.writeBoolean(q.ratioMode);out.writeDouble(q.ratio);out.writeByte(q.curve.ordinal)
   }
   out.writeInt(project.groups.size);for(g in project.groups){out.writeUTF(g.id);out.writeUTF(g.name);out.writeInt(g.trackIds.size);for(t in g.trackIds)out.writeUTF(t)}
   val routed=project.tracks.filter{it.sends.isNotEmpty() || !it.toMaster}
   out.writeInt(routed.size);for(t in routed){out.writeUTF(t.id);out.writeBoolean(t.toMaster);out.writeInt(t.sends.size);for(x in t.sends){out.writeUTF(x.targetId);out.writeDouble(x.levelDb)}}
   out.writeByte(project.duckCombine.ordinal);out.writeInt(project.autoFadeInMs);out.writeInt(project.autoFadeOutMs)
   for(r in project.duckRules){
    out.writeBoolean(r.voiceFocus);out.writeBoolean(r.bandLimited);out.writeDouble(r.wet)
    out.writeInt(r.manual.size);for(m in r.manual){out.writeLong(m.ms);out.writeDouble(m.db)}
    for(t in r.targets){
     out.writeInt(t.attackMs ?: -1);out.writeInt(t.releaseMs ?: -1);out.writeDouble(t.ratio ?: -1.0);out.writeDouble(t.floorDb ?: 1.0)
    }
   }
   if(version>=12)for(t in project.tracks)out.writeByte(when(t.ripple){null->0;true->1;false->2})
   if(version>=13){out.writeLong(project.mixStartFrame);out.writeLong(project.mixEndFrame)}
  }
  return bytes.toByteArray().also {require(it.size<=MAX_BYTES) {"This project is too large to save. It went past the size limit."}}
 }
 fun decode(input:InputStream):MultitrackProject {
  // Bound actual bytes, not metadata supplied by a file or document provider.
  val bytes=ByteArrayOutputStream();val buffer=ByteArray(8192)
  while(true) {
   val n=input.read(buffer,0,minOf(buffer.size,MAX_BYTES+1-bytes.size()))
   if(n<0)break
   if(n==0) {val single=input.read();if(single<0)break;bytes.write(single)} else bytes.write(buffer,0,n)
   require(bytes.size()<=MAX_BYTES) {"This project is too large to save. It went past the size limit."}
  }
  return DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use {d->
   require(d.readInt()==MAGIC) {"This file is not a multitrack project. Nothing was changed."}
   val version=d.readInt();require(version in 1..13) {"This file is not a multitrack project. Nothing was changed."}
   val name=d.readUTF();val rate=d.readInt();val master=d.readDouble()
   fun count(limit:Int):Int=d.readInt().also {require(it in 0..limit) {"This project file is damaged: a count inside it is out of range. Nothing was changed."}}
   val sources=List(count(10000)) {
    val id=d.readUTF();val reference=d.readUTF();val frames=d.readLong();val sourceRate=d.readInt();val channels=d.readInt()
    val identity=if(version>=2 && d.readBoolean())MultitrackProject.ContentIdentity(d.readLong(),d.readUTF()) else null
    MultitrackProject.Source(id,reference,frames,sourceRate,channels,identity)
   }
   var totalClips=0
   var tracks=List(count(256)) {
    val id=d.readUTF();val label=d.readUTF();val gain=d.readDouble();val pan=d.readDouble();val muted=d.readBoolean();val solo=d.readBoolean()
    val n=count(10000-totalClips);totalClips+=n
    val clips=List(n) {MultitrackProject.Clip(d.readUTF(),d.readUTF(),d.readLong(),d.readLong(),d.readLong(),d.readDouble(),d.readBoolean())}
    MultitrackProject.Track(id,label,clips,gain,pan,muted,solo)
   }
   fun snapshot():EqSnapshot {
    val n=count(4*1024*1024);require(n<=d.available()) {"This project file is damaged: it ends too early. Nothing was changed."}
    val data=ByteArray(n);d.readFully(data);return EqSnapshot.decode(data.toString(Charsets.UTF_8))
   }
   fun routes(limit:Int):Map<String,EqSnapshot> {
    val values=linkedMapOf<String,EqSnapshot>()
    repeat(count(limit)){val id=d.readUTF();require(!values.containsKey(id)) {"This project file is damaged: the same EQ target appears twice. Nothing was changed."};values[id]=snapshot()}
    return values
   }
   val eq=if(version>=3)MultitrackEq(routes(10000),routes(256),if(d.readBoolean())snapshot()else null)else MultitrackEq()
   fun filters():OrderedAudioEffects {val n=count(8*1024*1024);require(n<=d.available()) {"This project file is damaged: its filter list is shorter than it says. Nothing was changed."};val data=ByteArray(n);d.readFully(data);return OrderedEffectsFile.decode(data)}
   fun filterRoutes(limit:Int):Map<String,OrderedAudioEffects>{val values=linkedMapOf<String,OrderedAudioEffects>();repeat(count(limit)){val id=d.readUTF();require(id !in values){"This project file is damaged: the same filter target appears twice. Nothing was changed."};values[id]=filters()};return values}
   val effects=if(version>=4)MultitrackEffects(filterRoutes(10000),filterRoutes(256),filters())else MultitrackEffects()
   if(version>=5){
    val fades=linkedMapOf<String,Triple<Long,Long,ClipFades.Curve>>()
    val ids=tracks.flatMap{it.clips}.map{it.id}.toSet()
    repeat(count(10000)){val id=d.readUTF();require(id in ids && id !in fades) {"This project file is damaged: a fade points at a clip that is not there. Nothing was changed."};fades[id]=Triple(d.readLong(),d.readLong(),ClipFades.Curve.valueOf(d.readUTF()))}
    tracks=tracks.map{t->t.copy(clips=t.clips.map{c->fades[c.id]?.let{c.copy(fadeInFrames=it.first,fadeOutFrames=it.second,fadeCurve=it.third)} ?: c})}
   }
   if(version>=6){
    val quick=linkedMapOf<String,List<OrderedAudioEffects.Kind>>()
    repeat(count(256)){val id=d.readUTF();require(tracks.any{it.id==id} && id !in quick) {"This project file is damaged: a quick filter list points at a track that is not there. Nothing was changed."};quick[id]=QuickFilters.decode(d.readUTF())}
    tracks=tracks.map{t->quick[t.id]?.let{t.copy(quick=it)} ?: t}
   }
   val ripple=if(version>=7){val o=d.readUnsignedByte();require(o in MultitrackEdits.Ripple.values().indices) {"This project file is damaged: a ripple setting is not one this version knows. Nothing was changed."};MultitrackEdits.Ripple.values()[o]}else MultitrackEdits.Ripple.ALL
   val duck=if(version>=9){List(count(DuckRules.MAX_RULES)){
    val id=d.readUTF();val name=d.readUTF();val on=d.readBoolean()
    val trig=List(count(256)){d.readUTF()};val tar=List(count(256)){DuckTarget(d.readUTF(),d.readDouble())}
    val params=DuckingEngine.Params(d.readDouble(),d.readDouble(),d.readInt(),d.readInt(),d.readInt(),d.readInt(),d.readInt(),d.readInt(),d.readDouble(),d.readBoolean(),d.readDouble(),
     DuckingEngine.Curve.values().getOrElse(d.readUnsignedByte()){throw IllegalArgumentException("This project file is damaged: a ducking curve is not one this version knows. Nothing was changed.")})
    DuckRule(id,name,trig,tar,params,on)}}else emptyList()
   val groups=if(version>=8){List(count(TrackGroups.MAX_GROUPS)){val id=d.readUTF();val name=d.readUTF();TrackGroup(id,name,List(count(256)){d.readUTF()})}}else emptyList()
   if(version>=10){
    val seen=HashSet<String>()
    repeat(count(256)){
     val id=d.readUTF();require(tracks.any{it.id==id} && seen.add(id)) {"This project file is damaged: a send points at a track that is not there. Nothing was changed."};val master=d.readBoolean()
     val sends=List(count(TrackSends.MAX_BUSES)){TrackSends.Send(d.readUTF(),d.readDouble())}
     tracks=tracks.map{t->if(t.id==id)t.copy(sends=sends,toMaster=master) else t}
    }
   }
   var combine=DuckCombine.MULTIPLY;var fadeIn=0;var fadeOut=0;var duckOut=duck
   if(version>=11){
    val c=d.readUnsignedByte();require(c in DuckCombine.values().indices) {"This project file is damaged: a ducking overlap setting is not one this version knows. Nothing was changed."};combine=DuckCombine.values()[c];fadeIn=d.readInt();fadeOut=d.readInt()
    duckOut=duck.map{r->
     val voice=d.readBoolean();val band=d.readBoolean();val wet=d.readDouble()
     val manual=List(count(DuckRules.MAX_MANUAL)){ManualPoint(d.readLong(),d.readDouble())}
     val targets=r.targets.map{t->
      val at=d.readInt();val re=d.readInt();val ra=d.readDouble();val fl=d.readDouble()
      t.copy(attackMs=if(at<0)null else at,releaseMs=if(re<0)null else re,ratio=if(ra<0)null else ra,floorDb=if(fl>0.0)null else fl)
     }
     r.copy(voiceFocus=voice,bandLimited=band,wet=wet,manual=manual,targets=targets)
    }
   }
   if(version>=12)tracks=tracks.map{t->val b=d.readUnsignedByte();require(b in 0..2){"This project file is damaged: a track ripple setting is not one this version knows. Nothing was changed."};t.copy(ripple=when(b){0->null;1->true;else->false})}
   // A project saved before this change has no pair stored, and opens with the whole project as its mix.
   val mixStart=if(version>=13)d.readLong() else 0L
   val mixEnd=if(version>=13)d.readLong() else 0L
   require(d.read()==-1) {"This project file is damaged: there is extra data after the end. Nothing was changed."}
   MultitrackProject(name,rate,sources,tracks,master,eq,effects,ripple,groups,duckOut,combine,fadeIn,fadeOut,mixStart,mixEnd)
  }
 }
 fun saveNew(project:MultitrackProject,destination:File) {
  val bytes=encode(project)
  require(!destination.exists() && !Files.isSymbolicLink(destination.toPath())) {"That file name is already used. Choose a new one."}
  TemporaryAudioFile.withFile(".project_",".part",destination.absoluteFile.parentFile) {temp->
   FileOutputStream(temp).use {it.write(bytes);it.fd.sync()}
   temp.inputStream().use {check(decode(it)==project) {"The project was written but did not read back the same. Nothing was kept."}}
   Files.move(temp.toPath(),destination.toPath())
  }
 }
}
