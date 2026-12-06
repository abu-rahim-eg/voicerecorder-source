package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
/** Non-destructive split of a float WAV at silence landmarks into separate numbered WAV copies. Original is never edited. Silence detection is amplitude based, not sentence detection. */
internal object LandmarkSplit {
 data class Segment(val startFrame:Long,val endFrame:Long)
 /** Sound spans between the silence runs. Silence runs themselves are not written. */
 fun segments(index:WaveformLandmarkList.Index):List<Segment>{
  val silences=index.landmarks.filter{it.type==WaveformLandmarkList.Type.SILENCE}.sortedBy{it.frame};val out=ArrayList<Segment>();var prev=0L
  for(s in silences){if(s.frame>prev)out+=Segment(prev,s.frame);prev=maxOf(prev,s.frame+s.silenceFrames)}
  if(prev<index.totalFrames)out+=Segment(prev,index.totalFrames);return out}
 fun name(base:String,number:Int,count:Int)=base+"-"+number.toString().padStart(maxOf(3,count.toString().length),'0')+".wav"
 fun split(file:File,index:WaveformLandmarkList.Index,outDir:File,base:String,cancelled:()->Boolean={false}):List<File>{
  require(base.isNotBlank() && base.none{it=='/'||it=='\\'||it.code<32}){"Invalid base name"}
  val source=VerifiedWavSource.capture(file,cancelled);val info=source.info;require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Split needs nonempty float WAV"}
  require(info.dataSize/info.frameSize==index.totalFrames && info.sampleRate==index.rate){"Landmark list does not match this file"}
  val parts=segments(index);check(index.landmarks.any{it.type==WaveformLandmarkList.Type.SILENCE}){"No silences found with these settings"};check(parts.isNotEmpty()){"No sound between silences"}
  check(outDir.isDirectory || outDir.mkdirs()){"Cannot create output folder"}
  val targets=parts.indices.map{File(outDir,name(base,it+1,parts.size))};check(targets.none{it.exists()}){"Output name already exists, nothing was written"}
  val temps=ArrayList<File>();val done=ArrayList<File>()
  try{
   RandomAccessFile(file,"r").use{input->parts.forEachIndexed{k,p->
    val temp=File(outDir,targets[k].name+".part");temps+=temp;check(!temp.exists()){"Temporary output exists"}
    RandomAccessFile(temp,"rw").use{o->o.write(ByteArray(44));input.seek(info.dataOffset+p.startFrame*info.frameSize);var left=(p.endFrame-p.startFrame)*info.frameSize;val buf=ByteArray(65536-65536%info.frameSize)
     while(left>0){if(cancelled())throw CancellationException("Split cancelled");val n=minOf(left,buf.size.toLong()).toInt();input.readFully(buf,0,n);o.write(buf,0,n);left-=n}
     WavIO.header(o,(p.endFrame-p.startFrame)*info.frameSize,info.sampleRate,info.channels,32);o.fd.sync()}}}
   check(DraftJournal.identity(file,cancelled)==source.identity){"Split input changed"}
   temps.forEachIndexed{k,t->Files.move(t.toPath(),targets[k].toPath());done+=targets[k]}
   return done
  }catch(e:Throwable){temps.forEach{it.delete()};done.forEach{it.delete()};throw e}
 }
}
