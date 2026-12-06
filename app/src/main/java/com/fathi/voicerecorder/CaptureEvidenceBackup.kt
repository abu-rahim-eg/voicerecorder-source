package com.fathi.voicerecorder

import java.io.*

/** Versioned bounded backup. Imported claims retain their original kind/environment/date,
 * never become newly verified device results. Validate the entire input before append. */
internal object CaptureEvidenceBackup {
 private const val MAGIC=0x56524531
 fun export(entries:List<CaptureEvidenceHistory.Entry>,output:OutputStream){require(entries.size<=1000);entries.forEach{it.validate()};require(entries.sumOf{it.environment.length.toLong()+it.configuration.length+it.summary.length}<=8*1024*1024){"Evidence backup too large"};val out=DataOutputStream(output);out.writeInt(MAGIC);out.writeInt(entries.size);for(e in entries){e.validate();out.writeLong(e.time);out.writeUTF(e.kind.name);out.writeUTF(e.environment);out.writeUTF(e.configuration);out.writeUTF(e.summary)};out.flush()}
 fun read(input:InputStream):List<CaptureEvidenceHistory.Entry>{val data=DataInputStream(input);require(data.readInt()==MAGIC){"Not a supported capture evidence backup"};val count=data.readInt();require(count in 0..1000);val result=ArrayList<CaptureEvidenceHistory.Entry>();var characters=0L
  repeat(count){val e=CaptureEvidenceHistory.Entry(data.readLong(),CaptureEvidenceHistory.Kind.valueOf(data.readUTF()),data.readUTF(),data.readUTF(),data.readUTF());e.validate();characters+=e.environment.length+e.configuration.length+e.summary.length;require(characters<=8*1024*1024){"Evidence backup too large"};result.add(e)};require(data.read()== -1){"Unexpected trailing backup data"};return result
 }
 fun restore(history:CaptureEvidenceHistory,entries:List<CaptureEvidenceHistory.Entry>):Int {require(entries.size<=1000);entries.forEach{it.validate()};require(entries.sumOf{it.environment.length.toLong()+it.configuration.length+it.summary.length}<=8*1024*1024){"Evidence import too large"};val existing=history.list(1000);require(existing.corruptFiles==0){"Unreadable history entries prevent safe duplicate checking"};require(!existing.truncated){"History exceeds safe duplicate-check limit; restore refused"};val prefix="Imported evidence, not reverified.\n";fun normalized(e:CaptureEvidenceHistory.Entry)=e.copy(summary=e.summary.removePrefix(prefix))
  entries.forEach{require(normalized(it).summary.length+prefix.length<=16384){"Imported summary too long to label safely"}}
  val known=existing.entries.map{normalized(it)}.toMutableSet();var added=0
  for(raw in entries){val e=normalized(raw);require(e.summary.length+prefix.length<=16384){"Imported summary too long to label safely"};if(known.add(e)){history.append(e.copy(summary=prefix+e.summary));added++}};return added
 }
}
