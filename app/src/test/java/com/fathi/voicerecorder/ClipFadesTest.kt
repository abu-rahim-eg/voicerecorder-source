package com.fathi.voicerecorder
import org.junit.Test
import org.junit.Assert.*
class ClipFadesTest {
 private fun project()=MultitrackProject("Fades",48000,listOf(MultitrackProject.Source("s","/original.wav",100,48000,2,MultitrackProject.ContentIdentity(100,"a".repeat(64)))),listOf(MultitrackProject.Track("t","Track",listOf(MultitrackProject.Clip("a","s",0,10,0),MultitrackProject.Clip("b","s",0,10,6)))))
 @Test fun linearEdgesAndMiddleAreExact(){val c=project().tracks[0].clips[0].copy(fadeInFrames=3,fadeOutFrames=3);assertEquals(0.0,ClipFades.amplitude(c,0),0.0);assertEquals(.5,ClipFades.amplitude(c,1),0.0);assertEquals(1.0,ClipFades.amplitude(c,2),0.0);assertEquals(1.0,ClipFades.amplitude(c,6),0.0);assertEquals(.5,ClipFades.amplitude(c,8),0.0);assertEquals(0.0,ClipFades.amplitude(c,9),0.0)}
 @Test fun equalPowerHasCorrectMidpoint(){val c=project().tracks[0].clips[0].copy(fadeInFrames=3,fadeCurve=ClipFades.Curve.EQUAL_POWER);assertEquals(kotlin.math.sqrt(.5),ClipFades.amplitude(c,1),1e-15)}
 @Test fun invalidOrOverlappingOwnEdgesRefused(){for(pair in listOf(-1L to 0L,11L to 0L,6L to 5L))try{ClipFades.set(project(),"a",pair.first,pair.second,ClipFades.Curve.LINEAR);fail()}catch(_:IllegalArgumentException){}}
 @Test fun crossfadeChangesOnlyPairedEdgesNeverPositionOrSource(){val p=project();val q=ClipFades.crossfade(p,"a","b",ClipFades.Curve.LINEAR);val a=q.tracks[0].clips[0];val b=q.tracks[0].clips[1];assertEquals(4L,a.fadeOutFrames);assertEquals(4L,b.fadeInFrames);assertEquals(0L,a.position);assertEquals(6L,b.position);assertEquals(p.sources,q.sources);assertEquals(0L,p.tracks[0].clips[0].fadeOutFrames)}
 @Test fun linearCrossfadeIdenticalAudioDoesNotDipOrBoost(){val q=ClipFades.crossfade(project(),"a","b",ClipFades.Curve.LINEAR);val samples=MultitrackMixer.block(q,0,16,MultitrackMixer.Reader{_,_,count->FloatArray(count*2){.25f}});for(i in samples.indices)assertEquals(.25f,samples[i],1e-7f)}
 @Test fun equalPowerCrossfadeSquaredGainsSumToOne(){val q=ClipFades.crossfade(project(),"a","b",ClipFades.Curve.EQUAL_POWER);val a=q.tracks[0].clips[0];val b=q.tracks[0].clips[1];repeat(4){i->val x=ClipFades.amplitude(a,6L+i);val y=ClipFades.amplitude(b,i.toLong());assertEquals(1.0,x*x+y*y,1e-15)}}
 @Test fun mixerUsesSameEnvelopeOnBothStereoChannels(){val p=ClipFades.set(project().removeClip("b"),"a",3,3,ClipFades.Curve.LINEAR);val samples=MultitrackMixer.block(p,0,10,MultitrackMixer.Reader{_,_,count->FloatArray(count*2){if(it%2==0).2f else -.4f}});repeat(10){i->assertEquals(-2*samples[i*2],samples[i*2+1],1e-7f)};assertEquals(0f,samples.first(),0f);assertEquals(0f,samples.last(),0f)}
 @Test fun blockBoundaryDoesNotRestartEnvelope(){val p=ClipFades.set(project().removeClip("b"),"a",3,3,ClipFades.Curve.LINEAR);val r=MultitrackMixer.Reader{_,_,count->FloatArray(count*2){.5f}};val full=MultitrackMixer.block(p,0,10,r);assertArrayEquals(full,MultitrackMixer.block(p,0,4,r)+MultitrackMixer.block(p,4,6,r),0f)}
 @Test fun projectVersionFiveRoundTripPreservesFadeDecisions(){val p=ClipFades.crossfade(project(),"a","b",ClipFades.Curve.EQUAL_POWER);assertEquals(p,MultitrackProjectFile.decode(MultitrackProjectFile.encode(p).inputStream()))}
 @Test fun versionFourWithoutFadeTrailerDefaultsToNoFades(){val p=project();val b=MultitrackProjectFile.encode(p);val old=b.copyOf(b.size-30);old[7]=4;assertEquals(p,MultitrackProjectFile.decode(old.inputStream()))}
 @Test fun splitAndTrimRefuseRatherThanReshapeFadesSilently(){val p=ClipFades.set(project(),"a",2,2,ClipFades.Curve.LINEAR);try{p.split("a",5,"right");fail()}catch(_:IllegalArgumentException){};try{p.trim("a",1,9);fail()}catch(_:IllegalArgumentException){};assertEquals(10L,p.tracks[0].clips[0].frames)}
 @Test fun invalidPairAndSingleFrameOverlapRefused(){val p=project();try{ClipFades.crossfade(p,"b","a",ClipFades.Curve.LINEAR);fail()}catch(_:IllegalArgumentException){};try{ClipFades.crossfade(p.move("b",9),"a","b",ClipFades.Curve.LINEAR);fail()}catch(_:IllegalArgumentException){}}
 @Test fun realDiskEffectsAndPlainMixPreserveFadeEnvelope(){
  val root=java.nio.file.Files.createTempDirectory("fadeeffects").toFile()
  try{val source=java.io.File(root,"source.wav");java.io.RandomAccessFile(source,"rw").use{o->o.write(ByteArray(44));repeat(16){o.writeInt(Integer.reverseBytes(.25f.toBits()));o.writeInt(Integer.reverseBytes(-.5f.toBits()))};WavIO.header(o,128,48000,2,32)}
   val initial=project().copy(sources=listOf(MultitrackProject.Source("s",source.absolutePath,16,48000,2)),tracks=project().tracks)
   val pinned=MultitrackSources.relink(initial,"s",source.absolutePath,MultitrackSources.localWav)
   val faded=ClipFades.crossfade(pinned,"a","b",ClipFades.Curve.LINEAR)
   val plain=java.io.File(root,"plain.wav");MultitrackWavRender.render(faded,plain)
   val chain=OrderedAudioEffects().add(listOf(OrderedAudioEffects.Kind.GAIN))
   val processed=java.io.File(root,"effects.wav");MultitrackEffectsRender.renderIn(null,root,faded.copy(effects=MultitrackEffects(clips=mapOf("a" to chain,"b" to chain))),processed,MultitrackSourceAccess.local)
   assertArrayEquals(plain.readBytes(),processed.readBytes());assertEquals(2,WavIO.read(processed).channels)
  }finally{root.deleteRecursively()}
 }
}
