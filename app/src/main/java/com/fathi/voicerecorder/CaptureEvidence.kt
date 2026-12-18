package com.fathi.voicerecorder

import android.content.Context
import android.os.Build
import java.io.File
import java.security.MessageDigest

internal object CaptureEvidence {
 fun history(context:Context)=CaptureEvidenceHistory(File(context.filesDir,"capture_evidence"))
 fun environment(context:Context):String {
  val routes=CaptureCapabilities.inputs(context).sortedBy{it.id}.joinToString(";"){it.id.toString()+":"+it.label+":"+it.rates.sorted()+":"+it.channels.sorted()+":"+it.encodings.sorted()}
  val codecs=CodecInventory.audioEncoders().sortedWith(compareBy<CodecInventory.Encoder>{it.name}.thenBy{it.mime}).joinToString(";"){it.toString()}
  val bytes=("capture-evidence-v1/"+Build.FINGERPRINT+"/"+routes+"/"+codecs).toByteArray(Charsets.UTF_8)
  return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 }
 fun declaration(context:Context,config:CaptureConfig,summary:String){history(context).append(CaptureEvidenceHistory.Entry(System.currentTimeMillis(),CaptureEvidenceHistory.Kind.DECLARATION,environment(context),config.toString(),summary.take(16000)))}
 fun observation(context:Context,config:CaptureConfig,environmentAtStart:String,file:File,committedBytes:Long,failed:Boolean) {
  val now=environment(context)
  fun yes(flag:Boolean)=if(flag)"yes" else "no"
  val summary="PCM capture observation only, not listening or physical-routing approval. Fully committed PCM: "+committedBytes+" bytes. Capture error flagged: "+yes(failed)+". File present after finalization: "+yes(file.isFile)+". Environment changed during capture: "+yes(now!=environmentAtStart)+". Temporary encoding/continuation files may later move or be removed."
  history(context).append(CaptureEvidenceHistory.Entry(System.currentTimeMillis(),CaptureEvidenceHistory.Kind.CAPTURE_OBSERVATION,environmentAtStart,config.toString(),summary))
 }
 fun display(context:Context):String {
  val current=environment(context);val page=history(context).list()
  return buildString {
   append("Private capture evidence. Declarations are NOT successful trials. Capture observations are NOT listening approval. Environment equality alone is not proof of the physical route or independent microphones.\n\n")
   append("Entries shown: "+page.entries.size+"; files: "+page.totalFiles+"; unreadable in shown page: "+page.corruptFiles+"; older entries omitted: "+page.truncated+"\n")
   if(page.entries.isEmpty())append("No recorded evidence here. This does not prove no past recording occurred.\n")
   for(e in page.entries){append("\n"+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(e.time))+" / "+e.kind.name+" / "+if(e.environment==current)"current environment signature" else "different environment signature");append("\n"+e.configuration+"\n"+e.summary+"\n")}
  }
 }
}
