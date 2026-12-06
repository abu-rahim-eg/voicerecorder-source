package com.fathi.voicerecorder

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Project saved as a ZIP with its audio, or as a project file only. The hear-with-filter state is never part of a project. */
internal object ProjectBundle {
 data class Report(val sourcesIncluded:Int,val sourcesLeftOut:Int,val audioBytes:Long,val fileBytes:Long)
 private val SAFE=Regex("[A-Za-z0-9_-]{1,128}")
 fun usedSources(p:MultitrackProject):Set<String> = p.tracks.flatMap{it.clips}.map{it.sourceId}.toSet()
 fun unusedCount(p:MultitrackProject)=p.sources.count{it.id !in usedSources(p)}
 fun prune(p:MultitrackProject,includeUnused:Boolean):MultitrackProject{
  if(includeUnused)return p
  val used=usedSources(p);return p.copy(sources=p.sources.filter{it.id in used})
 }
 private fun hex(d:ByteArray)=d.joinToString(""){"%02x".format(it)}

 /** Writes [dest] (must not exist) through a temporary file in the same folder. */
 fun write(p:MultitrackProject,dest:File,open:(String)->InputStream,includeUnused:Boolean,cancelled:()->Boolean={false}):Report{
  require(!dest.exists() && !Files.isSymbolicLink(dest.toPath())){"Choose a new file name"}
  val saved=prune(p,includeUnused);val parent=dest.absoluteFile.parentFile
  val temp=File.createTempFile(".bundle_",".part",parent)
  try{
   var audio=0L;val manifest=StringBuilder()
   ZipOutputStream(temp.outputStream().buffered()).use{zip->
    zip.setLevel(1)
    zip.putNextEntry(ZipEntry("project.vrm"));zip.write(MultitrackProjectFile.encode(saved));zip.closeEntry()
    val buf=ByteArray(65536)
    for(s in saved.sources){
     require(SAFE.matches(s.id)){"Unsafe source id"}
     if(cancelled())throw CancellationException("Project save cancelled")
     zip.putNextEntry(ZipEntry("audio/"+s.id+".wav"))
     val md=MessageDigest.getInstance("SHA-256");var bytes=0L
     open(s.reference).use{input->while(true){
      if(cancelled())throw CancellationException("Project save cancelled")
      val n=input.read(buf);if(n<0)break;if(n==0)continue;zip.write(buf,0,n);md.update(buf,0,n);bytes+=n
     }}
     zip.closeEntry();audio+=bytes
     val digest=hex(md.digest())
     s.identity?.let{id->check(id.bytes==bytes && id.sha256==digest){"Source changed while saving: "+s.id}}
     manifest.append(s.id).append('\t').append(bytes).append('\n')
    }
    zip.putNextEntry(ZipEntry("manifest.txt"));zip.write(manifest.toString().toByteArray());zip.closeEntry()
   }
   // Verify: the project inside decodes to exactly what was saved.
   java.util.zip.ZipFile(temp).use{z->z.getInputStream(z.getEntry("project.vrm")).use{check(MultitrackProjectFile.decode(it)==saved){"Project verification failed"}}}
   Files.move(temp.toPath(),dest.toPath())
   return Report(saved.sources.size,p.sources.size-saved.sources.size,audio,dest.length())
  }finally{temp.delete()}
 }

 /** Extracts audio into [extractDir] and returns the project with sources pointing at the extracted files. Existing files are never replaced. */
 fun read(zip:File,extractDir:File,cancelled:()->Boolean={false}):MultitrackProject{
  var project:MultitrackProject?=null;val sizes=mutableMapOf<String,Long>();val manifest=mutableMapOf<String,Long>()
  require(extractDir.isDirectory || extractDir.mkdirs()){"Cannot create "+extractDir.path}
  val made=mutableListOf<File>();var ok=false
  try{
   ZipInputStream(zip.inputStream().buffered()).use{zin->
    var e=zin.nextEntry
    while(e!=null){
     if(cancelled())throw CancellationException("Project open cancelled")
     val name=e.name
     when{
      name=="project.vrm"->project=MultitrackProjectFile.decode(object:InputStream(){override fun read()=zin.read();override fun read(b:ByteArray,o:Int,l:Int)=zin.read(b,o,l);override fun close(){}})
      name=="manifest.txt"->String(zin.readBytes()).lines().filter{it.isNotBlank()}.forEach{val (id,n)=it.split('\t');manifest[id]=n.toLong()}
      name.startsWith("audio/") && name.endsWith(".wav")->{
       val id=name.removePrefix("audio/").removeSuffix(".wav");require(SAFE.matches(id)){"Unsafe name in project file"}
       val out=File(extractDir,id+".wav");require(!out.exists()){"Audio already exists: "+out.name};made.add(out)
       var bytes=0L;out.outputStream().use{o->val buf=ByteArray(65536);while(true){val n=zin.read(buf);if(n<0)break;o.write(buf,0,n);bytes+=n}};sizes[id]=bytes
      }
      else->throw IllegalArgumentException("Unexpected entry in project file")
     }
     e=zin.nextEntry
    }
   }
   val p=requireNotNull(project){"No project inside this file"}
   for(s in p.sources){
    require(sizes[s.id]!=null){"Audio missing for source "+s.id};require(manifest[s.id]==sizes[s.id]){"Audio size does not match for "+s.id}
    s.identity?.let{id->val f=File(extractDir,s.id+".wav");check(id.bytes==f.length() && id.sha256==DraftJournal.identity(f,cancelled).sha256){"Audio does not match the project: "+s.id}}
   }
   val result=p.copy(sources=p.sources.map{it.copy(reference=File(extractDir,it.id+".wav").absolutePath)})
   ok=true;return result
  }finally{if(!ok)made.forEach{it.delete()}}
 }
}

/** Keeps the newest [keep] older versions of a file as name.bak1 (newest) to name.bakN. */
internal object ProjectBackups {
 fun rotate(target:File,keep:Int){
  require(keep in 1..20){"Backups kept must be 1 to 20"}
  if(!target.exists())return
  fun bak(n:Int)=File(target.path+".bak"+n)
  bak(keep).delete()
  for(n in keep-1 downTo 1)if(bak(n).exists())Files.move(bak(n).toPath(),bak(n+1).toPath())
  Files.move(target.toPath(),bak(1).toPath())
 }
 fun existing(target:File)=(1..20).count{File(target.path+".bak"+it).exists()}
}

/** Project Save window choices and their remembered values. */
internal object ProjectSaveOptions {
 data class Choice(val zip:Boolean=true,val includeUnused:Boolean=false,val keep:Int=3,val autoSave:Boolean=false,val autoMinutes:Int=5)
 fun normalized(c:Choice)=c.copy(keep=c.keep.coerceIn(1,20),autoMinutes=c.autoMinutes.coerceIn(1,60))
 fun extension(c:Choice)=if(c.zip)"zip" else "vrm"
 fun summary(c:Choice,file:File,r:ProjectBundle.Report,tracks:Int)=
  "Saved "+file.name+" in "+(file.parentFile?.absolutePath ?: "")+". "+(if(c.zip)"ZIP with audio" else "Project file only, audio stays where it is")+". "+tracks+" tracks, "+r.sourcesIncluded+" sources"+
  (if(c.zip)" with audio, "+(r.audioBytes/1024/1024)+" MB" else " referenced")+(if(r.sourcesLeftOut>0)", "+r.sourcesLeftOut+" unused left out" else "")+". Up to "+c.keep+" older versions kept."
 class Store(private val b:RenderOptions.Backing,private val defaultFolder:()->File){
  fun remember()=b.getInt("remember",1)==1
  fun setRemember(on:Boolean){b.putInt("remember",if(on)1 else 0)}
  fun folder():File=b.getString("folder")?.takeIf{RenderOptions.validateFolder(File(it))==null}?.let(::File) ?: defaultFolder()
  fun isDefaultFolder()=b.getString("folder")==null
  fun setFolder(path:String){val f=File(path.trim());val problem=RenderOptions.validateFolder(f);require(problem==null){problem!!};b.putString("folder",f.path)}
  fun resetFolder(){b.remove("folder")}
  fun load():Choice=if(!remember())Choice() else normalized(Choice(b.getInt("zip",1)==1,b.getInt("unused",0)==1,b.getInt("keep",3),b.getInt("auto",0)==1,b.getInt("auto_min",5)))
  fun save(c:Choice){if(remember()){val n=normalized(c);b.putInt("zip",if(n.zip)1 else 0);b.putInt("unused",if(n.includeUnused)1 else 0);b.putInt("keep",n.keep);b.putInt("auto",if(n.autoSave)1 else 0);b.putInt("auto_min",n.autoMinutes)}}
  fun resetChoices(){listOf("zip","unused","keep","auto","auto_min").forEach{b.remove(it)}}
  fun resetAll(){resetChoices();resetFolder();b.remove("remember")}
 }
 fun store(context:android.content.Context):Store{
  val prefs=context.applicationContext.getSharedPreferences("project_save",android.content.Context.MODE_PRIVATE)
  return Store(object:RenderOptions.Backing{
   override fun getString(k:String)=prefs.getString(k,null)
   override fun putString(k:String,v:String){prefs.edit().putString(k,v).apply()}
   override fun getInt(k:String,d:Int)=prefs.getInt(k,d)
   override fun putInt(k:String,v:Int){prefs.edit().putInt(k,v).apply()}
   override fun remove(k:String){prefs.edit().remove(k).apply()}
  }){File(android.os.Environment.getExternalStorageDirectory(),"Studio Pro/Projects")}
 }
}

/** Save and open through the Project folder. */
internal object ProjectSaver {
 fun saveTo(folder:File,name:String,c:ProjectSaveOptions.Choice,p:MultitrackProject,open:(String)->InputStream,cancelled:()->Boolean={false}):Pair<File,ProjectBundle.Report>{
  require(RenderOptions.validateFolder(folder)==null){"Project folder is not valid. Change it in Settings, Projects."}
  check(folder.isDirectory || folder.mkdirs()){"The Project folder could not be created: "+folder.absolutePath}
  val clean=RenderOptions.cleanName(name,"New project");val target=File(folder,clean+"."+ProjectSaveOptions.extension(c))
  val named=p.copy(name=clean)
  val temp=File(folder,".save_"+java.util.UUID.randomUUID()+"."+ProjectSaveOptions.extension(c))
  var done=false
  try{
   val report=if(c.zip)ProjectBundle.write(named,temp,open,c.includeUnused,cancelled) else {
    val pruned=ProjectBundle.prune(named,c.includeUnused);MultitrackProjectFile.saveNew(pruned,temp)
    ProjectBundle.Report(pruned.sources.size,named.sources.size-pruned.sources.size,0,temp.length())
   }
   if(cancelled())throw CancellationException("Project save cancelled")
   ProjectBackups.rotate(target,c.keep)
   Files.move(temp.toPath(),target.toPath());done=true
   return target to report
  }finally{if(!done)temp.delete()}
 }
 fun save(context:android.content.Context,p:MultitrackProject,folder:File,name:String,c:ProjectSaveOptions.Choice,cancelled:()->Boolean={false}):String{
  val open={ref:String->if(ref.startsWith("/"))File(ref).inputStream() else requireNotNull(context.contentResolver.openInputStream(android.net.Uri.parse(ref))){"Source cannot be opened"}}
  val (file,report)=saveTo(folder,name,c,p,open,cancelled)
  return ProjectSaveOptions.summary(c,file,report,p.tracks.size)
 }
 fun list(folder:File):List<File> = (folder.listFiles() ?: emptyArray()).filter{it.isFile && (it.name.endsWith(".zip") || it.name.endsWith(".vrm"))}.sortedByDescending{it.lastModified()}.take(200)
 fun openFile(file:File,cancelled:()->Boolean={false}):MultitrackProject{
  if(file.name.endsWith(".vrm"))return file.inputStream().use{MultitrackProjectFile.decode(it)}
  val base=file.nameWithoutExtension;var dir=File(file.parentFile,base+" audio");var n=2
  while(dir.exists()){dir=File(file.parentFile,base+" audio ("+n+")");n++}
  return ProjectBundle.read(file,dir,cancelled)
 }
}
