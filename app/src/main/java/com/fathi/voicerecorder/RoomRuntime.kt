package com.fathi.voicerecorder

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.nio.FloatBuffer

/** Actual fixed-shape neural room model. No bundled weights, upload, fallback engine or automatic download. */
internal class RoomRuntime(context: android.content.Context,cancelled: ()->Boolean={false}) : Closeable,RoomAudio.Engine {
 private val env=OrtEnvironment.getEnvironment().also {it.setTelemetry(false)}
 private val session: OrtSession
 init {
  // First use installs the exact pinned room model itself, once. The licence and source notice stays in the enhancement window.
  val bytes=try{RoomModelFolder.load(context,false,cancelled=cancelled)}
   catch(e:java.util.concurrent.CancellationException){throw e}
   catch(_:Exception){RoomModelFolder.load(context,true,cancelled=cancelled)}
  session=OrtSession.SessionOptions().use {o ->o.setIntraOpNumThreads(1);o.setInterOpNumThreads(1);env.createSession(bytes,o)}
 }
 override fun process(spectrum: FloatArray): FloatArray {
  require(spectrum.size==RoomAudio.TENSOR && spectrum.all(Float::isFinite))
  OnnxTensor.createTensor(env,FloatBuffer.wrap(spectrum),longArrayOf(1,2,1025,751)).use {input ->
   session.run(mapOf("mix_spec" to input)).use {result ->
    val tensor=result[0] as OnnxTensor
    check((tensor.info as ai.onnxruntime.TensorInfo).shape.contentEquals(longArrayOf(1,2,1025,751))) {"Unexpected room model output shape"}
    val buffer=tensor.floatBuffer;check(buffer.remaining()==RoomAudio.TENSOR)
    return FloatArray(RoomAudio.TENSOR).also {buffer.get(it);check(it.all(Float::isFinite)) {"Non-finite room model output"}}
   }
  }
 }
 override fun close() {session.close()}
}

internal object RoomModel {
 const val NAME="dereverb-room.fp16.onnx"
 const val BYTES=60241089
 const val SHA="99797e086a71d1cb57d50f3b5be93dcb7c89c49d1537c60487a488a24aaee9ee"
 const val URL="https://huggingface.co/audiojs/dereverb-room/resolve/b4c2d14da9f2199099656195b06fd8253fd16e1d/dereverb-room.fp16.onnx"
 private fun store()=PersistentModelStore(LargeModelStore.modelRoot())
 fun repair(cancelled:()->Boolean={false}):ByteArray {
  val directory=java.io.File(LargeModelStore.modelRoot(),"\u0627\u0644\u0646\u0645\u0627\u0632\u062c")
  return ModelRepairStore(directory).restore(NAME,BYTES,SHA,{PinnedModelDownload.read(URL,BYTES,SHA,cancelled).inputStream()},cancelled).bytes
 }
 fun status()=store().inspect(NAME,BYTES,SHA)
 fun read(cancelled: ()->Boolean={false}): ByteArray = store().load(NAME,BYTES,SHA,{error("Room model missing. Use Download or verify room model, or import the exact model into the reusable models folder. No weights are bundled.")},cancelled)
 fun download(cancelled: ()->Boolean={false}): ByteArray = store().load(NAME,BYTES,SHA,{PinnedModelDownload.read(URL,BYTES,SHA,cancelled).inputStream()},cancelled)
}
