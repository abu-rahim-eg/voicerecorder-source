package com.fathi.voicerecorder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin

class NormalizeNoticeTest {
 private fun tone():Pair<File,File>{
  val root=Files.createTempDirectory("normalize-notice").toFile();val input=File(root,"tone.wav")
  RandomAccessFile(input,"rw").use{out->out.write(ByteArray(44));repeat(32000){out.writeInt(Integer.reverseBytes((0.25*sin(2*PI*440*it/16000.0)).toFloat().toBits()))};WavIO.header(out,128000,16000,1,32)}
  return input to root
 }
 // The ceiling and its headroom can stop a loudness target being reached. Applying less must never happen in silence.
 @Test fun aNormalizeThatCannotReachItsTargetSaysSo(){
  val(input,root)=tone()
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE))
  val list=chain.replace(chain.items.single().copy(normalization=Normalization.Request(Normalization.Mode.LUFS,3.0,-1.0)))
  val messages=mutableListOf<String>()
  OrderedEffectsRender.renderWithProgress(null,input,root,list,{messages.add(it)}).use{
   assertTrue(messages.toString(),messages.any{it.startsWith("Normalize could not reach the requested loudness")&&it.contains("instead of")})
  }
 }
 // The same filter, reaching its target, stays quiet: the notice is for the case that matters only.
 @Test fun aNormalizeThatReachesItsTargetStaysQuiet(){
  val(input,root)=tone()
  val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.NORMALIZE))
  val list=chain.replace(chain.items.single().copy(normalization=Normalization.Request(Normalization.Mode.PEAK,-12.0)))
  val messages=mutableListOf<String>()
  OrderedEffectsRender.renderWithProgress(null,input,root,list,{messages.add(it)}).use{
   assertTrue(messages.toString(),messages.none{it.startsWith("Normalize could not reach")})
  }
 }
}
