package com.fathi.voicerecorder

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException

/** Local lossy Vorbis. Structural Ogg identification and EOS checks are not listening approval. */
internal object VorbisWavExport {
 interface Encoder:AutoCloseable {
  fun encode(samples:ShortArray,frames:Int)
  fun finish()
 }
 fun render(source:File,output:File,kbps:Int,cancelled:()->Boolean={false}) = renderWithEncoder(source,output,kbps,{file,rate,channels,bitrate->VorbisRuntime(file,rate,channels,bitrate)},cancelled)
 internal fun renderWithEncoder(source:File,output:File,kbps:Int,create:(File,Int,Int,Int)->Encoder,cancelled:()->Boolean={false}){
  fun checkCancel(){if(cancelled())throw CancellationException("Vorbis export cancelled")}
  checkCancel()
  require(!output.exists() && !Files.isSymbolicLink(output.toPath()) && output.canonicalFile!=source.canonicalFile)
  val snapshot=VerifiedWavSource.capture(source,cancelled);val info=snapshot.info;require(info.encoding==1 && info.bits==16 && info.channels in 1..2 && info.sampleRate in listOf(44100,48000) && kbps in listOf(64,96,128,160,192) && info.dataSize>0){"Vorbis needs a 16-bit PCM WAV at 44100 hertz or 48 kilohertz, mono or stereo, with a bitrate from 64 to 192 kilobits a second. Nothing is converted for you."}
  val original=snapshot.identity;val folder=Files.createTempDirectory(output.absoluteFile.parentFile.toPath(),".vorbis_").toFile();val temporary=File(folder,"stream.ogg")
  try{
   create(temporary,info.sampleRate,info.channels,kbps).use{encoder->RandomAccessFile(source,"r").use{input->input.seek(info.dataOffset);var remaining=info.dataSize/info.frameSize;val samples=ShortArray(4096*info.channels);while(remaining>0){if(cancelled())throw CancellationException("Vorbis export cancelled");val frames=minOf(remaining,4096).toInt();for(i in 0 until frames*info.channels)samples[i]=(input.readUnsignedByte() or (input.readUnsignedByte() shl 8)).toShort();encoder.encode(samples,frames);remaining-=frames};checkCancel();encoder.finish();checkCancel()}}
   RandomAccessFile(temporary,"rw").use{it.fd.sync()};VorbisStreamCheck.verify(temporary,info.sampleRate,info.channels,info.dataSize/info.frameSize,cancelled)
   check(DraftJournal.identity(source,cancelled)==original){"Vorbis source changed"};if(cancelled())throw CancellationException("Vorbis export cancelled");Files.move(temporary.toPath(),output.toPath())
  }finally{temporary.delete();folder.delete()}
 }
}

/** Bounded page walk: exact sequence/serial, identification, final granule and EOS. */
internal object VorbisStreamCheck {
 fun verify(file:File,rate:Int,channels:Int,frames:Long,cancelled:()->Boolean={false}){RandomAccessFile(file,"r").use{input->var sequence=0L;var serial:Long?=null;var ended=false
  fun u32(b:ByteArray,p:Int):Long=(0..3).sumOf{(b[p+it].toLong() and 255) shl (8*it)}
  while(input.filePointer<input.length()){if(cancelled())throw CancellationException("Vorbis verification cancelled");check(!ended);val h=ByteArray(27);input.readFully(h);check(h.copyOfRange(0,4).contentEquals(byteArrayOf(79,103,103,83)) && h[4].toInt()==0){"Invalid Ogg page"};check(u32(h,18)==sequence++);val id=u32(h,14);if(serial==null)serial=id else check(serial==id);val table=ByteArray(h[26].toInt() and 255);input.readFully(table);val body=ByteArray(table.sumOf{it.toInt() and 255});input.readFully(body)
   val expectedCrc=u32(h,22);for(i in 22..25)h[i]=0;var crc=0;for(bytes in listOf(h,table,body))for(byte in bytes){crc=crc xor ((byte.toInt() and 255) shl 24);repeat(8){crc=if(crc<0)(crc shl 1) xor 0x04c11db7 else crc shl 1}};check((crc.toLong() and 0xffffffffL)==expectedCrc){"Ogg page checksum mismatch"}
   if(sequence==1L){check(h[5].toInt() and 2!=0 && body.size>=30 && body[0].toInt()==1 && String(body,1,6,Charsets.US_ASCII)=="vorbis");check(body[11].toInt()==channels && u32(body,12)==rate.toLong())}
   if(h[5].toInt() and 4!=0){var granule=0L;for(i in 0..7)granule=granule or ((h[6+i].toLong() and 255) shl (8*i));check(granule==frames){"Vorbis final duration mismatch"};ended=true}
  };check(ended && sequence>=3){"Vorbis EOS missing"}
 }}
}
