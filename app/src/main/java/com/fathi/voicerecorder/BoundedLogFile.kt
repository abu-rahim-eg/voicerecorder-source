package com.fathi.voicerecorder
import java.io.File

/** At most one previous segment plus the current bounded segment. */
internal class BoundedLogFile(private val file: File, private val limit: Long = 512 * 1024) {
 @Synchronized fun append(line: String) {
  val value=line.take(4096)+"\n"
  if(file.exists() && file.length()+value.toByteArray(Charsets.UTF_8).size>limit) {
   val previous=File(file.parentFile,file.name+".previous")
   val removed=!previous.exists() || previous.delete()
   val rotated=removed && file.renameTo(previous)
   // A log that cannot rotate still has to keep working: start this segment again instead of losing every later line.
   if(!rotated) runCatching { file.writeText("") }
  }
  file.appendText(value,Charsets.UTF_8)
 }
 @Synchronized fun clear() { file.writeText("");File(file.parentFile,file.name+".previous").delete() }
 @Synchronized fun recentLines():List<String> {
  require(limit in 1..16L*1024*1024)
  fun tail(segment:File):List<String> {
   if(!segment.isFile)return emptyList()
   return java.io.RandomAccessFile(segment,"r").use{input->
    val end=input.length();val start=(end-limit).coerceAtLeast(0);input.seek(start)
    // Drop an incomplete first line, including any partial UTF-8 code point.
    if(start>0){while(input.filePointer<end && input.read()!=10){}}
    val count=minOf(limit,end-input.filePointer).toInt();val bytes=ByteArray(count);input.readFully(bytes)
    bytes.toString(Charsets.UTF_8).lineSequence().filter{it.isNotEmpty()}.toList().takeLast(1000)
   }
  }
  return (tail(File(file.parentFile,file.name+".previous"))+tail(file)).takeLast(1000)
 }
}
