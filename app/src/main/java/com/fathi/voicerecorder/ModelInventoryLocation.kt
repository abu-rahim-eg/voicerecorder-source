package com.fathi.voicerecorder

import java.security.MessageDigest

/** Stable non-URI label distinguishes selected locations across historical snapshots.
 * Hash is a comparison key, not anonymization or proof of provider identity. */
internal object ModelInventoryLocation {
    fun selectedRoom(treeIdentifier: String): String {
        require(treeIdentifier.isNotBlank() && treeIdentifier.length <= 16384)
        val digest = MessageDigest.getInstance("SHA-256").digest(treeIdentifier.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "Selected Room model folder [" + digest + "]"
    }
}
