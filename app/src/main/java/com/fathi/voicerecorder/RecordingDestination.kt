package com.fathi.voicerecorder

import android.content.*
import android.net.Uri
import android.provider.DocumentsContract as D
import java.io.File
import java.security.MessageDigest

/** Explicit SAF destination copy. Local capture remains the durable recovery/library copy.
 * No migration, overwrite, or deletion of existing documents. Provider behavior needs tests. */
internal object RecordingDestination {
 private fun prefs(c:Context)=c.getSharedPreferences("recording_destination",0)
 fun selected(c:Context):Uri?=prefs(c).getString("tree",null)?.let(Uri::parse)
 /** The folder name a person can hear, taken from the tree document id, never the whole content address. */
 fun spokenName(tree:Uri?):String{
  if(tree==null)return "off"
  val id=runCatching{android.provider.DocumentsContract.getTreeDocumentId(tree)}.getOrNull()
  val last=(id ?: tree.lastPathSegment ?: "").substringAfterLast(':').substringAfterLast('/')
  return if(last.isBlank())"the chosen folder" else last
 }
 fun primary(c:Context)=prefs(c).getBoolean("primary_new",false)
 fun setPrimary(c:Context,value:Boolean){require(!value || selected(c)!=null){"Choose a writable destination first"};check(prefs(c).edit().putBoolean("primary_new",value).commit())}
 fun clear(c:Context){check(prefs(c).edit().remove("tree").putBoolean("primary_new",false).commit())}
 fun choose(c:Context,tree:Uri){c.contentResolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
  val root=D.buildDocumentUriUsingTree(tree,D.getTreeDocumentId(tree))
  c.contentResolver.query(root,arrayOf(D.Document.COLUMN_MIME_TYPE,D.Document.COLUMN_FLAGS),null,null,null)?.use{r->check(r.moveToFirst() && r.getString(0)==D.Document.MIME_TYPE_DIR && r.getInt(1) and D.Document.FLAG_DIR_SUPPORTS_CREATE!=0){"Selected folder cannot create recordings"}} ?: error("Cannot verify recording folder")
  check(prefs(c).edit().putString("tree",tree.toString()).commit())
 }
 @Synchronized fun publish(c:Context,source:File,tree:Uri,cancelled:()->Boolean={false},created:(Uri)->Unit={}):Uri {
  check(!cancelled()){"Destination copy cancelled"};val resolver=c.contentResolver;val identity=DraftJournal.identity(source){cancelled()}
  val children=D.buildChildDocumentsUriUsingTree(tree,D.getTreeDocumentId(tree));val known=mutableSetOf<String>()
  resolver.query(children,arrayOf(D.Document.COLUMN_DOCUMENT_ID,D.Document.COLUMN_DISPLAY_NAME),null,null,null)?.use{r->while(r.moveToNext()){known.add(r.getString(0));check(r.getString(1)!=source.name){"Destination filename already exists; local recording retained"}}} ?: error("Cannot inventory recording destination")
  val parent=D.buildDocumentUriUsingTree(tree,D.getTreeDocumentId(tree));val made=D.createDocument(resolver,parent,"application/octet-stream",source.name) ?: error("Cannot create destination recording")
  check(D.getDocumentId(made) !in known){"Provider returned an existing document; not written or deleted"}
  var safe=false;resolver.query(made,arrayOf(D.Document.COLUMN_SIZE,D.Document.COLUMN_DISPLAY_NAME),null,null,null)?.use{r->safe=r.moveToFirst() && !r.isNull(0) && r.getLong(0)==0L && r.getString(1)==source.name}
  check(safe){"Provider did not prove a new empty recording; local copy retained"}
  var complete=false
  try {created(made);resolver.openOutputStream(made,"w")?.use{out->source.inputStream().use{input->val buffer=ByteArray(65536);var copied=0L;var emptyReads=0;while(true){check(!cancelled()){"Destination copy cancelled"};val n=input.read(buffer);if(n<0)break;if(n==0){check(++emptyReads<=16){"Local source made no progress"};continue};emptyReads=0;copied+=n;check(copied<=identity.length){"Local recording grew during copy"};out.write(buffer,0,n)};check(copied==identity.length){"Local recording shrank during copy"}}} ?: error("Cannot write destination recording")
   val digest=MessageDigest.getInstance("SHA-256");var bytes=0L;var emptyReads=0
   resolver.openInputStream(made)?.use{input->val buffer=ByteArray(65536);while(true){check(!cancelled()){"Destination copy cancelled"};val n=input.read(buffer);if(n<0)break;if(n==0){check(++emptyReads<=16){"Destination provider made no read progress"};continue};emptyReads=0;bytes+=n;check(bytes<=identity.length);digest.update(buffer,0,n)}} ?: error("Cannot verify destination recording")
   check(bytes==identity.length && digest.digest().joinToString(""){"%02x".format(it)}==identity.sha256){"Destination copy verification failed"}
   check(!cancelled());check(DraftJournal.identity(source){cancelled()}==identity){"Local recording changed during copy"};complete=true;return made
  }finally{if(!complete)runCatching{D.deleteDocument(resolver,made)}}
 }
}
