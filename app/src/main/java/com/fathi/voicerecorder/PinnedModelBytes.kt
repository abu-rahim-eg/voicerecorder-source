package com.fathi.voicerecorder

import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/** Exact-size bounded asset read, digest checked before any inference session is created. */
internal object PinnedModelBytes {
    fun validateMetadata(expectedBytes: Int,sha256: String) {
        require(expectedBytes>0 && expectedBytes<=64*1024*1024 && sha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid pinned model metadata" }
    }
    fun read(input: InputStream,expectedBytes: Int,sha256: String,cancelled: () -> Boolean={false}): ByteArray {
        validateMetadata(expectedBytes,sha256)
        if(cancelled()) throw CancellationException("Model loading cancelled")
        val bytes=ByteArray(expectedBytes);val digest=MessageDigest.getInstance("SHA-256");var count=0
        while(count<expectedBytes) {
            if(cancelled()) throw CancellationException("Model loading cancelled")
            val n=input.read(bytes,count,minOf(64*1024,expectedBytes-count))
            check(n>=0) { "Model shorter than pinned size" }
            if(n==0) {
                val one=input.read();check(one>=0) { "Model shorter than pinned size" }
                bytes[count]=one.toByte();digest.update(bytes,count,1);count++
            } else { digest.update(bytes,count,n);count+=n }
        }
        if(cancelled()) throw CancellationException("Model loading cancelled")
        check(input.read()==-1) { "Model exceeds pinned size" }
        if(cancelled()) throw CancellationException("Model loading cancelled")
        val actual=digest.digest().joinToString("") { "%02x".format(it) }
        check(actual==sha256) { "Pinned model integrity mismatch" }
        if(cancelled()) throw CancellationException("Model loading cancelled")
        return bytes
    }
}
