package com.fathi.voicerecorder
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.io.File
class BoundedLogFileTest {
 @Test fun rotatesAndClearsBothSegments() {
  val file=Files.createTempDirectory("logs").resolve("app.log").toFile();val log=BoundedLogFile(file,100)
  repeat(20) { log.append("event"+it+"x".repeat(20)) }
  assertTrue(file.length()<=100);assertTrue(File(file.parentFile,"app.log.previous").length()<=100)
  assertTrue(log.recentLines().last().startsWith("event19"));log.clear();assertTrue(log.recentLines().isEmpty())
 }
 @Test fun oversizedPriorLogReadsOnlyBoundedCompleteTailLines(){
  val root=Files.createTempDirectory("logs-large").toFile();val file=File(root,"app.log")
  try{
   file.writeText("x".repeat(100000)+"\nlast1\nlast2\n")
   assertEquals(listOf("last1","last2"),BoundedLogFile(file,32).recentLines())
   assertEquals(100013L,file.length())
  }finally{root.deleteRecursively()}
 }
 @Test fun veryLongIncompleteTailDoesNotAllocateWholeLegacyFile(){
  val root=Files.createTempDirectory("logs-long").toFile();val file=File(root,"app.log")
  try{file.writeText("x".repeat(100000));assertTrue(BoundedLogFile(file,32).recentLines().isEmpty());assertEquals(100000L,file.length())}finally{root.deleteRecursively()}
 }
 @Test fun aLogThatCannotRotateStillKeepsWriting(){
  val root=Files.createTempDirectory("logs-blocked").toFile();val file=File(root,"app.log")
  try{
   val previous=File(root,"app.log.previous")
   assertTrue(previous.mkdir());File(previous,"keep").writeText("x")
   val log=BoundedLogFile(file,60)
   repeat(10){log.append("event"+it+"y".repeat(20))}
   assertTrue("the newest line must still be written when rotation is impossible",log.recentLines().last().startsWith("event9"))
  }finally{root.deleteRecursively()}
 }

}
