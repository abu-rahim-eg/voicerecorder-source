package com.fathi.voicerecorder

/** Single pin source for bundled models, inference readers and the verification dialog. */
internal object InstalledModelCatalog {
 data class Model(val name: String,val asset: String,val bytes: Int,val sha: String,val requirement: String,val provenance: String,val licenses: List<String>) {
  init {
   require(asset.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")))
   require(bytes in 1..64*1024*1024 && sha.matches(Regex("[0-9a-f]{64}")))
   require(name.isNotBlank() && requirement.isNotBlank() && provenance.isNotBlank() && licenses.isNotEmpty())
   require(licenses.all { it.matches(Regex("[a-zA-Z0-9._-]+[.]txt")) })
  }
 }
 val models=listOf(
  Model("Silero VAD","silero_vad.onnx",2327524,"1a153a22f4509e292a94e67d6f9b85e8deb25b4988682b7e174c65279d8788e3","8 or 16 kilohertz working rate","Silero Team revision 066409f3d9db45a30d21dfcbf9147826ffdd7052; unchanged ONNX; speech detection, not denoise or speaker separation",listOf("Silero-MIT.txt")),
  Model("GTCRN","gtcrn_simple.onnx",535190,"b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87","16 kilohertz working rate","Owner streaming export, revision 502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73",listOf("GTCRN-MIT.txt"))
 )
 val silero get()=models.single {it.asset=="silero_vad.onnx"}
 val gtcrn get()=models.single {it.asset=="gtcrn_simple.onnx"}
}
