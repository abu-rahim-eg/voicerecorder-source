package com.fathi.voicerecorder

import ai.onnxruntime.*
import android.content.Context
import java.io.Closeable
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Pinned MIT Silero model, fixed single-channel state and documented context. No resampling. */
internal class SileroRuntime(context: Context,private val rate: Int): Closeable,SileroAudio.Detector {
 private val environment=OrtEnvironment.getEnvironment().also {it.setTelemetry(false)}
 private val session: OrtSession
 private var state=FloatArray(256)
 private var contextSamples=FloatArray(if(rate==16000)64 else 32)
 init {
  require(rate==8000 || rate==16000)
  val model=InstalledModelCatalog.silero
  val bytes=LargeModelStore.read(context,model.asset,model.bytes,model.sha)
  session=OrtSession.SessionOptions().use {o ->o.setIntraOpNumThreads(1);o.setInterOpNumThreads(1);environment.createSession(bytes,o)}
 }
 override fun probability(samples: FloatArray): Float {
  require(samples.size==if(rate==16000)512 else 256)
  require(samples.all {it.isFinite()})
  val extended=contextSamples+samples
  val inputs=linkedMapOf<String,OnnxTensor>()
  var primary:Throwable?=null
  try {
   inputs["input"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(extended),longArrayOf(1,extended.size.toLong()))
   inputs["state"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(state),longArrayOf(2,1,128))
   inputs["sr"]=OnnxTensor.createTensor(environment,LongBuffer.wrap(longArrayOf(rate.toLong())),longArrayOf())
   session.run(inputs).use {result ->
    val score=(result[0] as OnnxTensor).floatBuffer;require(score.remaining()==1);val value=score.get()
    val next=(result[1] as OnnxTensor).floatBuffer;require(next.remaining()==256)
    val nextState=FloatArray(256).also {next.get(it)};require(nextState.all {it.isFinite()} && value.isFinite() && value in 0f..1f)
    val nextContext=extended.takeLast(contextSamples.size).toFloatArray()
    state=nextState;contextSamples=nextContext;return value
   }
  } catch(problem:Throwable){primary=problem;throw problem}
  finally {
   val actions=inputs.values.map{tensor->{tensor.close()}}.toTypedArray()
   val failure=primary
   if(failure!=null)ResourceCleanup.afterFailure(failure,*actions)else ResourceCleanup.all(*actions)
  }
 }
 override fun close() {session.close()}
}
