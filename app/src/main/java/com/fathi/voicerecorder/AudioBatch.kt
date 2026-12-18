package com.fathi.voicerecorder
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CancellationException
/** Sequential batch, frozen source identities/common decisions. Successful copies survive cancel. */
internal object AudioBatch {
 data class Input(val identity:DraftJournal.Identity,val name:String)
 data class Result(val name:String,val destination:String?,val failure:String?)
 fun freeze(files:List<File>,cancelled:()->Boolean={false}):List<Input>{
  require(files.size in 1..100){"Choose 1 to 100 files"}
  val repeated=files.groupBy{it.canonicalPath}.entries.firstOrNull{it.value.size>1}
  require(repeated==null){"The same file is in the batch more than once: "+repeated!!.value.first().name+". Remove the extra copy."}
  return files.map{Input(DraftJournal.identity(it,cancelled),it.name)}
 }
 fun run(inputs:List<Input>,root:File,outputDirectory:File,cancelled:()->Boolean={false},progress:(Int,Result)->Unit={_,_->},render:(File,File,()->Boolean)->File):List<Result>{
  require(inputs.size in 1..100 && inputs.map{it.identity.path}.distinct().size==inputs.size){"A batch holds 1 to 100 files, each one once"}
  require(outputDirectory.isDirectory && !Files.isSymbolicLink(outputDirectory.toPath()))
  val results=mutableListOf<Result>()
  for((index,input) in inputs.withIndex()){
   if(cancelled())throw CancellationException("Batch cancelled; completed copies retained")
   val work=File(root,"batch_item_"+UUID.randomUUID());check(work.mkdir())
   val result=try{
    val source=File(input.identity.path);check(DraftJournal.identity(source,cancelled)==input.identity){"Input changed since batch started"}
    val rendered=render(source,work,cancelled)
    check(rendered.canonicalFile.toPath().startsWith(work.canonicalFile.toPath()) && rendered.isFile){"Batch renderer must return private output"}
    val info=WavIO.read(rendered);require(info.bits==32 && info.encoding==3 && info.dataSize>0){"Batch output must be nonempty float WAV"}
    check(DraftJournal.identity(source,cancelled)==input.identity){"Input changed during batch render"}
    if(cancelled())throw CancellationException("Batch cancelled")
    val destination=File(outputDirectory,source.nameWithoutExtension+"_batch_"+UUID.randomUUID()+".wav")
    VerifiedAudioCopy.save(rendered,DraftJournal.identity(rendered,cancelled),destination,work,cancelled)
    Result(input.name,destination.absolutePath,null)
   }catch(e:CancellationException){throw e}catch(e:Exception){Result(input.name,null,e.message ?: "File failed")}
   finally{DraftWorkspace.remove(work)}
   results.add(result);progress(index+1,result)
  }
  return results
 }
}
