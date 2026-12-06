package com.fathi.voicerecorder

import java.io.RandomAccessFile

/** Header length and physical length describe only fully committed frame-aligned PCM. */
internal object CaptureWavFinalization {
 fun finish(output:RandomAccessFile,committedBytes:Long,rate:Int,channels:Int,bits:Int) {
  val frame=channels*(bits/8)
  require(channels in 1..2 && bits in listOf(16,24,32) && committedBytes>=0 && committedBytes%frame==0L)
  // Validate every header constraint before truncating any uncommitted tail.
  require(rate in 8000..192000) { "Unsupported WAV output rate" }
  require(committedBytes <= 0xffffffffL-36-(committedBytes and 1L)) { "WAV reached the RIFF size limit" }
  require(output.length()>=44+committedBytes){"Committed capture audio is missing"}
  output.setLength(44+committedBytes);output.seek(44+committedBytes)
  if(committedBytes and 1L!=0L)output.write(0)
  WavIO.header(output,committedBytes,rate,channels,bits);output.fd.sync()
 }
}
