package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.util.UUID

/** Export clips as separate files, one file per clip and format. Each clip is rendered alone with its own gain, fades and filters
 * and its track gain, pan and filters. Master gain, master filters, sends and ducking are left out. A new file is always made. */
internal object PieceExport {
 data class FormatChoice(val format:FrozenFileExport.Format,val quality:Int)
 data class Request(val clipIds:List<String>,val folder:File,val naming:PieceNames.Naming,val formats:List<FormatChoice>,val rate:Int)
 data class Report(val files:List<File>)
 fun validate(r:Request){
  require(r.clipIds.isNotEmpty()){"There are no pieces to export. Split first"}
  require(r.formats.isNotEmpty()){"Choose at least one format"}
  PieceNames.validate(r.naming)
  require(PieceNames.hasNumber(r.naming.pattern) || r.clipIds.size==1){"The pattern needs {n}, so every piece gets its own number"}
  RenderOptions.validateFolder(r.folder)?.let{throw IllegalArgumentException(it)}
 }
 fun export(context:Context,p:MultitrackProject,r:Request,opener:MultitrackSourceAccess.Opener,progress:(String)->Unit={},cancelled:()->Boolean={false}):Report{
  validate(r)
  check(r.folder.isDirectory || r.folder.mkdirs()){"The folder could not be created: "+r.folder.absolutePath}
  val root=context.cacheDir;val made=ArrayList<File>()
  var ok=false
  try{
   for((i,id) in r.clipIds.withIndex()){
    if(cancelled())throw java.util.concurrent.CancellationException("Export cancelled")
    progress("Exporting piece "+(i+1)+" of "+r.clipIds.size)
    val track=p.tracks.first{t->t.clips.any{it.id==id}};val clip=track.clips.first{it.id==id}
    val name=PieceNames.name(r.naming,track.name,i,r.clipIds.size,clip.position*1000/p.rate)
    val solo=ClipBounce.solo(p,id);val mix=File(root,"piece_"+UUID.randomUUID()+".wav")
    try{
     MultitrackEffectsRender.render(context,solo,mix,opener,cancelled=cancelled)
     for(f in r.formats){
      val out=RenderOptions.target(r.folder,name,f.format.extension);made.add(out)
      FrozenFileExport.renderAtRate(mix,out,f.format,f.quality,root,r.rate,cancelled)
     }
    }finally{mix.delete()}
   }
   ok=true
  }finally{if(!ok)made.forEach{it.delete()}}
  return Report(made)
 }
}
