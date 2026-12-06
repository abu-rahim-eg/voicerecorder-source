package com.fathi.voicerecorder

import java.io.InputStream
import java.util.concurrent.CancellationException

/** One authoritative reader per pinned artifact. Exact private repair is resolved by the installed reader; no legacy inference fallback. */
internal object ModelStoragePolicy {
 enum class Location { BUNDLED, REUSABLE }
 data class Artifact(val name:String,val bytes:Int,val sha:String,val location:Location) {
  init {require(name.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")));PinnedModelBytes.validateMetadata(bytes,sha)}
 }
 fun bundled(name:String,bytes:Int,sha:String):Artifact {
  val model=InstalledModelCatalog.models.singleOrNull{it.asset==name}
  require(model!=null && model.bytes==bytes && model.sha==sha) {"Unknown or conflicting installed model pin"}
  return Artifact(name,bytes,sha,Location.BUNDLED)
 }
 val room get()=Artifact(RoomModel.NAME,RoomModel.BYTES,RoomModel.SHA,Location.REUSABLE)
 val installed get()=InstalledModelCatalog.models.map{Artifact(it.asset,it.bytes,it.sha,Location.BUNDLED)}+room
 fun read(artifact:Artifact,bundled:(String)->InputStream,reusable:(Artifact)->InputStream,cancelled:()->Boolean={false}):ByteArray {
  require(installed.any{it==artifact}) {"Unknown model artifact or storage override"}
  if(cancelled())throw CancellationException("Model loading cancelled")
  // Missing/corrupt/unavailable authoritative location is an error, never try another store.
  val stream=when(artifact.location){Location.BUNDLED->bundled(artifact.name);Location.REUSABLE->reusable(artifact)}
  return stream.use{PinnedModelBytes.read(it,artifact.bytes,artifact.sha,cancelled)}
 }
}
