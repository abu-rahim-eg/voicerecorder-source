package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID
import java.util.concurrent.CancellationException

/** Durable frozen-input jobs. Recovery restarts encoding, never resumes codec state. */
internal object AudioExportJobs {
 enum class State{READY,RUNNING,INTERRUPTED,FAILED,CANCELLED,COMPLETE}
 data class Job(val id:String,val directory:File,val original:DraftJournal.Identity,val input:DraftJournal.Identity,val destination:String,val codec:String,val bitrate:Int,val state:State,val message:String,val outputHash:String="",val outputBytes:Long=0,val targetRate:Int=0)
 private val LIMIT:Long get()=AppLimits.get(AppLimits.Key.EXPORT_JOBS_MB)*1024L*1024
 private fun root(base:File)=File(base,"audio_export_jobs").apply{require(!Files.isSymbolicLink(toPath()));check(isDirectory || mkdirs())}
 @Synchronized fun list(base:File):List<Job> = root(base).listFiles()?.filter{it.isDirectory && !Files.isSymbolicLink(it.toPath())}?.mapNotNull{runCatching{read(it)}.getOrNull()}?.sortedBy{it.id} ?: emptyList()
 @Synchronized fun prepare(base:File,source:File,original:DraftJournal.Identity,destination:File,codec:String,bitrate:Int,cancelled:()->Boolean={false},targetRate:Int=0):Job {
  require(targetRate in listOf(0,16000,44100,48000)){"An export rate is 16 kilohertz, 44100 hertz or 48 kilohertz, or 0 to keep the original"}
  require(codec!="VORBIS" || targetRate==0){"Same-format Vorbis retains the original sample rate"}
  require(codec in listOf("WAV","WAV24","WAV16","FLAC16","FLAC24","AAC","OPUS","MP3","VORBIS")){"That save format is not one of the supported ones"}
  require(!destination.exists() && !Files.isSymbolicLink(destination.toPath()) && destination.canonicalPath!=original.path)
  val folder=root(base);val existing=list(base)
  require(existing.size<3){"Keep at most 3 export jobs. Remove a finished job in Export jobs first."}
  val used=folder.walkTopDown().onEnter{require(!Files.isSymbolicLink(it.toPath()));true}.filter{it.isFile}.fold(0L){a,f->require(!Files.isSymbolicLink(f.toPath()));Math.addExact(a,f.length())}
  require(source.length()<=LIMIT-used){"Export job storage limit 1 GiB reached. No jobs deleted."}
  AudioStorageBudget.requireFree(folder.usableSpace,source.length())
  check(DraftJournal.identity(File(original.path),cancelled)==original){"Original changed before queuing export"}
  val dir=File(folder,UUID.randomUUID().toString()).apply{check(mkdir())}
  try{
   val copied=File(dir,"input.wav");VerifiedAudioCopy.save(source,DraftJournal.identity(source,cancelled),copied,cancelled=cancelled)
   check(DraftJournal.identity(File(original.path),cancelled)==original){"Original changed while queuing export"}
   val job=Job(dir.name,dir,original,DraftJournal.identity(copied,cancelled),destination.canonicalPath,codec,bitrate,State.READY,"Ready. Recovery restarts export from the frozen input.",targetRate=targetRate)
   write(job);return job
  }catch(t:Throwable){ResourceCleanup.afterFailure(t,{DraftWorkspace.remove(dir)});throw t}
 }
 fun read(directory:File):Job {
  require(!Files.isSymbolicLink(directory.toPath()))
  val file=File(directory,"job.properties");require(file.isFile && !Files.isSymbolicLink(file.toPath()) && file.length() in 1..65536)
  val p=Properties().apply{file.inputStream().use{load(it)}}
  require(p.getProperty("version")=="1")
  fun get(k:String)=requireNotNull(p.getProperty(k))
  fun identity(prefix:String)=DraftJournal.Identity(get("$prefix.path"),get("$prefix.length").toLong(),get("$prefix.hash")).also{require(it.length>0 && it.sha256.matches(Regex("[a-f0-9]{64}")) && File(it.path).isAbsolute)}
  val id=get("id");require(id==directory.name && UUID.fromString(id).toString()==id)
  val input=identity("input");require(input.path==File(directory,"input.wav").canonicalPath)
  val destination=get("destination");require(destination!=input.path && File(destination).isAbsolute && !File(destination).canonicalFile.toPath().startsWith(directory.canonicalFile.toPath()))
  require(destination!=identity("original").path)
  val codec=get("codec");require(codec in listOf("WAV","WAV24","WAV16","FLAC16","FLAC24","AAC","OPUS","MP3","VORBIS"))
  val rate=p.getProperty("targetRate","0").toInt();require(rate in listOf(0,16000,44100,48000));require(codec!="VORBIS" || rate==0)
  return Job(id,directory,identity("original"),input,destination,codec,get("bitrate").toInt(),State.valueOf(get("state")),get("message"),p.getProperty("outputHash",""),p.getProperty("outputBytes","0").toLong(),rate)
 }
 @Synchronized fun write(job:Job){
  val p=Properties();p.setProperty("version","1");p.setProperty("id",job.id)
  fun put(k:String,v:Any){p.setProperty(k,v.toString())}
  fun identity(prefix:String,v:DraftJournal.Identity){put("$prefix.path",v.path);put("$prefix.length",v.length);put("$prefix.hash",v.sha256)}
  identity("input",job.input);identity("original",job.original)
  put("targetRate",job.targetRate);put("destination",job.destination);put("codec",job.codec);put("bitrate",job.bitrate);put("state",job.state);put("message",job.message.take(2048));put("outputHash",job.outputHash);put("outputBytes",job.outputBytes)
  val temp=File.createTempFile("job_",".pending",job.directory)
  try{FileOutputStream(temp).use{p.store(it,null);it.fd.sync()};Files.move(temp.toPath(),File(job.directory,"job.properties").toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}finally{temp.delete()}
 }
 @Synchronized fun remove(job:Job){require(job.state!=State.RUNNING){"Stop the export before removing it"};DraftWorkspace.remove(job.directory)}
 fun conversion(job:Job):String {
  val info=WavIO.read(File(job.input.path))
  return if(job.codec=="VORBIS")"Ogg Vorbis, lossy re-encoding at "+job.bitrate+" kilobits a second from 16-bit integer preparation. Sample rate stays "+SettingsNormalization.rateText(info.sampleRate)+", "+info.channels+" channel"+(if(info.channels==1)"" else "s")+" preserved. Separate output, original unchanged." else ExportConversionNotice.describe(FrozenFileExport.Format.valueOf(job.codec),info.sampleRate,if(job.targetRate==0)info.sampleRate else job.targetRate,info.channels,job.bitrate)
 }
 fun execute(job:Job,cancelled:()->Boolean,progress:(String)->Unit,encode:(File,File,()->Boolean)->Unit):Job {
  val destination=File(job.destination)
  val publication=File(destination.absoluteFile.parentFile,".audio_export_"+job.id+".part")
  val encoded=File(job.directory,"encoded.part")
  fun checkCancel(){if(cancelled())throw CancellationException("Export cancelled")}
  fun verify(){check(DraftJournal.identity(File(job.original.path),cancelled)==job.original){"Original changed; export refused"};check(DraftJournal.identity(File(job.input.path),cancelled)==job.input){"Frozen input changed; export refused"}}
  try{
   checkCancel()
   // A crash after final rename must not create another copy or overwrite the result.
   if(destination.exists()){
    val found=DraftJournal.identity(destination,cancelled)
    check(job.outputHash.isNotEmpty() && found.sha256==job.outputHash && found.length==job.outputBytes){"Output filename already exists; it was not overwritten"}
    return job.copy(state=State.COMPLETE,message="Recovered verified completed output. "+runCatching{conversion(job)}.getOrDefault("Output codec: "+job.codec)).also{write(it)}
   }
   write(job.copy(state=State.RUNNING,message="Verifying frozen input and original"));progress("Verifying frozen input and original");verify();checkCancel()
   check(!Files.isSymbolicLink(encoded.toPath()) && !Files.isSymbolicLink(publication.toPath())){"Unexpected symbolic export stage"}
   encoded.delete();publication.delete()
   progress("Exporting "+job.codec+". No time estimate available.")
   encode(File(job.input.path),encoded,cancelled);checkCancel();verify()
   val identity=DraftJournal.identity(encoded,cancelled);require(identity.length>0)
   val accepted=job.copy(state=State.RUNNING,message="Publishing verified result",outputHash=identity.sha256,outputBytes=identity.length)
   write(accepted);progress("Publishing verified result")
   require(!destination.exists() && !Files.isSymbolicLink(destination.toPath()))
   AudioStorageBudget.requireFree(destination.absoluteFile.parentFile!!.usableSpace,identity.length)
   check(publication.createNewFile() && !Files.isSymbolicLink(publication.toPath())){"Cannot create private publication stage"}
   FileOutputStream(publication).use{out->encoded.inputStream().use{input->val b=ByteArray(65536);while(true){checkCancel();val n=input.read(b);if(n<0)break;out.write(b,0,n)}};out.fd.sync()}
   val copy=DraftJournal.identity(publication,cancelled);check(copy.length==identity.length && copy.sha256==identity.sha256)
   verify();checkCancel();Files.move(publication.toPath(),destination.toPath())
   // Publication is the commit point. A late cancel is completion, never deletion of output.
   val conversion=runCatching{conversion(job)}.getOrDefault("Output codec: "+job.codec)
   return accepted.copy(state=State.COMPLETE,message="Saved separate result: "+destination.name+". "+conversion).also{write(it)}
  }catch(e:Exception){val state=if(e is CancellationException)State.CANCELLED else State.FAILED;write(read(job.directory).copy(state=state,message=e.message ?: "Export failed"));throw e}
  finally{publication.delete();encoded.delete()}
 }
}
