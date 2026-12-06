package com.fathi.voicerecorder

import java.io.DataInputStream
import java.io.InputStream

/** Bounded native FLAC metadata inspection. Declared count is not proof of decoded PCM. */
internal object FlacStreamInfo {
 data class Info(val rate:Int,val channels:Int,val bits:Int,val declaredFrames:Long,val pcmMd5:String,val metadataBytes:Int)
 fun read(stream:InputStream):Info {
  val input=DataInputStream(stream)
  require(input.readInt()==0x664c6143){"Expected native FLAC marker"}
  var consumed=4;var first=true;var result:Info?=null
  while(true){
   require(consumed<=1024*1024-4){"FLAC metadata exceeds inspection bound"}
   val tag=input.readUnsignedByte();val type=tag and 127
   val size=(input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 8) or input.readUnsignedByte()
   consumed+=4;require(size<=1024*1024-consumed && type!=127){"Invalid or oversized FLAC metadata"}
   if(first){
    require(type==0 && size==34){"First FLAC block must be STREAMINFO"}
    val bytes=ByteArray(34);input.readFully(bytes)
    val packed=(10..17).fold(0L){value,index->(value shl 8) or (bytes[index].toLong() and 255)}
    val rate=(packed ushr 44).toInt();val channels=((packed ushr 41) and 7).toInt()+1;val bits=((packed ushr 36) and 31).toInt()+1
    require(rate in 1..655350 && bits in 4..32){"Invalid FLAC stream format"}
    result=Info(rate,channels,bits,packed and 0xfffffffffL,bytes.copyOfRange(18,34).joinToString(""){"%02x".format(it)},0)
   }else{
    require(type!=0){"Duplicate STREAMINFO"}
    val scratch=ByteArray(4096);var remaining=size
    while(remaining>0){val count=minOf(remaining,scratch.size);input.readFully(scratch,0,count);remaining-=count}
   }
   consumed+=size;first=false
   if(tag and 128!=0)return requireNotNull(result).copy(metadataBytes=consumed)
  }
 }
}
