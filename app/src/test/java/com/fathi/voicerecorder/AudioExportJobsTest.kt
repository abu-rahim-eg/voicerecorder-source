package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.concurrent.CancellationException
class AudioExportJobsTest {
 private fun run(action:(File,File,File)->Unit){val root=Files.createTempDirectory("exportjobs").toFile();try{val input=File(root,"input.wav");RandomAccessFile(input,"rw").use{o->o.write(ByteArray(44));repeat(100){o.writeInt(Integer.reverseBytes(.25f.toBits()))};WavIO.header(o,400,48000,1,32)};val base=File(root,"private").apply{mkdir()};action(root,input,base)}finally{root.deleteRecursively()}}
 private fun job(root:File,input:File,base:File)=AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"output.wav"),"WAV",128)
 private fun copy(input:File,out:File,cancel:()->Boolean){VerifiedAudioCopy.save(input,DraftJournal.identity(input,cancel),out,cancelled=cancel)}
 @Test fun frozenJobSurvivesEditorCleanupAndPublishesExactBytes()=run{root,input,base->val j=job(root,input,base);val frozen=File(j.input.path);assertNotEquals(input.canonicalPath,frozen.canonicalPath);val done=AudioExportJobs.execute(j,{false},{},::copy);assertEquals(AudioExportJobs.State.COMPLETE,done.state);assertArrayEquals(input.readBytes(),File(j.destination).readBytes());assertEquals(done,AudioExportJobs.read(j.directory));assertFalse(File(j.directory,"encoded.part").exists())}
 @Test fun cancellationNeverPublishesAndRetryStartsFromFrozenInput()=run{root,input,base->val j=job(root,input,base);var stop=false;try{AudioExportJobs.execute(j,{stop},{}){a,b,c->copy(a,b,c);stop=true};fail()}catch(_:CancellationException){};assertFalse(File(j.destination).exists());val cancelled=AudioExportJobs.read(j.directory);assertEquals(AudioExportJobs.State.CANCELLED,cancelled.state);val done=AudioExportJobs.execute(cancelled,{false},{},::copy);assertEquals(AudioExportJobs.State.COMPLETE,done.state)}
 @Test fun failureCleansPartialAndNeverReplacesExistingOutput()=run{root,input,base->val j=job(root,input,base);try{AudioExportJobs.execute(j,{false},{}){_,out,_->out.writeText("partial");error("encoder stopped")};fail()}catch(_:IllegalStateException){};assertFalse(File(j.destination).exists());assertFalse(File(j.directory,"encoded.part").exists());File(j.destination).writeText("keep");try{AudioExportJobs.execute(AudioExportJobs.read(j.directory),{false},{},::copy);fail()}catch(_:IllegalStateException){};assertEquals("keep",File(j.destination).readText())}
 @Test fun originalMutationAndFrozenCorruptionRefuseCommit()=run{root,input,base->val j=job(root,input,base);input.appendBytes(byteArrayOf(0));try{AudioExportJobs.execute(j,{false},{},::copy);fail()}catch(_:IllegalStateException){};assertFalse(File(j.destination).exists())}
 @Test fun matchingPublishedResultRecoveredWithoutSecondEncode()=run{root,input,base->val j=job(root,input,base);val done=AudioExportJobs.execute(j,{false},{},::copy);val interrupted=done.copy(state=AudioExportJobs.State.RUNNING);AudioExportJobs.write(interrupted);val recovered=AudioExportJobs.execute(interrupted,{false},{}){_,_,_->fail("must not encode twice")};assertEquals(AudioExportJobs.State.COMPLETE,recovered.state)}
 @Test fun capNeverDeletesJobsAndRemovalDoesNotDeleteRecording()=run{root,input,base->val a=job(root,input,base);repeat(2){AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"out$it.wav"),"WAV",128)};try{AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"extra.wav"),"WAV",128);fail()}catch(_:IllegalArgumentException){};assertEquals(3,AudioExportJobs.list(base).size);val done=AudioExportJobs.execute(a,{false},{},::copy);AudioExportJobs.remove(done);assertTrue(File(a.destination).exists());assertTrue(input.exists());assertEquals(2,AudioExportJobs.list(base).size)}
 @Test fun changedFrozenBytesRefused()=run{root,input,base->val j=job(root,input,base);File(j.input.path).appendBytes(byteArrayOf(0));try{AudioExportJobs.execute(j,{false},{},::copy);fail()}catch(_:IllegalStateException){};assertFalse(File(j.destination).exists())}
 @Test fun cancelAtPublicationMilestoneLeavesNoDestination()=run{root,input,base->val j=job(root,input,base);var cancel=false;try{AudioExportJobs.execute(j,{cancel},{if(it.contains("Publishing"))cancel=true},::copy);fail()}catch(_:CancellationException){};assertFalse(File(j.destination).exists());assertTrue(root.listFiles()!!.none{it.name.endsWith(".part")})}
 @Test fun lateCancellationDoesNotDeleteCommittedRecording()=run{root,input,base->val j=job(root,input,base);val done=AudioExportJobs.execute(j,{false},{},::copy);val before=File(done.destination).readBytes();try{AudioExportJobs.execute(done,{true},{},::copy);fail()}catch(_:CancellationException){};assertArrayEquals(before,File(done.destination).readBytes())}
 @Test fun durableIntegerWavFormatsUseRealRenderersAndPersistChoice()=run{root,input,base->for(format in listOf(FrozenFileExport.Format.WAV24,FrozenFileExport.Format.WAV16)){
  val j=AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,format.name+".wav"),format.name,5)
  assertEquals(format.name,AudioExportJobs.read(j.directory).codec)
  val done=AudioExportJobs.execute(j,{false},{}){a,b,c->FrozenFileExport.render(a,b,format,5,j.directory,c)}
  assertEquals(if(format==FrozenFileExport.Format.WAV24)24 else 16,WavIO.read(File(done.destination)).bits)
 }}
 @Test fun durableFlac24ChoiceRetainsCompressionLevel()=run{root,input,base->val j=AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"output.flac"),"FLAC24",8);val loaded=AudioExportJobs.read(j.directory);assertEquals("FLAC24",loaded.codec);assertEquals(8,loaded.bitrate);assertTrue(FrozenFileExport.Format.FLAC24.precisionLoss)}
 @Test fun configuredRateIsAtomicWithInitialReadyManifest()=run{root,input,base->
  val j=AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"converted.wav"),"WAV",5,targetRate=16000)
  assertEquals(16000,j.targetRate);assertEquals(j,AudioExportJobs.list(base).single())
  assertTrue(AudioExportJobs.conversion(j).contains("48000 Hz to16000 Hz".replace("to16000","to 16000")))
  val done=AudioExportJobs.execute(j,{false},{}){a,b,c->FrozenFileExport.renderAtRate(a,b,FrozenFileExport.Format.WAV,5,j.directory,j.targetRate,c)}
  assertEquals(16000,WavIO.read(File(done.destination)).sampleRate);assertEquals(16000,AudioExportJobs.read(j.directory).targetRate)
 }
 @Test fun invalidRateCannotLeaveReadyJob()=run{root,input,base->
  for(rate in listOf(-1,8000,22050,96000))try{AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"invalid.wav"),"WAV",5,targetRate=rate);fail()}catch(_:IllegalArgumentException){}
  assertTrue(AudioExportJobs.list(base).isEmpty())
 }
 @Test fun vorbisJobCannotSilentlyIgnoreSelectedRate()=run{root,input,base->
  try{AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"invalid.ogg"),"VORBIS",128,targetRate=16000);fail()}catch(_:IllegalArgumentException){}
  val j=AudioExportJobs.prepare(base,input,DraftJournal.identity(input),File(root,"valid.ogg"),"VORBIS",128)
  val text=AudioExportJobs.conversion(j);assertTrue(text.contains("Vorbis"));assertTrue(text.contains("128 kbps"));assertTrue(text.contains("48000 Hz"));assertTrue(text.contains("1 channels"))
 }
 @Test fun legacyManifestKeepsOriginalRate()=run{root,input,base->
  val j=job(root,input,base);val file=File(j.directory,"job.properties");val p=java.util.Properties().apply{file.inputStream().use{load(it)}};p.remove("targetRate");file.outputStream().use{p.store(it,null)}
  assertEquals(0,AudioExportJobs.read(j.directory).targetRate)
 }
 @Test fun recoveredOutputStillReportsConversionDetails()=run{root,input,base->
  val done=AudioExportJobs.execute(job(root,input,base),{false},{},::copy)
  val recovered=AudioExportJobs.execute(done,{false},{}){_,_,_->fail()};assertTrue(recovered.message.contains("48000 Hz"));assertTrue(recovered.message.contains("32-bit float"))
 }
}
