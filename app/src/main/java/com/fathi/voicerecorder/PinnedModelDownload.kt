package com.fathi.voicerecorder

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException

/** Public pinned model bytes only. No cookies, credentials, telemetry or recording uploads. */
internal object PinnedModelDownload {
    fun read(url: String,size: Int,sha: String,cancelled: ()->Boolean={false}): ByteArray {
        PinnedModelBytes.validateMetadata(size,sha)
        if(cancelled()) throw CancellationException("Model download cancelled")
        var next=URL(url)
        repeat(6) {
            require(next.protocol=="https" && next.userInfo==null && allowedHost(next.host)) { "Unapproved model download destination" }
            if(cancelled()) throw CancellationException("Model download cancelled")
            val connection=next.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects=false
            connection.connectTimeout=15000;connection.readTimeout=15000
            connection.setRequestProperty("Accept","application/octet-stream")
            try {
                val code=connection.responseCode
                if(code in listOf(301,302,303,307,308)) {
                    val location=connection.getHeaderField("Location") ?: error("Missing model redirect")
                    next=URL(next,location)
                } else {
                    check(code==200) { "Model download HTTP "+code }
                    val length=connection.contentLengthLong
                    check(length<0 || length==size.toLong()) { "Model download size header mismatch" }
                    return connection.inputStream.use { PinnedModelBytes.read(it,size,sha,cancelled) }
                }
            } finally { connection.disconnect() }
        }
        error("Too many model download redirects")
    }
    internal fun allowedHost(host: String)=host=="drive.usercontent.google.com" || host=="drive.google.com" || host=="huggingface.co" || host=="us.aws.cdn.hf.co" || host=="cas-bridge.xethub.hf.co" || host=="cdn-lfs.huggingface.co" || host=="raw.githubusercontent.com" || host=="github.com" || host=="release-assets.githubusercontent.com" || host=="objects.githubusercontent.com"
}
