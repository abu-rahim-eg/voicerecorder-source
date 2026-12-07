package com.fathi.voicerecorder

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/**
 * One named chain: every filter, every value and every detail, restored exactly as it was saved.
 * One file per preset, so a broken preset never takes the others with it.
 *
 * A preset saved by a build that had a filter this build no longer has is not thrown away: the rest of the
 * chain is restored and the names that are gone are reported, so nothing disappears without a word.
 */
internal data class EnhancementPreset(val name: String, val chain: OrderedAudioEffects)

internal object EnhancementPresets {
    const val VERSION = 1
    const val EXTENSION = "preset"
    private const val MAGIC = 0x454E5031
    private const val MAX_NAME = 64
    private const val MAX_ITEM_BYTES = 8 * 1024 * 1024
    /** The restored chain, plus the filter names this build no longer has. */
    data class Loaded(val name: String, val chain: OrderedAudioEffects, val missing: List<String>) {
        val complete: Boolean get() = missing.isEmpty()
        /** Words for the screen when part of the preset could not be restored. Null when nothing is missing. */
        fun note(): String? = if (missing.isEmpty()) null else "This preset names " + missing.joinToString(", ") + ", which this version does not have. The rest of the preset was restored."
    }

    fun folder(base: File) = File(base, "enhancement_presets")

    /** A file name that is safe on any storage and never collides between two different names. */
    fun fileName(name: String): String {
        val slug = name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "preset" }
        val digest = MessageDigest.getInstance("SHA-256").digest(name.trim().toByteArray(Charsets.UTF_8))
        return slug.take(40) + "-" + digest.joinToString("") { "%02x".format(it.toInt() and 0xff) }.take(8) + "." + EXTENSION
    }

    private fun requireName(name: String): String {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Give the preset a name first" }
        require(trimmed.length <= MAX_NAME) { "Preset names are at most $MAX_NAME characters" }
        return trimmed
    }

    fun encode(preset: EnhancementPreset): ByteArray {
        val name = requireName(preset.name)
        require(preset.chain.items.isNotEmpty()) { "An empty chain cannot be saved as a preset" }
        preset.chain.items.forEach { it.validate() }
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            d.writeInt(MAGIC)
            d.writeInt(VERSION)
            d.writeUTF(name)
            d.writeInt(preset.chain.items.size)
            d.writeBoolean(preset.chain.bypass)
            for (item in preset.chain.items) {
                // The kind name is stored as text so a preset survives a filter that a later build drops.
                d.writeUTF(item.kind.name)
                val bytes = OrderedEffectsFile.encode(OrderedAudioEffects(listOf(item)))
                d.writeInt(bytes.size)
                d.write(bytes)
            }
        }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): Loaded {
        val d = DataInputStream(ByteArrayInputStream(bytes))
        require(d.readInt() == MAGIC) { "This file is not an enhancement preset" }
        val version = d.readInt()
        require(version in 1..VERSION) { "This preset was saved by a newer version of the app" }
        val name = requireName(d.readUTF())
        val count = d.readInt()
        require(count in 0..64) { "This preset holds an impossible number of filters" }
        val bypass = d.readBoolean()
        val items = mutableListOf<OrderedAudioEffects.Item>()
        val missing = mutableListOf<String>()
        repeat(count) {
            val kindName = d.readUTF()
            val size = d.readInt()
            require(size in 0..MAX_ITEM_BYTES) { "This preset has a damaged filter entry" }
            val body = ByteArray(size).also { d.readFully(it) }
            val kind = OrderedAudioEffects.Kind.values().firstOrNull { it.name == kindName }
            if (kind == null) { missing += kindName; return@repeat }
            val chain = try { OrderedEffectsFile.decode(body) } catch (e: CancellationException) { throw e }
            catch (e: Exception) { throw IllegalArgumentException("This preset has a damaged entry for " + kindName + "; nothing was restored from it", e) }
            val item = chain.items.singleOrNull()
            require(item != null && item.kind == kind) { "This preset entry does not match its filter name" }
            items += item
        }
        require(items.isNotEmpty() || missing.isNotEmpty()) { "This preset holds no filters" }
        return Loaded(name, OrderedAudioEffects(items, bypass), missing)
    }

    /** Writes one preset file, replacing only that preset's own file. Nothing else is touched. */
    @Synchronized fun save(base: File, name: String, chain: OrderedAudioEffects): File {
        // The bytes are built first, so a refused preset never even creates the folder.
        val bytes = encode(EnhancementPreset(name, chain))
        val dir = folder(base)
        check(dir.isDirectory || dir.mkdirs()) { "The preset folder could not be created" }
        val target = File(dir, fileName(name))
        val temporary = File.createTempFile(".preset_", ".part", dir)
        try {
            java.io.FileOutputStream(temporary).use { it.write(bytes); it.fd.sync() }
            Files.move(temporary.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally { temporary.delete() }
        return target
    }

    /** Every readable preset, in name order. A damaged file is skipped, never deleted. */
    fun list(base: File): List<EnhancementPreset> {
        val dir = folder(base)
        if (!dir.isDirectory) return emptyList()
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith("." + EXTENSION) }
            .mapNotNull { file ->
                try { decode(file.readBytes()).let { loaded -> EnhancementPreset(loaded.name, loaded.chain) } }
                catch (e: Exception) { null }
            }
            .sortedBy { it.name }
    }

    fun delete(base: File, name: String): Boolean = File(folder(base), fileName(name)).delete()

    /** A preset by its spoken name, or by its file name when that is what the screen holds. */
    fun load(base: File, name: String): Loaded? {
        val dir = folder(base)
        val byFile = File(dir, fileName(name))
        val file = if (byFile.isFile) byFile else (dir.listFiles() ?: emptyArray()).firstOrNull { it.isFile && it.name == name }
        return file?.let { decode(it.readBytes()) }
    }
}
