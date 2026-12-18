package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Single-source non-destructive arrangement. References decoded source frames, never rewrites input.
 * No silence, fades, overlap or gain: those need rendering and cannot be packet-copied blindly. */
internal data class AudioEditList(val sourceFrames:Long,val segments:List<Segment>){
 data class Segment(val from:Long,val frames:Long)
 init{require(sourceFrames>0 && segments.isNotEmpty() && segments.size<=10000);var sum=0L
  segments.forEach{require(it.from>=0 && it.from<sourceFrames && it.frames>0 && it.frames<=sourceFrames-it.from);sum=Math.addExact(sum,it.frames)}
 }
 val frames:Long get()=segments.fold(0L){a,b->Math.addExact(a,b.frames)}
 fun split(index:Int,offset:Long):AudioEditList{val item=segments[index];require(offset in 1 until item.frames){"The split point must be inside the segment, which is "+item.frames+" samples long"};return copy(segments=segments.take(index)+listOf(Segment(item.from,offset),Segment(item.from+offset,item.frames-offset))+segments.drop(index+1))}
 fun remove(index:Int):AudioEditList{require(index in segments.indices && segments.size>1){"Keep at least one audio segment"};return copy(segments=segments.filterIndexed{i,_->i!=index})}
 fun trim(index:Int,fromOffset:Long,untilOffset:Long):AudioEditList{val s=segments[index];require(fromOffset>=0 && untilOffset>fromOffset && untilOffset<=s.frames){"The trimmed part must start at the segment start or later and end inside it, which is "+s.frames+" samples long"};return copy(segments=segments.mapIndexed{i,value->if(i==index)Segment(s.from+fromOffset,untilOffset-fromOffset)else value})}
 fun move(index:Int,direction:Int):AudioEditList{require(direction in listOf(-1,1) && index in segments.indices && index+direction in segments.indices);val items=segments.toMutableList();java.util.Collections.swap(items,index,index+direction);return copy(segments=items)}
 fun duplicate(index:Int)=copy(segments=segments.take(index+1)+segments[index]+segments.drop(index+1))
 companion object{fun whole(frames:Long)=AudioEditList(frames,listOf(Segment(0,frames)))}
 fun render(input:File,output:File,cancelled:()->Boolean={false}){
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && input.canonicalFile!=output.canonicalFile)
  val source=VerifiedWavSource.capture(input,cancelled);val info=source.info
  require(info.encoding==3 && info.bits==32 && info.dataSize/info.frameSize==sourceFrames){"Edit-list source format or frame count changed"}
  require(frames<=(0xffffffffL-36)/info.frameSize){"Edited output exceeds RIFF limit"}
  val temp=File.createTempFile(".editlist_",".wav.part",output.absoluteFile.parentFile)
  try{
   RandomAccessFile(input,"r").use{audio->RandomAccessFile(temp,"rw").use{out->out.write(ByteArray(44));val buffer=ByteArray(65536/info.frameSize*info.frameSize)
    for(segment in segments){audio.seek(info.dataOffset+segment.from*info.frameSize);var bytes=segment.frames*info.frameSize
     while(bytes>0){if(cancelled())throw CancellationException("Edit-list preview cancelled");val n=minOf(bytes,buffer.size.toLong()).toInt();audio.readFully(buffer,0,n);out.write(buffer,0,n);bytes-=n}
    };WavIO.header(out,frames*info.frameSize,info.sampleRate,info.channels,32);out.fd.sync()
   }}
   check(DraftJournal.identity(input,cancelled)==source.identity){"Edit-list source changed"};if(cancelled())throw CancellationException("Edit-list preview cancelled")
   Files.move(temp.toPath(),output.toPath())
  }finally{temp.delete()}
 }
}

/** Versioned bounded project decisions over one original. No temporary paths/audio serialized. */
internal object AudioEditListFile {
 data class Decisions(val original:DraftJournal.Identity,val rate:Int,val channels:Int,val edits:AudioEditList,val filters:OrderedAudioEffects){init{require(rate in 8000..192000 && channels in 1..2 && original.length>0 && original.path.length<=8192 && original.path.startsWith('/') && original.sha256.matches(Regex("[0-9a-f]{64}")))}}
 private const val MAX=10*1024*1024
 fun encode(value:Decisions):ByteArray=ByteArrayOutputStream().also{bytes->DataOutputStream(bytes).use{o->
  o.writeInt(0x56454431);o.writeInt(1);o.writeUTF(value.original.path);o.writeLong(value.original.length);o.writeUTF(value.original.sha256)
  o.writeInt(value.rate);o.writeInt(value.channels);o.writeLong(value.edits.sourceFrames);o.writeInt(value.edits.segments.size)
  value.edits.segments.forEach{o.writeLong(it.from);o.writeLong(it.frames)}
  val effects=OrderedEffectsFile.encode(value.filters);o.writeInt(effects.size);o.write(effects)
 }}.toByteArray().also{require(it.size<=MAX)}
 fun decode(bytes:ByteArray):Decisions{require(bytes.size<=MAX);return DataInputStream(ByteArrayInputStream(bytes)).use{d->
  require(d.readInt()==0x56454431 && d.readInt()==1){"Unsupported audio edit decisions"}
  val identity=DraftJournal.Identity(d.readUTF(),d.readLong(),d.readUTF());val rate=d.readInt();val channels=d.readInt();val frames=d.readLong();val n=d.readInt();require(n in 1..10000 && n.toLong()*16<=d.available())
  val plan=AudioEditList(frames,List(n){AudioEditList.Segment(d.readLong(),d.readLong())});val length=d.readInt();require(length in 0..8*1024*1024 && length<=d.available());val effects=ByteArray(length);d.readFully(effects);require(d.read()==-1)
  Decisions(identity,rate,channels,plan,OrderedEffectsFile.decode(effects))
 }}
 fun saveNew(value:Decisions,destination:File){require(!destination.exists() && !Files.isSymbolicLink(destination.toPath()));val bytes=encode(value);val temp=File.createTempFile(".audio_decisions_",".part",destination.absoluteFile.parentFile)
  try{FileOutputStream(temp).use{it.write(bytes);it.fd.sync()};Files.move(temp.toPath(),destination.toPath())}finally{temp.delete()}
 }
 fun read(file:File):Decisions{require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length() in 1..MAX.toLong());return decode(file.inputStream().use{input->val out=ByteArrayOutputStream();val b=ByteArray(8192);while(true){val n=input.read(b);if(n<0)break;require(n<=MAX-out.size());out.write(b,0,n)};out.toByteArray()})}
}
