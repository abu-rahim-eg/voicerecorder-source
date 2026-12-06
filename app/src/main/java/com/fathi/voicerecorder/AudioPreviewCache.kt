package com.fathi.voicerecorder

import java.io.*
import java.security.MessageDigest

/** Session-local full-quality preview cache. Never substitutes another source/settings/timeline.
 * No live-file eviction: players may still own prior entries until the parent session closes. */
internal class AudioPreviewCache(ownerRoot:File,private val maximumEntries:Int=3,private val maximumBytes:Long=256L*1024*1024){
 private val owner=ownerRoot.canonicalFile
 init{require(maximumEntries in 1..16 && maximumBytes>0)}
 private data class Entry(val snapshot:OrderedEffectsAudition.Snapshot,val bytes:Long,val identities:List<DraftJournal.Identity>)
 private val entries=linkedMapOf<String,Entry>()
 private var bytes=0L
 fun key(source:DraftJournal.Identity,rate:Int,channels:Int,edits:AudioEditList,filters:OrderedAudioEffects):String {
  val decisions=AudioEditListFile.Decisions(source,rate,channels,edits,filters)
  return MessageDigest.getInstance("SHA-256").digest(AudioEditListFile.encode(decisions)).joinToString(""){"%02x".format(it)}
 }
 fun find(key:String,requestRoot:File,cancelled:()->Boolean={false}):OrderedEffectsAudition.Snapshot?{
  if(requestRoot.canonicalFile!=owner)return null
  val entry=entries[key] ?: return null
  return try{
   entry.snapshot.verify(cancelled)
   // Each per-stage pair is part of the cached audition, not just whole-list output.
   for(identity in entry.identities)check(DraftJournal.identity(File(identity.path),cancelled)==identity){"Cached stage changed"}
   entry.snapshot
  }catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){entries.remove(key);bytes-=entry.bytes;null}
 }
 /** False means the result remains usable but is not retained in cache. Parent owns all files. */
 fun remember(key:String,snapshot:OrderedEffectsAudition.Snapshot):Boolean{
  if(snapshot.directory.canonicalFile.parentFile!=owner)return false
  if(key in entries)return true
  if(entries.size>=maximumEntries)return false
  var total=0L
  for(file in snapshot.directory.walkTopDown().filter{it.isFile}){
   val length=file.length();if(length>maximumBytes-total)return false;total+=length
  }
  if(total>maximumBytes-bytes)return false
  val identities=snapshot.pairs.flatMap{listOf(it.input,it.result)}.distinctBy{it.canonicalPath}.map{DraftJournal.identity(it)}
  entries[key]=Entry(snapshot,total,identities);bytes+=total;return true
 }
 fun forget(){entries.clear();bytes=0}
 val count:Int get()=entries.size
}
