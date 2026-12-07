package com.fathi.voicerecorder

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CancellationException

/** Byte-preserving import. Never deletes or modifies source, no decoder/conversion claim. */
internal object AudioImport {
    enum class Choice { NEW, REPLACE, NUMBERED }
    private val extensions=setOf("flac","mp3","wav","m4a","amr","ogg","aac","opus")
    /** True when the library would accept this file name as it is. Nothing is converted. */
    fun accepts(name: String): Boolean = File(name).extension.lowercase() in extensions
    fun target(root: File,name: String): File {
        require(name.isNotBlank() && name==name.trim() && name!="." && name!=".." &&
            name.none { it=='/' || it=='\\' || it.code<32 } && !name.startsWith("temp_")) { "Choose a plain filename that does not start with temp_" }
        val file=File(root,name)
        require(file.extension.lowercase() in extensions) { "Library currently accepts FLAC, MP3, WAV, M4A, AMR, OGG, AAC or OPUS filenames. No conversion is applied." }
        require(file.canonicalFile.parentFile==root.canonicalFile && !Files.isSymbolicLink(file.toPath())) { "Unsafe destination" }
        return file
    }
    fun numbered(root: File,name: String): File {
        val base=target(root,name)
        for(n in 1..100000) {
            val candidate=target(root,base.nameWithoutExtension+" ("+n+")."+base.extension)
            if(!candidate.exists()) return candidate
        }
        error("No free numbered filename")
    }
    fun copy(root: File,name: String,choice: Choice,expected: DraftJournal.Identity?=null,
             cancelled: ()->Boolean={false},open: ()->InputStream): File {
        fun checkCancel() { if(cancelled()) throw CancellationException("Import cancelled") }
        checkCancel()
        require(root.isDirectory && !Files.isSymbolicLink(root.toPath())) { "Recordings folder unavailable" }
        val requested=target(root,name)
        val output=if(choice==Choice.NUMBERED) numbered(root,name) else requested
        if(choice==Choice.REPLACE) {
            require(expected!=null && output.isFile && DraftJournal.identity(output,cancelled)==expected) { "Existing recording changed. Select import again." }
        } else require(!output.exists()) { "Filename already in use" }
        val stage=File(root,"temp_import_"+UUID.randomUUID()+".part")
        checkCancel()
        try {
            val digest=MessageDigest.getInstance("SHA-256");var size=0L
            open().use { input ->java.io.FileOutputStream(stage).use { out ->
                val buffer=ByteArray(64*1024)
                while(true) {
                    checkCancel();val n=input.read(buffer);if(n<0) break
                    if(n==0) { val single=input.read();if(single<0) break;out.write(single);digest.update(single.toByte());size++ }
                    else { out.write(buffer,0,n);digest.update(buffer,0,n);size+=n }
                }
                require(size>0) { "Selected file is empty" };out.fd.sync()
            } }
            checkCancel();val saved=DraftJournal.identity(stage,cancelled)
            val hash=digest.digest().joinToString("") { "%02x".format(it) }
            check(stage.length()==size && saved.sha256==hash) { "Imported bytes failed verification" }
            target(root,output.name);checkCancel()
            // Selecting a document already backed by this exact destination is a no-op.
            if(choice==Choice.REPLACE && expected?.sha256==hash && expected.length==size) {
                check(DraftJournal.identity(output,cancelled)==expected) { "Existing recording changed during import. Nothing replaced." }
                checkCancel();return output
            }
            if(choice==Choice.REPLACE) {
                check(DraftJournal.identity(output,cancelled)==expected) { "Existing recording changed during import. Nothing replaced." }
                Files.move(stage.toPath(),output.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
            } else {
                // Default move rejects a late collision, no REPLACE_EXISTING option.
                Files.move(stage.toPath(),output.toPath())
            }
            return output
        } finally { stage.delete() }
    }
}
