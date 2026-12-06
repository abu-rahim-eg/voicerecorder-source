package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.util.concurrent.CancellationException

/** Which large models are not where they should be, in words he can hear.
 * Presence and size only: the full SHA-256 check runs when a filter loads its model. */
internal object ModelReadiness {
    data class Pin(val name: String, val bytes: Int, val sha: String)
    data class Item(val key: String, val spoken: String, val pins: List<Pin>, val legacyFolder: String)

    private val deepFilter = Item(
        "deepfilter", "DeepFilterNet3 noise removal",
        listOf(Pin(DeepFilterModel.NAME, DeepFilterModel.BYTES, DeepFilterModel.SHA256)), "DeepFilterNet3-pinned"
    )
    private val fullSubNet = Item(
        "fullsubnet", "FullSubNet noise removal",
        listOf(
            Pin(FullSubNetModels.fullband.name, FullSubNetModels.fullband.bytes, FullSubNetModels.fullband.sha256),
            Pin(FullSubNetModels.subband.name, FullSubNetModels.subband.bytes, FullSubNetModels.subband.sha256)
        ), "FullSubNet-58-v1"
    )
    private val room = Item(
        "room", "Room dereverb",
        listOf(Pin(RoomModel.NAME, RoomModel.BYTES, RoomModel.SHA)), ""
    )

    fun items(): List<Item> = listOf(deepFilter, fullSubNet, room)

    /** True when this model is in the chosen folder, or already in app storage from an earlier install. */
    fun present(context: Context, item: Item, cancelled: () -> Boolean = { false }): Boolean {
        val inFolder = runCatching { item.pins.all { ModelFolder.has(context, it.name, it.bytes, cancelled) } }.getOrDefault(false)
        if (inFolder) return true
        return item.pins.all { pin -> legacy(item, pin).let { it.isFile && it.length() == pin.bytes.toLong() } }
    }

    /** The copy an earlier version of the app installed, kept as a fallback. Never moved or deleted. */
    fun legacy(item: Item, pin: Pin): File {
        val root = LargeModelStore.modelRoot()
        return when (item.key) {
            "deepfilter" -> File(File(root, item.legacyFolder), pin.name)
            "fullsubnet" -> File(FullSubNetModelStore.legacyFolder(), pin.name)
            else -> File(root, pin.name)
        }
    }

    fun missing(context: Context, cancelled: () -> Boolean = { false }): List<Item> =
        items().filter { item ->
            if (cancelled()) throw CancellationException("Model check cancelled")
            !present(context, item, cancelled)
        }

    /** One plain sentence naming what is missing and where it belongs. */
    fun describe(context: Context, item: Item): String =
        item.spoken + " is not in " + ModelFolder.describe(context) + ". Choose the models folder, or download the model again."
}
