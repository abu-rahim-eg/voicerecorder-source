package com.fathi.voicerecorder

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.Closeable
import java.nio.FloatBuffer

/** Pinned GTCRN inference binding, per-render state, no network or automatic model download. */
internal class GtcrnRuntime(context: Context) : Closeable, GtcrnAudio.SpectrumProcessor {
    private val environment=OrtEnvironment.getEnvironment().also { it.setTelemetry(false) }
    private val session: OrtSession
    private var convolution=FloatArray(16896)
    private var attention=FloatArray(96)
    private var inter=FloatArray(1056)
    init {
        val model=InstalledModelCatalog.gtcrn
        val bytes=LargeModelStore.read(context,model.asset,model.bytes,model.sha)
        session=OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(1);options.setInterOpNumThreads(1)
            environment.createSession(bytes,options)
        }
    }
    override fun process(interleavedComplex: FloatArray): FloatArray {
        require(interleavedComplex.size==514 && interleavedComplex.all(Float::isFinite))
        val inputs=linkedMapOf<String,OnnxTensor>()
        var primary:Throwable?=null
        try {
            inputs["mix"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(interleavedComplex),longArrayOf(1,257,1,2))
            inputs["conv_cache"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(convolution),longArrayOf(2,1,16,16,33))
            inputs["tra_cache"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(attention),longArrayOf(2,3,1,1,16))
            inputs["inter_cache"]=OnnxTensor.createTensor(environment,FloatBuffer.wrap(inter),longArrayOf(2,1,33,16))
            session.run(inputs).use { result ->
                fun floats(index: Int, expected: Int): FloatArray {
                    val buffer=(result[index] as OnnxTensor).floatBuffer
                    check(buffer.remaining()==expected) { "Unexpected GTCRN tensor shape" }
                    return FloatArray(expected).also { buffer.get(it);check(it.all(Float::isFinite)) { "Non-finite GTCRN tensor" } }
                }
                val output=floats(0,514)
                val nextConvolution=floats(1,16896);val nextAttention=floats(2,96);val nextInter=floats(3,1056)
                convolution=nextConvolution;attention=nextAttention;inter=nextInter
                return output
            }
        } catch(problem:Throwable){primary=problem;throw problem}
        finally {
            val actions=inputs.values.map{tensor->{tensor.close()}}.toTypedArray()
            val failure=primary
            if(failure!=null)ResourceCleanup.afterFailure(failure,*actions)else ResourceCleanup.all(*actions)
        }
    }
    override fun close() { session.close() }
}
