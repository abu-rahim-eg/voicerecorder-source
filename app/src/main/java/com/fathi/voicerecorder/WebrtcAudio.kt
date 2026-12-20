package com.fathi.voicerecorder
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CancellationException

/** NSx original PCM16 file path. Separate float WAV output, no conversion of source. */
internal object WebrtcAudio {
 fun render(source:File,output:File,policy:Int,cancelled:()->Boolean={false}) {
  require(!output.exists() && source.canonicalFile!=output.canonicalFile)
  val info=WavIO.read(source)
  require(info.encoding==1 && info.bits==16 && info.sampleRate in setOf(8000,16000)) {"The WebRTC noise suppressor needs the original PCM16 WAV at 8 kilohertz or 16 kilohertz, mono or stereo. Nothing is converted for you."}
  require(policy in 0..3)
  val frames=info.dataSize/info.frameSize
  require(frames>0 && frames*info.channels*4<=0xffffffffL-36)
  val identity=DraftJournal.identity(source,cancelled)
  if(cancelled())throw CancellationException("WebRTC cancelled")
  check(output.createNewFile()) {"WebRTC output already exists"}
  var complete=false
  try {
   DenoiseCaptureSession(info.sampleRate,info.channels,LiveDenoise(true,false,100,engine=LiveDenoise.Engine.WEBRTC_NSX,policy=policy)).use {session->
    RandomAccessFile(source,"r").use {input->RandomAccessFile(output,"rw").use {out->
     out.write(ByteArray(44));input.seek(info.dataOffset);var left=info.dataSize;var written=0L
     fun write(data:ByteArray){for(i in data.indices step 2){val value=((data[i].toInt() and 255) or (data[i+1].toInt() shl 8)).toShort();val bits=(value/32768f).toBits();repeat(4){out.write(bits ushr (it*8))}};written+=data.size/info.frameSize}
     while(left>0){if(cancelled())throw CancellationException("WebRTC cancelled");val bytes=ByteArray(minOf(left,2048L*info.frameSize).toInt());input.readFully(bytes);left-=bytes.size;write(session.process(bytes))}
     if(cancelled())throw CancellationException("WebRTC cancelled")
     write(session.finish());check(written==frames);WavIO.header(out,frames*info.channels*4,info.sampleRate,info.channels,32);out.fd.sync()
    }}
   }
   check(DraftJournal.identity(source,cancelled)==identity){"WebRTC source changed"}
   if(cancelled())throw CancellationException("WebRTC cancelled")
   complete=true
  }finally{if(!complete)output.delete()}
 }
}
