package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** Renders one project slice with its filters to interleaved stereo float, using the same offline path as the mixed
 * render, so live filtered sound matches the render. The temporary WAV is removed straight away. */
internal object LiveFilterRenderer {
 fun create(context:Context,opener:MultitrackSourceAccess.Opener,workDir:File):(MultitrackProject,Int)->FloatArray = { slice,frames->
  workDir.mkdirs()
  val out=File(workDir,"slice_"+UUID.randomUUID()+".wav")
  try{
   MultitrackEffectsRender.renderIn(context,workDir,slice,out,opener)
   val info=WavIO.read(out)
   require(info.bits==32 && info.channels==2){"Unexpected chunk format"}
   val have=(info.dataSize/info.frameSize).coerceAtMost(frames.toLong()).toInt()
   val result=FloatArray(frames*2)
   RandomAccessFile(out,"r").use{f->
    f.seek(info.dataOffset);val bytes=ByteArray(have*8);f.readFully(bytes)
    ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(result,0,have*2)
   }
   result
  }finally{out.delete()}
 }
}
