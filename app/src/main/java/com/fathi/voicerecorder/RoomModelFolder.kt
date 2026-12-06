package com.fathi.voicerecorder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as D

/** Explicit room-model folder only. Never moves existing models or changes recording/preset locations. */
internal object RoomModelFolder {
 private const val PREF="room_model_location"
 fun selected(context: Context): Uri?=context.getSharedPreferences(PREF,0).getString("tree",null)?.let(Uri::parse)
 @Synchronized fun choose(context: Context,tree: Uri) {
  context.contentResolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
  check(context.getSharedPreferences(PREF,0).edit().putString("tree",tree.toString()).remove("active_name").commit()) {"Could not save model folder choice"}
 }
 private fun activeName(context:Context)=context.getSharedPreferences(PREF,0).getString("active_name",RoomModel.NAME)!!.also{require(it.matches(Regex("[a-zA-Z0-9._-]+[.]onnx")))}
 private fun listing(context:Context,tree:Uri,cancelled:()->Boolean,targetName:String=activeName(context)):ModelFolderScan.Result {
  val resolver=context.contentResolver
  val children=D.buildChildDocumentsUriUsingTree(tree,D.getTreeDocumentId(tree))
  if(cancelled())throw java.util.concurrent.CancellationException("Model folder scan cancelled")
  return resolver.query(children,arrayOf(D.Document.COLUMN_DOCUMENT_ID,D.Document.COLUMN_DISPLAY_NAME),null,null,null)?.use{cursor->
   ModelFolderScan.scan(targetName,{
    if(cursor.moveToNext())ModelFolderScan.Entry(cursor.getString(0) ?: "",cursor.getString(1) ?: "")else null
   },cancelled)
  } ?: throw java.io.IOException("Cannot inspect selected model folder")
 }
 private fun child(context:Context,tree:Uri,cancelled:()->Boolean):Uri? = listing(context,tree,cancelled).match?.let{D.buildDocumentUriUsingTree(tree,it)}
 /** Read-only inventory opener. Never calls load/download/create or requests permission. */
 fun openForInventory(context:Context,tree:Uri,cancelled:()->Boolean):java.io.InputStream? {
  val found=child(context,tree,cancelled)
  if(cancelled())throw java.util.concurrent.CancellationException("Model inventory cancelled")
  return found?.let{context.contentResolver.openInputStream(it) ?: throw java.io.IOException("Cannot open selected model")}
 }
 @Synchronized
 fun load(context: Context,download: Boolean,repair:Boolean=false,allowNetwork:Boolean=download,cancelled: ()->Boolean): ByteArray {
  // The shared models folder he picks is the home of this model; it survives the app being deleted.
  if(ModelFolder.selected(context)!=null){
   ModelFolder.read(context,RoomModel.NAME,RoomModel.BYTES,RoomModel.SHA,cancelled)?.let{return it}
   if(download){
    val bytes=PinnedModelDownload.read(RoomModel.URL,RoomModel.BYTES,RoomModel.SHA,cancelled)
    ModelFolder.save(context,RoomModel.NAME,bytes,RoomModel.SHA,cancelled)
    return bytes
   }
  }
  val tree=selected(context) ?: return if(!allowNetwork) RoomModel.read(cancelled) else if(download && repair) RoomModel.repair(cancelled) else if(download) RoomModel.download(cancelled) else RoomModel.read(cancelled)
  val resolver=context.contentResolver
  fun checked(uri: Uri)=resolver.openInputStream(uri)?.use {PinnedModelBytes.read(it,RoomModel.BYTES,RoomModel.SHA,cancelled)} ?: error("Cannot open selected model")
  var invalid:Uri?=null
  child(context,tree,cancelled)?.let {
   try{return checked(it)}catch(e:java.util.concurrent.CancellationException){throw e}catch(e:IllegalStateException){if(!repair)throw e;invalid=it}catch(e:java.io.EOFException){if(!repair)throw e;invalid=it}
  }
  val targetName=if(invalid!=null)"dereverb-room-"+RoomModel.SHA.take(12)+"-"+java.util.UUID.randomUUID()+".onnx" else activeName(context)
  check(download) {"Room model missing from selected folder. Use Download or verify reusable room model."}
  // Migrate only exact reviewed default bytes into a missing/repaired selected destination.
  // The old model remains untouched; inference never falls back between locations.
  val legacy=try {ModelInventoryFile.open(LargeModelStore.modelRoot(),RoomModel.NAME)?.use{PinnedModelBytes.read(it,RoomModel.BYTES,RoomModel.SHA,cancelled)}}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){null}
  val bytes=legacy ?: run{check(allowNetwork){"Room model needs your explicit Download or Repair action; no automatic external download"};PinnedModelDownload.read(RoomModel.URL,RoomModel.BYTES,RoomModel.SHA,cancelled)}
  if(cancelled())throw java.util.concurrent.CancellationException("Model download cancelled")
  // Recheck before creation. An existing target is never opened for writing.
  val finalListing=listing(context,tree,cancelled,targetName)
  finalListing.match?.let{return checked(D.buildDocumentUriUsingTree(tree,it))}
  val known=finalListing.ids
  if(cancelled())throw java.util.concurrent.CancellationException("Model save cancelled")
  val parent=D.buildDocumentUriUsingTree(tree,D.getTreeDocumentId(tree))
  val made=D.createDocument(resolver,parent,"application/octet-stream",targetName) ?: error("Could not create room model in selected folder")
  check(D.getDocumentId(made) !in known) {"Provider returned an existing file; not written or deleted"}
  // Refuse to write unless the newly returned identity has the exact name and zero size.
  var safe=false
  resolver.query(made,arrayOf(D.Document.COLUMN_SIZE,D.Document.COLUMN_DISPLAY_NAME),null,null,null)?.use {c ->safe=c.moveToFirst() && !c.isNull(0) && c.getLong(0)==0L && c.getString(1)==targetName}
  check(safe) {"Provider did not prove a new empty file; no model bytes written"}
  var complete=false
  try {
   resolver.openOutputStream(made,"w")?.use {out ->var at=0;while(at<bytes.size){if(cancelled())throw java.util.concurrent.CancellationException("Model save cancelled");val n=minOf(65536,bytes.size-at);out.write(bytes,at,n);at+=n}} ?: error("Cannot write selected model")
   val verified=checked(made)
   if(cancelled())throw java.util.concurrent.CancellationException("Model save cancelled")
   if(invalid!=null)check(context.getSharedPreferences(PREF,0).edit().putString("active_name",targetName).commit()){"Cannot save repaired model location"}
   complete=true;return verified
  } finally {if(!complete)AppLog.error("Incomplete new Room model retained for inspection: "+made)}
 }
}
