package com.fathi.voicerecorder
import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/** Explicit primary designation for new captures only. Local recovery is retained visibly.
 * This does not make filesystem editors mutate provider originals. */
internal object PrimaryCaptureLibrary {
 fun registry(c:Context)=PrimaryCaptureRegistry(File(c.filesDir,"primary_captures"))
 fun journal(c:Context)=PrimaryPublicationJournal(File(c.filesDir,"primary_publications"))
 fun start(c:Context,tree:Uri,source:File,identity:DraftJournal.Identity):PrimaryPublicationJournal.Entry{val e=PrimaryPublicationJournal.Entry(UUID.randomUUID().toString(),PrimaryPublicationJournal.Phase.PENDING,tree.toString(),source.canonicalPath,source.name,identity.length,identity.sha256,System.currentTimeMillis());journal(c).start(e);return e}
 fun recordVerified(c:Context,uri:Uri,source:File,identity:DraftJournal.Identity,publication:PrimaryPublicationJournal.Entry):PrimaryCaptureRegistry.Entry{
  check(DraftJournal.identity(source)==identity){"Primary source changed after publication; local recovery retained"}
  val e=PrimaryCaptureRegistry.Entry(publication.id,uri.toString(),source.name,identity.length,identity.sha256,System.currentTimeMillis(),source.canonicalPath)
  journal(c).advance(publication.id,PrimaryPublicationJournal.Phase.VERIFIED,uri.toString());registry(c).append(e);journal(c).advance(publication.id,PrimaryPublicationJournal.Phase.REGISTERED,uri.toString());return e
 }
}
