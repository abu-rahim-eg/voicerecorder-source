package com.fathi.voicerecorder

import android.content.Context
import android.os.Environment

/** Pinned installed-model reader. Small models stay bundled; room uses its explicit reusable store. */
internal object LargeModelStore {
    private val mutableStatus=kotlinx.coroutines.flow.MutableStateFlow<Map<String,PersistentModelStore.Status>>(emptyMap())
    val status: kotlinx.coroutines.flow.StateFlow<Map<String,PersistentModelStore.Status>> = mutableStatus
    @Volatile private var privateBase: java.io.File? = null
    @Volatile private var appContext: Context? = null
    /** Called once by the Application. The chosen models folder and the app-private fallback are both read from here. */
    fun attach(context: Context) { privateBase = context.applicationContext.filesDir; appContext = context.applicationContext }
    /** The application context, for the folder he picked for the models. */
    fun context(): Context? = appContext
    /** App-private home of every downloaded model before the Studio Pro root existed. Read fallback. */
    fun appPrivateRoot(): java.io.File = java.io.File(checkNotNull(privateBase) { "App storage is not ready yet" }, "models")
    /** Studio Pro models when that folder accepts a new file, otherwise the app-private home, with the reason logged. */
    fun modelRoot(): java.io.File {
        val place = StudioPro.models()
        if (place.reason == null) return place.dir
        AppLog.log("Models folder fell back to app storage: " + place.reason)
        return appPrivateRoot()
    }
    /** The pinned store over the chosen models folder, still able to read the earlier app-private copies. */
    fun store() = PersistentModelStore(modelRoot(), appPrivateRoot())
    fun checkExisting(cancelled: () -> Boolean = {false}) {
        val store=store()
        mutableStatus.value=LargeModelCatalog.models.associate { it.name to store.inspect(it.name,it.bytes,it.sha256,cancelled) }
        AppLog.log("Model open check: " + mutableStatus.value.entries.joinToString { it.key + "=" + it.value.name })
    }
    fun root() = java.io.File(Environment.getExternalStorageDirectory(), "مسجل الصوت")
    @Synchronized fun download(name: String,cancelled: () -> Boolean = {false}): ByteArray {
        val model=LargeModelCatalog.models.single {it.name==name}
        val bytes=store().load(model.name,model.bytes,model.sha256, {
            PinnedModelDownload.read(model.downloadUrl,model.bytes,model.sha256,cancelled).inputStream()
        },cancelled)
        mutableStatus.value=mutableStatus.value+(name to PersistentModelStore.Status.VERIFIED)
        AppLog.log("Reusable model download or verified reuse complete: "+name)
        return bytes
    }
    @Synchronized fun read(context: Context, name: String, size: Int, sha: String, cancelled: () -> Boolean = {false}): ByteArray {
        val artifact=ModelStoragePolicy.bundled(name,size,sha)
        return ModelStoragePolicy.read(artifact,{BundledModelAccess.open(context,it)},
            {error("Reusable model requires its explicit selected-folder reader")},cancelled)
    }
}
