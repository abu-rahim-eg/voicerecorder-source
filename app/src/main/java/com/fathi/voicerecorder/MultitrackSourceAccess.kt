package com.fathi.voicerecorder

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.FileInputStream

/** Explicit read-only opener. No remote download, cache copy, or automatic relink fallback. */
internal object MultitrackSourceAccess {
 fun interface Opener {fun open(reference:String):DocumentWavSource}
 val local=Opener {reference->
  require(reference.startsWith('/')) {"Document source needs a provider opener"}
  val stream=FileInputStream(File(reference))
  try {DocumentWavSource(stream.channel)} catch(e:Exception) {ResourceCleanup.afterFailure(e,{stream.close()});throw e}
 }
 fun documents(resolver:ContentResolver)=Opener {reference->
  if(reference.startsWith("content://"))DocumentWavSource.open(resolver,Uri.parse(reference))
  else local.open(reference)
 }
 fun resolver(opener:Opener)=MultitrackSources.Resolver {reference,cancelled->
  opener.open(reference).use {source->
   val before=source.identity(cancelled);val info=source.info
   check(source.identity(cancelled)==before) {"Source changed during inspection"}
   MultitrackSources.Observed(before,info.dataSize/info.frameSize,info.sampleRate,info.channels)
  }
 }
 /** Render-owned LRU. Bounded descriptors, no audio staging; close before publication. */
 class ReadSession(private val opener:Opener,private val maxOpen:Int=4):AutoCloseable {
  init{require(maxOpen in 1..16)}
  private val handles=linkedMapOf<String,DocumentWavSource>()
  private var closed=false
  val reader=MultitrackMixer.Reader{source,start,count->
   check(!closed){"Source read session closed"}
   val input=handles.remove(source.reference) ?: run{
    if(handles.size>=maxOpen){val key=handles.keys.first();val old=handles.remove(key);old?.close()}
    opener.open(source.reference)
   }
   handles[source.reference]=input
   val info=input.info
   check(info.sampleRate==source.rate && info.channels==source.channels && info.dataSize/info.frameSize==source.frames){"Source format changed during mix"}
   input.read(start,count)
  }
  override fun close(){if(!closed){closed=true;val owned=handles.values.toList();handles.clear();ResourceCleanup.all(*owned.map{input->{input.close()}}.toTypedArray())}}
 }
 fun reader(opener:Opener)=MultitrackMixer.Reader {source,start,count->
  opener.open(source.reference).use {input->
   val info=input.info
   check(info.sampleRate==source.rate && info.channels==source.channels && info.dataSize/info.frameSize==source.frames) {"Source format changed during mix"}
   input.read(start,count)
  }
 }
}
