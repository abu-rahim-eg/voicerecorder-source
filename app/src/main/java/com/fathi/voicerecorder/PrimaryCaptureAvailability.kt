package com.fathi.voicerecorder

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/** Current provider metadata check, not a re-hash or durable availability promise. Call off UI. */
internal object PrimaryCaptureAvailability {
 data class Metadata(val name:String?,val bytes:Long?)
 fun validate(entry:PrimaryCaptureRegistry.Entry,metadata:Metadata){entry.validate();check(metadata.name==entry.name){"Primary document was renamed or provider returned another name"};check(metadata.bytes!=null && metadata.bytes==entry.bytes){"Primary document size changed or is unavailable"}}
 fun check(context:Context,entry:PrimaryCaptureRegistry.Entry){
  val uri=Uri.parse(entry.uri)
  context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE),null,null,null)?.use{cursor->
   check(cursor.moveToFirst()){"Primary document unavailable"};val name=if(cursor.isNull(0))null else cursor.getString(0);val size=if(cursor.isNull(1))null else cursor.getLong(1);check(!cursor.moveToNext()){"Provider returned ambiguous primary metadata"};validate(entry,Metadata(name,size))
  } ?: error("Cannot inspect primary document")
 }
}
