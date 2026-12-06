package com.fathi.voicerecorder

import java.io.*
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest

/** One app-private explicit historical baseline. No model bytes or automatic restore/fallback.
 * Atomic replacement must be supported, otherwise saving fails with the prior file intact. */
internal class ModelInventoryHistoryStore(private val directory: File) {
    companion object { private const val LIMIT = 256 * 1024 }
    private val baseline get() = File(directory, "inventory-baseline.vri")
    private fun root(create: Boolean) {
        require(!Files.isSymbolicLink(directory.toPath())) { "Inventory directory is a symbolic link" }
        if (create && !directory.exists()) check(directory.mkdirs()) { "Inventory directory unavailable" }
        require(directory.isDirectory) { "Inventory directory unavailable" }
        require(!Files.isSymbolicLink(baseline.toPath())) { "Inventory baseline is a symbolic link" }
    }
    @Synchronized fun load(): ModelInventoryHistory.Snapshot? {
        if (Files.notExists(directory.toPath(), NOFOLLOW_LINKS)) return null
        root(false)
        if (Files.notExists(baseline.toPath(), NOFOLLOW_LINKS)) return null
        require(Files.isRegularFile(baseline.toPath(), NOFOLLOW_LINKS)) { "Inventory baseline unavailable" }
        return decodeFile(baseline)
    }
    @Synchronized fun save(snapshot: ModelInventoryHistory.Snapshot, cancelled: () -> Boolean = { false }) {
        fun checkCancel() { if (cancelled()) throw java.util.concurrent.CancellationException("Inventory baseline save cancelled") }
        checkCancel()
        root(true)
        val payload = ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { out ->
                out.writeLong(snapshot.capturedAtMillis); out.writeInt(snapshot.observations.size)
                for (row in snapshot.observations) {
                    checkCancel()
                    out.writeUTF(row.artifact); out.writeUTF(row.location)
                    out.writeBoolean(row.authoritative); out.writeUTF(row.status.name)
                }
            }
        }.toByteArray()
        require(payload.size in 1..LIMIT) { "Inventory baseline exceeds bound" }
        checkCancel()
        val temporary = File.createTempFile(".inventory_", ".part", directory)
        try {
            FileOutputStream(temporary).use { file ->
                val out = DataOutputStream(file)
                out.writeInt(0x56524931); out.writeInt(payload.size)
                out.write(MessageDigest.getInstance("SHA-256").digest(payload)); out.write(payload)
                out.flush(); file.fd.sync()
            }
            val checked = decodeFile(temporary)
            check(checked.capturedAtMillis == snapshot.capturedAtMillis && checked.observations == snapshot.observations)
            root(false)
            checkCancel()
            // No non-atomic fallback: an interrupted write must not replace a valid baseline with partial data.
            Files.move(temporary.toPath(), baseline.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally { temporary.delete() }
    }
    private fun decodeFile(file: File): ModelInventoryHistory.Snapshot = file.inputStream().use { stream ->
        val input = DataInputStream(stream)
        require(input.readInt() == 0x56524931) { "Unsupported inventory baseline version" }
        val size = input.readInt(); require(size in 1..LIMIT) { "Invalid inventory baseline size" }
        val digest = ByteArray(32); input.readFully(digest)
        val bytes = ByteArray(size); input.readFully(bytes)
        require(input.read() == -1) { "Trailing inventory baseline bytes" }
        require(MessageDigest.isEqual(digest, MessageDigest.getInstance("SHA-256").digest(bytes))) { "Inventory baseline checksum mismatch" }
        DataInputStream(bytes.inputStream()).use { data ->
            val at = data.readLong(); val count = data.readInt(); require(count in 0..128)
            val rows = List(count) {
                val artifact = data.readUTF(); val location = data.readUTF()
                val authority = data.readBoolean(); val status = ModelPlacementInventory.Status.valueOf(data.readUTF())
                ModelPlacementInventory.Observation(artifact, location, authority, status)
            }
            require(data.read() == -1)
            ModelInventoryHistory.capture(at, rows)
        }
    }
}
