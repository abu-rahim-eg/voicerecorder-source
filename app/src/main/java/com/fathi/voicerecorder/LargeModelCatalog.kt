package com.fathi.voicerecorder

/** Exact existing stateful artifacts, not interchangeable with upstream stateless exports. */
internal object LargeModelCatalog {
 data class Model(val name: String,val bytes: Int,val sha256: String) {
  val downloadUrl: String get() = error("No large bundled-model downloads are configured")
 }
 val models=InstalledModelCatalog.models.filter {it.bytes>5_000_000}.map {Model(it.asset,it.bytes,it.sha)}
}
