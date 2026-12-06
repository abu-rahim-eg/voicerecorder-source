package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class DraftProcessorSourceTest {
 private fun source(root:File)=File(root,"source.wav").also{file->RandomAccessFile(file,"rw").use{out->out.write(ByteArray(44));repeat(16000){val bits=.1f.toBits();repeat(4){out.write(bits ushr(it*8))}};WavIO.header(out,64000,16000,1,32)}}
 @Test fun mutationAfterStableSnapshotCannotPublishAnyProcessorOutput(){
  val renderers=listOf<(File,File,()->Boolean)->Unit>(
   {input,out,cancel->GapShortening.render(input,out,GapShortening.Parameters(amount=0),cancel);Unit},
   {input,out,cancel->DynamicsAudio.render(input,out,DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.COMPRESSOR),cancel);Unit},
   {input,out,cancel->ClickRepair.render(input,out,ClickRepair.Parameters(amount=0),cancel);Unit},
   {input,out,cancel->IntervalRepair.render(input,out,IntervalRepair.Parameters(0,500,amount=0),cancel)},
   {input,out,cancel->LookaheadLimiter.render(input,out,DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.LIMITER),cancel);Unit},
   {input,out,cancel->OversampledSaturation.render(input,out,DynamicsAudio.Parameters(kind=DynamicsAudio.Kind.SATURATION,oversampling=8),cancel);Unit},
   {input,out,cancel->LevelWavRender.render(input,out,1.0,cancel)},
   {input,out,cancel->HumRepair.render(input,out,HumRepair.Parameters(),cancel);Unit},
   {input,out,cancel->TimeSelectionEdit.render(input,out,0,500,TimeSelectionEdit.Mode.SILENCE,cancel);Unit},
   {input,out,cancel->GtcrnAudio.render(input,out,GtcrnAudio.SpectrumProcessor{it},100,cancel)},
   {input,out,cancel->MonoPreparation.render(input,out,16000,cancel)}
  )
  for(render in renderers){
   val root=Files.createTempDirectory("draft-source-mutation").toFile()
   try{
    val input=source(root);val out=File(root,"out.wav");var changed=false
    try{render(input,out){
     if(!changed && root.listFiles()!!.any{it.name.startsWith(".") && it.name.contains("render_")}){
      RandomAccessFile(input,"rw").use{it.seek(44);it.write(1)};changed=true
     }
     false
    };fail()}catch(_:IllegalStateException){}
    assertTrue(changed);assertFalse(out.exists());assertEquals(listOf("source.wav"),root.list()!!.toList())
   }finally{root.deleteRecursively()}
  }
 }
}
