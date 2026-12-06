package com.fathi.voicerecorder

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.IOException

/** Known-location inventory; private exact-pin recovery is included in installed-model access. */
internal object AndroidModelInventory {
    data class Scan(val report: ModelPlacementInventory.Report, val snapshot: ModelInventoryHistory.Snapshot)
    fun scan(context: Context, cancelled: () -> Boolean = { false }): Scan {
        val selected = RoomModelFolder.selected(context)
        val root = LargeModelStore.root()
        fun legacy(name: String): java.io.InputStream? {
            if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
                throw IOException("Reusable model storage permission unavailable")
            }
            return ModelInventoryFile.open(root, name)
        }
        val candidates = mutableListOf<ModelInventoryScanner.Candidate>()
        for (pin in ModelStoragePolicy.installed) {
            when (pin.location) {
                ModelStoragePolicy.Location.BUNDLED -> {
                    candidates += ModelInventoryScanner.Candidate(pin, "Installed asset or verified private repair: " + pin.name, true) {
                        BundledModelAccess.open(context,pin.name)
                    }
                    candidates += ModelInventoryScanner.Candidate(pin, "Known legacy reusable location: " + pin.name, false) { legacy(pin.name) }
                }
                ModelStoragePolicy.Location.REUSABLE -> {
                    if (selected != null) {
                        candidates += ModelInventoryScanner.Candidate(pin, ModelInventoryLocation.selectedRoom(selected.toString()), true) {
                            RoomModelFolder.openForInventory(context, selected, cancelled)
                        }
                    }
                    candidates += ModelInventoryScanner.Candidate(pin, "Default reusable Room model location", selected == null) { legacy(pin.name) }
                }
            }
        }
        val observations = ModelInventoryScanner.scan(candidates, cancelled)
        return Scan(ModelPlacementInventory.report(observations), ModelInventoryHistory.capture(System.currentTimeMillis(), observations))
    }
}
