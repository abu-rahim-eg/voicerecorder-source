package com.fathi.voicerecorder

import java.io.File
import java.util.UUID
import java.util.concurrent.CancellationException

/** Explicit separate working copy, with no resampling or hidden channel conversion. */
internal object AudioToolsPreparation {
 fun render(input:File,root:File,cancelled:()->Boolean={false},decode:(File,File,()->Boolean)->Unit={a,b,c->RoomDecode.render(a,b,c)}):Recording {
  fun checkCancelled(){if(cancelled())throw CancellationException("Audio preparation cancelled")}
  checkCancelled()
  val identity=DraftJournal.identity(input,cancelled)
  val decoded=File(root,"decoded_"+UUID.randomUUID()+".wav")
  try{
   decode(input,decoded,cancelled);checkCancelled()
   val info=WavIO.read(decoded)
   require(info.channels in 1..2 && info.sampleRate in 8000..192000){"Unsupported decoded sample rate or channels"}
   check(DraftJournal.identity(input,cancelled)==identity){"Original changed while preparing"}
   val target=File(input.absoluteFile.parentFile,input.nameWithoutExtension+"_tools_work_"+UUID.randomUUID().toString().take(8)+".wav")
   VerifiedAudioCopy.save(decoded,DraftJournal.identity(decoded,cancelled),target,root,cancelled)
   return Recording(target,target.name,target.length(),target.lastModified(),"wav",info.dataSize/info.frameSize*1000/info.sampleRate)
  }finally{decoded.delete()}
 }
}
