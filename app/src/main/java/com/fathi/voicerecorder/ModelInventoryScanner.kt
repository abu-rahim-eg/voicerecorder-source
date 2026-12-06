package com.fathi.voicerecorder

import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/** Read-only verification of explicit model locations, not directory discovery or migration.
 * Openers must return null only for an established missing item. Exceptions are unavailable,
 * not missing/corrupt. Each stream is closed and read at most pinned size + one byte. */
internal object ModelInventoryScanner {
    data class Candidate(val artifact: ModelStoragePolicy.Artifact, val location: String,
                         val authoritative: Boolean, val open: () -> InputStream?)

    fun scan(candidates: List<Candidate>, cancelled: () -> Boolean = { false }): List<ModelPlacementInventory.Observation> {
        require(candidates.size <= 128)
        val pins = ModelStoragePolicy.installed
        require(candidates.all { it.artifact in pins && it.location.isNotBlank() && it.location.length <= 1024 })
        require(candidates.map { it.artifact.name to it.location }.distinct().size == candidates.size)
        val scratch = ByteArray(16384)
        fun checkCancel() { if (cancelled()) throw CancellationException("Model inventory cancelled") }
        return candidates.map { candidate ->
            checkCancel()
            val status = try {
                val stream = candidate.open()
                if (stream == null) ModelPlacementInventory.Status.MISSING else stream.use { input ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    var count = 0
                    var ended = false
                    while (count < candidate.artifact.bytes) {
                        checkCancel()
                        val n = input.read(scratch, 0, minOf(scratch.size, candidate.artifact.bytes - count))
                        if (n < 0) { ended = true; break }
                        if (n == 0) {
                            val value = input.read()
                            if (value < 0) { ended = true; break }
                            digest.update(value.toByte()); count++
                        } else {
                            digest.update(scratch, 0, n); count += n
                        }
                    }
                    checkCancel()
                    if (ended || input.read() != -1) ModelPlacementInventory.Status.CORRUPT
                    else {
                        val actual = digest.digest().joinToString("") { "%02x".format(it) }
                        if (actual == candidate.artifact.sha) ModelPlacementInventory.Status.VERIFIED
                        else ModelPlacementInventory.Status.CORRUPT
                    }
                }
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: IOException) {
                ModelPlacementInventory.Status.UNAVAILABLE
            } catch (_: SecurityException) {
                ModelPlacementInventory.Status.UNAVAILABLE
            }
            checkCancel()
            ModelPlacementInventory.Observation(candidate.artifact.name, candidate.location, candidate.authoritative, status)
        }
    }
}
