package com.fathi.voicerecorder

import android.content.Context
import java.io.File
import java.util.UUID

/** Executes the list in its stored order. Original/reference files stay unchanged.
 * Caller owns the returned draft lifetime. Unsupported source format is a hard failure. */
internal object OrderedEffectsRender {
 fun render(context:Context?,input:File,root:File,effects:OrderedAudioEffects,cancelled:()->Boolean={false}):EnhancementDraft {
  return renderWithProgress(context,input,root,effects,{},cancelled)
 }
 fun renderWithProgress(context:Context?,input:File,root:File,effects:OrderedAudioEffects,progress:(String)->Unit,cancelled:()->Boolean={false},regionalCache:AudioRegionalGainCache?=null):EnhancementDraft {
  val info=WavIO.read(input);OrderedEffectsCompatibility.requireSupported(effects,info.sampleRate,info.channels)
  val draft=EnhancementDraft(input,root,cancelled)
  try {
   effects.items.forEachIndexed{index,item->
    if(cancelled())throw java.util.concurrent.CancellationException("Filter chain cancelled")
    progress(OrderedEffectsProgress.stage(index,effects.items.size,item.kind.label,effects.bypass || item.bypass || item.mix==0))
    if(!effects.bypass && !item.bypass && item.mix>0){val stage=index+1
     when(item.kind){
      OrderedAudioEffects.Kind.EQ->draft.renderEq(item.eq,item.mix,stage)
      OrderedAudioEffects.Kind.GAIN->if(regionalCache==null)draft.renderGain(item.gainDb,stage) else draft.renderDenoise(stage){source,output->
       val report=regionalCache.renderGain(source,output,LevelWavRender.factor(item.gainDb),root,cancelled)
       progress("Fixed gain regions: ${report.reused} exact blocks reused,${report.rendered} rendered. Full output quality.")
      }
      OrderedAudioEffects.Kind.BALANCE->draft.renderDenoise(stage){source,output->BalanceAudio.render(source,output,item.balancePercent,cancelled)}
      OrderedAudioEffects.Kind.NORMALIZE->draft.renderNormalize(stage,item.normalization)
      OrderedAudioEffects.Kind.PEAK_MATCH->draft.renderPeakMatch(stage)
      OrderedAudioEffects.Kind.COMPRESSOR,OrderedAudioEffects.Kind.SATURATION->draft.renderDynamics(stage,item.dynamics)
      OrderedAudioEffects.Kind.GAPS->draft.renderGaps(item.gaps,stage)
      else->draft.renderDenoise(stage){source,output->
       val wet=File(source.parentFile,"ordered_wet_"+UUID.randomUUID()+".wav")
       try {
        when(item.kind){
         OrderedAudioEffects.Kind.DEEPFILTER->StereoModelAdapter.render(source,wet,cancelled){a,b,c->DeepFilterAudio.render(a,b,item.deepFilter,c)}
         OrderedAudioEffects.Kind.FULLSUBNET->StereoModelAdapter.render(source,wet,cancelled){a,b,c->val files=FullSubNetModelStore.openOrInstallBytes(requireNotNull(context),c);FullSubNetRuntime(files.first,files.second).use{FullSubNetOffline.render(a,b,it,c)}}
         OrderedAudioEffects.Kind.GTCRN->StereoModelAdapter.render(source,wet,cancelled){a,b,c->GtcrnRuntime(requireNotNull(context)).use{GtcrnAudio.render(a,b,it,100,c)}}
         OrderedAudioEffects.Kind.ROOM->RoomRuntime(requireNotNull(context),cancelled).use{RoomAudio.render(source,wet,100,it,cancelled)}
         OrderedAudioEffects.Kind.SILERO->StereoModelAdapter.render(source,wet,cancelled){a,b,c->SileroRuntime(requireNotNull(context),WavIO.read(a).sampleRate).use{SileroAudio.render(a,b,item.silero,it,c)}}
         OrderedAudioEffects.Kind.MULTIBAND->{val report=MultibandCompressor.render(source,wet,item.multiband,cancelled);progress("Multiband maximum gain reduction: "+report.maximumReductionDb.mapIndexed{b,v->"band "+(b+1)+" "+String.format(java.util.Locale.US,"%.2f dB",v)}.joinToString(", "))}
         OrderedAudioEffects.Kind.NOISE_GATE->NoiseGateAudio.render(source,wet,item.noiseGate,cancelled)
         OrderedAudioEffects.Kind.TRIM->{val total=WavIO.read(source).let{it.dataSize/it.frameSize};val rate=WavIO.read(source).sampleRate
          TrimAudio.render(source,wet,TrimPlan.msToFrames(item.trimStartMs,rate),total-TrimPlan.msToFrames(item.trimEndMs,rate),cancelled)}
         OrderedAudioEffects.Kind.TEMPO_PITCH->{val tp=TempoPitchParams.clamped(item.tempoPercent/100f,PitchSteps.semitones(item.pitchQuarters),item.keepPitch)
          if(tp.isIdentity){val i=WavIO.read(source);TrimAudio.render(source,wet,0,i.dataSize/i.frameSize,cancelled)}
          else{val r=TempoPitchAudio.render(source,wet,tp,cancelled);progress("Tempo and pitch: "+String.format(java.util.Locale.US,"%.3f",r.outputFrames.toDouble()/WavIO.read(wet).sampleRate)+" seconds out. Sonic works in 16-bit steps inside."+(if(r.clippedSamples>0)" "+r.clippedSamples+" samples beyond full scale were clipped." else ""))}}
         OrderedAudioEffects.Kind.CROSSFADE->CrossfadeAudio.render(source,wet,item.crossfade,cancelled)
         OrderedAudioEffects.Kind.FADE->FadeAudio.render(source,wet,item.fade,cancelled)
         OrderedAudioEffects.Kind.CLICK->ClickRepair.render(source,wet,item.click,cancelled)
         OrderedAudioEffects.Kind.HUM->HumRepair.render(source,wet,item.hum,cancelled)
         OrderedAudioEffects.Kind.BREATH,OrderedAudioEffects.Kind.PLOSIVE->IntervalRepair.render(source,wet,item.interval.copy(mode=if(item.kind==OrderedAudioEffects.Kind.BREATH)IntervalRepair.Mode.BREATH else IntervalRepair.Mode.PLOSIVE),cancelled)
         OrderedAudioEffects.Kind.SILENCE,OrderedAudioEffects.Kind.DELETE->TimeSelectionEdit.render(source,wet,item.startMs,item.endMs,if(item.kind==OrderedAudioEffects.Kind.DELETE)TimeSelectionEdit.Mode.DELETE else TimeSelectionEdit.Mode.SILENCE,cancelled)
         OrderedAudioEffects.Kind.PAN_RANGE->PanRangeMute.render(source,wet,item.pan,cancelled)
         OrderedAudioEffects.Kind.LIMITER->{val report=Limiter.render(source,wet,item.lim,cancelled);progress("Limiter maximum reduction: "+String.format(java.util.Locale.US,"%.1f dB",report.maximumReductionDb))}
         OrderedAudioEffects.Kind.DEESSER->{val report=Deesser.render(source,wet,item.deess,cancelled);progress("De-esser maximum reduction: Sibilant Sh "+String.format(java.util.Locale.US,"%.1f dB",report.shMaximumDb)+", Sibilant S "+String.format(java.util.Locale.US,"%.1f dB",report.sMaximumDb))}
         else->error("Filter has no renderer")
        }
        if(item.kind==OrderedAudioEffects.Kind.DELETE || item.kind==OrderedAudioEffects.Kind.TRIM || item.kind==OrderedAudioEffects.Kind.CROSSFADE || item.kind==OrderedAudioEffects.Kind.TEMPO_PITCH) {
         require(item.mix==100){"Time deletion requires full effect"}
         VerifiedAudioCopy.save(wet,DraftJournal.identity(wet,cancelled),output,cancelled=cancelled)
        } else AlignedPreviewPcm.save(source,wet,output,item.mix,cancelled)
       }finally{wet.delete()}
      }
     }
    }
   }
   if(cancelled())throw java.util.concurrent.CancellationException("Filter chain cancelled")
   return draft
  }catch(t:Throwable){ResourceCleanup.afterFailure(t,{draft.close()});throw t}
 }
}
