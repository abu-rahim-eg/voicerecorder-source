package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Atomic bounded decision-only history. No audio, model state, filters or automatic relinking. */
internal object AudioArrangementJournal {
 const val MAX_BYTES=8*1024*1024
 val TOTAL_BYTES:Long get()=AppLimits.get(AppLimits.Key.UNDO_TOTAL_MB)*1024L*1024
 val MAX_PROJECTS:Int get()=AppLimits.get(AppLimits.Key.UNDO_PROJECTS)
 data class Source(val original:DraftJournal.Identity,val rate:Int,val channels:Int,val frames:Long){
  init{AudioEditListFile.Decisions(original,rate,channels,AudioEditList.whole(frames),OrderedAudioEffects())}
 }
 private fun root(base:File):File=File(base,"audio_arrangement_history").apply{require(!Files.isSymbolicLink(toPath()));check(isDirectory || mkdirs())}
 private fun key(source:Source):String=MessageDigest.getInstance("SHA-256").digest(AudioEditListFile.encode(AudioEditListFile.Decisions(source.original,source.rate,source.channels,AudioEditList.whole(source.frames),OrderedAudioEffects()))).joinToString(""){"%02x".format(it)}
 private fun target(base:File,source:Source)=File(root(base),key(source)+".vah")
 fun encode(source:Source,history:AudioArrangementHistory.Snapshot):ByteArray {
  AudioArrangementHistory.restore(history)
  require(history.current.plan.sourceFrames==source.frames)
  val bytes=ByteArrayOutputStream()
  DataOutputStream(bytes).use{o->
   o.writeInt(0x56414831);o.writeInt(1)
   val header=AudioEditListFile.encode(AudioEditListFile.Decisions(source.original,source.rate,source.channels,AudioEditList.whole(source.frames),OrderedAudioEffects()))
   o.writeInt(header.size);o.write(header);o.writeInt(history.capacity)
   fun state(s:AudioArrangementHistory.State){o.writeInt(s.selected);o.writeInt(s.plan.segments.size);s.plan.segments.forEach{o.writeLong(it.from);o.writeLong(it.frames)};require(bytes.size()<=MAX_BYTES){"History exceeds 8 MiB; edit not committed"}}
   state(history.current);o.writeInt(history.past.size);history.past.forEach{state(it)};o.writeInt(history.future.size);history.future.forEach{state(it)}
  }
  return bytes.toByteArray().also{require(it.size<=MAX_BYTES){"History exceeds 8 MiB; edit not committed"}}
 }
 fun decode(source:Source,bytes:ByteArray):AudioArrangementHistory.Snapshot {
  require(bytes.size in 1..MAX_BYTES)
  return DataInputStream(ByteArrayInputStream(bytes)).use{d->
   require(d.readInt()==0x56414831 && d.readInt()==1){"Unsupported arrangement history"}
   val n=d.readInt();require(n in 1..MAX_BYTES && n<=d.available());val header=ByteArray(n);d.readFully(header)
   val saved=AudioEditListFile.decode(header)
   require(saved.original==source.original && saved.rate==source.rate && saved.channels==source.channels && saved.edits==AudioEditList.whole(source.frames) && saved.filters==OrderedAudioEffects()){"History source does not match; no automatic relinking"}
   val capacity=d.readInt();require(capacity in 1..100)
   fun state():AudioArrangementHistory.State {val selected=d.readInt();val count=d.readInt();require(count in 1..10000 && count.toLong()*16<=d.available());return AudioArrangementHistory.State(AudioEditList(source.frames,List(count){AudioEditList.Segment(d.readLong(),d.readLong())}),selected)}
   val current=state();val pastCount=d.readInt();require(pastCount in 0..capacity);val past=List(pastCount){state()};val futureCount=d.readInt();require(futureCount in 0..capacity-pastCount);val future=List(futureCount){state()};require(d.read()==-1)
   AudioArrangementHistory.Snapshot(current,past,future,capacity).also{AudioArrangementHistory.restore(it)}
  }
 }
 @Synchronized fun load(base:File,source:Source):AudioArrangementHistory.Snapshot? {
  val file=target(base,source);if(!file.exists()){require(!Files.isSymbolicLink(file.toPath()));return null}
  require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length() in 1..MAX_BYTES.toLong())
  return decode(source,file.inputStream().use{input->val out=ByteArrayOutputStream();val b=ByteArray(8192);while(true){val n=input.read(b);if(n<0)break;require(n<=MAX_BYTES-out.size());out.write(b,0,n)};out.toByteArray()})
 }
 @Synchronized fun save(base:File,source:Source,history:AudioArrangementHistory.Snapshot,expected:AudioArrangementHistory.Snapshot?=null,checkExisting:Boolean=false){
  if(checkExisting)check(load(base,source)==expected){"Draft changed in another window; close and reopen before editing"}
  val bytes=encode(source,history);val file=target(base,source);require(!Files.isSymbolicLink(file.toPath()))
  val files=file.parentFile!!.listFiles() ?: error("Cannot inspect arrangement history storage")
  val journals=files.filter{it.extension=="vah"};journals.forEach{require(it.isFile && !Files.isSymbolicLink(it.toPath()))}
  require(file.exists() || journals.size<MAX_PROJECTS){"History project limit 64 reached; nothing deleted"}
  val used=journals.filter{it!=file}.fold(0L){a,f->Math.addExact(a,f.length())}
  require(used<=TOTAL_BYTES && bytes.size<=TOTAL_BYTES-used){"History storage limit 64 MiB reached; nothing deleted"}
  AudioStorageBudget.requireFree(file.parentFile!!.usableSpace,bytes.size.toLong())
  val temp=File.createTempFile(".history_",".pending",file.parentFile)
  try{FileOutputStream(temp).use{it.write(bytes);it.fd.sync()};Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}finally{temp.delete()}
 }
}
