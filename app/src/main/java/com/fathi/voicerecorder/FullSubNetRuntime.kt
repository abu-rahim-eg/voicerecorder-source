package com.fathi.voicerecorder

import ai.onnxruntime.*
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer

/** Per-render fullband and257subband recurrent states. Explicit local files only, no network.
 * Selected by offline filter lists. Device qualification remains open. Failure retires both states; never retry a frame. */
internal class FullSubNetRuntime(fullbandFile:File,subbandFile:File):FullSubNetOffline.Engine,Closeable {
 private val environment=OrtEnvironment.getEnvironment().also{it.setTelemetry(false)}
 private val owner=Thread.currentThread()
 private var failed=false;private var closed=false
 private val fullband:OrtSession
 private val subband:OrtSession
 private var fullH=FloatArray(2*512);private var fullC=FloatArray(2*512)
 private var subH=FloatArray(2*257*384);private var subC=FloatArray(2*257*384)
 init{
  fun open(file:File,artifact:FullSubNetModels.Artifact)=OrtSession.SessionOptions().use{o->o.setIntraOpNumThreads(1);o.setInterOpNumThreads(1);environment.createSession(artifact.read(file),o)}
  fullband=open(fullbandFile,FullSubNetModels.fullband)
  try{subband=open(subbandFile,FullSubNetModels.subband)}catch(t:Throwable){ResourceCleanup.afterFailure(t,{fullband.close()});throw t}
 }
 private fun call(session:OrtSession,input:FloatArray,frames:Int,batch:Int,features:Int,hidden:Int,h:FloatArray,c:FloatArray):Triple<FloatArray,FloatArray,FloatArray>{
  check(Thread.currentThread()===owner && !failed && !closed){"FullSubNet runtime unavailable or called on another thread"}
  require(frames in 1..FullSubNetOffline.BLOCK && input.size==batch*frames*features && input.all{it.isFinite()})
  val tensors=linkedMapOf<String,OnnxTensor>();var failure:Throwable?=null
  try{
   tensors["x"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(input),longArrayOf(batch.toLong(),frames.toLong(),features.toLong()))
   tensors["h"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(h),longArrayOf(2,batch.toLong(),hidden.toLong()))
   tensors["c"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(c),longArrayOf(2,batch.toLong(),hidden.toLong()))
   return session.run(tensors).use{result->
    fun values(name:String,shape:LongArray):FloatArray{
     val tensor=result.get(name).orElseThrow{IllegalStateException("Missing FullSubNet output: "+name)} as OnnxTensor
     check(tensor.info.shape.contentEquals(shape)){"Wrong FullSubNet tensor shape"}
     val b=tensor.floatBuffer;return FloatArray(b.remaining()).also{b.get(it);check(it.all{v->v.isFinite()})}
    }
    val y=values("y",longArrayOf(batch.toLong(),frames.toLong(),if(batch==1)257 else 2))
    val hn=values("hn",longArrayOf(2,batch.toLong(),hidden.toLong()));val cn=values("cn",longArrayOf(2,batch.toLong(),hidden.toLong()))
    Triple(y,hn,cn)
   }
  }catch(t:Throwable){failed=true;failure=t;throw t}finally{
   val actions=tensors.values.map{tensor->{tensor.close()}}.toTypedArray()
   if(failure!=null)ResourceCleanup.afterFailure(failure,*actions)else ResourceCleanup.all(*actions)
  }
 }
 override fun fullband(input:FloatArray,frames:Int):FloatArray{val(y,h,c)=call(fullband,input,frames,1,257,512,fullH,fullC);fullH=h;fullC=c;return y}
 override fun subband(input:FloatArray,frames:Int):FloatArray{val(y,h,c)=call(subband,input,frames,257,32,384,subH,subC);subH=h;subC=c;return y}
 override fun close(){check(Thread.currentThread()===owner);if(!closed){closed=true;ResourceCleanup.all({fullband.close()},{subband.close()})}}
}
