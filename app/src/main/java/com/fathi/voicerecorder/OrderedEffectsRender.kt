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
  val info=WavIO.read(input)
  val plan=ConversionPlan.plan(effects,info.sampleRate,info.channels)
  // A filter that cannot run even after conversion is named with its reason here, never dropped in silence.
  plan.skipped.forEach{step->progress("Not run: "+step.kind.label+". "+step.skippedBecause+".")}
  val draft=EnhancementDraft(input,root,cancelled)
  try {
   effects.items.forEachIndexed{index,item->
    if(cancelled())throw java.util.concurrent.CancellationException("Filter chain cancelled")
    progress(OrderedEffectsProgress.stage(index,effects.items.size,item.kind.label,effects.bypass || item.bypass || item.mix==0))
    // A filter the plan refused is named above and must not run: running it would throw, or run at the wrong rate.
    val step=plan.steps.firstOrNull{it.itemId==item.id && it.skippedBecause==null}
    if(!effects.bypass && step!=null){val stage=index+1;val runRate=step.runRate
     when(item.kind){
      OrderedAudioEffects.Kind.EQ->draft.renderEq(item.eq,item.mix,stage)
      OrderedAudioEffects.Kind.GAIN->if(regionalCache==null)draft.renderGain(item.gainDb,stage) else draft.renderDenoise(stage){source,output->
       val report=regionalCache.renderGain(source,output,LevelWavRender.factor(item.gainDb),root,cancelled)
       progress("Fixed gain regions: ${report.reused} exact blocks reused, ${report.rendered} rendered. Full output quality.")
      }
      OrderedAudioEffects.Kind.BALANCE->draft.renderDenoise(stage){source,output->BalanceAudio.render(source,output,item.balancePercent,cancelled)}
      OrderedAudioEffects.Kind.NORMALIZE->{val normalized=draft.renderNormalize(stage,item.normalization)
       // The ceiling and its headroom can make the requested loudness unreachable. Applying less in silence would hide it.
       if(normalized.plan.capped)progress("Normalize could not reach the requested loudness because the ceiling and headroom come first. Applied "+String.format(java.util.Locale.US,"%.1f dB",normalized.plan.appliedGainDb)+" instead of "+String.format(java.util.Locale.US,"%.1f dB",normalized.plan.requestedGainDb)+".")}
      OrderedAudioEffects.Kind.PEAK_MATCH->draft.renderPeakMatch(stage)
      OrderedAudioEffects.Kind.COMPRESSOR,OrderedAudioEffects.Kind.SATURATION->draft.renderDynamics(stage,item.dynamics)
      OrderedAudioEffects.Kind.GAPS->draft.renderGaps(item.gaps,stage)
      else->draft.renderDenoise(stage){stageInput,output->
       val wet=File(stageInput.parentFile,"ordered_wet_"+UUID.randomUUID()+".wav")
       var prepared:File?=null;var returned:File?=null
       try {
        // A filter that only runs at one rate gets the audio there and back; the stage output keeps the file's own rate.
        val stageFrames=WavIO.read(stageInput).let{it.dataSize/it.frameSize}
        val filterInput=if(runRate!=info.sampleRate)File(stageInput.parentFile,"ordered_at_"+UUID.randomUUID()+".wav").also{prepared=it;AlignedRateConversion.render(stageInput,it,runRate,AlignedRateConversion.framesAt(stageFrames,info.sampleRate,runRate),cancelled)}else stageInput
        when(item.kind){
         OrderedAudioEffects.Kind.DEEPFILTER->StereoModelAdapter.render(filterInput,wet,cancelled){a,b,c->DeepFilterAudio.render(a,b,item.deepFilter,c)}
         OrderedAudioEffects.Kind.FULLSUBNET->StereoModelAdapter.render(filterInput,wet,cancelled){a,b,c->val files=FullSubNetModelStore.openOrInstallBytes(requireNotNull(context),c);FullSubNetRuntime(files.first,files.second).use{FullSubNetOffline.render(a,b,it,c)}}
         OrderedAudioEffects.Kind.GTCRN->StereoModelAdapter.render(filterInput,wet,cancelled){a,b,c->GtcrnRuntime(requireNotNull(context)).use{GtcrnAudio.render(a,b,it,100,c)}}
         OrderedAudioEffects.Kind.ROOM->RoomRuntime(requireNotNull(context),cancelled).use{RoomAudio.render(filterInput,wet,100,it,cancelled)}
         OrderedAudioEffects.Kind.SILERO->StereoModelAdapter.render(filterInput,wet,cancelled){a,b,c->SileroRuntime(requireNotNull(context),WavIO.read(a).sampleRate).use{SileroAudio.render(a,b,item.silero,it,c)}}
         OrderedAudioEffects.Kind.MULTIBAND->{val report=MultibandCompressor.render(stageInput,wet,item.multiband,cancelled);progress("Multiband maximum gain reduction: "+report.maximumReductionDb.mapIndexed{b,v->"band "+(b+1)+" "+String.format(java.util.Locale.US,"%.2f dB",v)}.joinToString(", "))}
         OrderedAudioEffects.Kind.NOISE_GATE->NoiseGateAudio.render(stageInput,wet,item.noiseGate,cancelled)
         OrderedAudioEffects.Kind.TRIM->{val total=WavIO.read(stageInput).let{it.dataSize/it.frameSize};val rate=WavIO.read(stageInput).sampleRate
          TrimAudio.render(stageInput,wet,TrimPlan.msToFrames(item.trimStartMs,rate),total-TrimPlan.msToFrames(item.trimEndMs,rate),cancelled)}
         OrderedAudioEffects.Kind.TEMPO_PITCH->{val tp=TempoPitchParams.clamped(item.tempoPercent/100f,PitchSteps.semitones(item.pitchQuarters),item.keepPitch)
          if(tp.isIdentity){val i=WavIO.read(stageInput);TrimAudio.render(stageInput,wet,0,i.dataSize/i.frameSize,cancelled)}
          else{val r=TempoPitchAudio.render(stageInput,wet,tp,cancelled);progress("Tempo and pitch: "+String.format(java.util.Locale.US,"%.3f",r.outputFrames.toDouble()/WavIO.read(wet).sampleRate)+" seconds out. Sonic works in 16-bit steps inside."+(if(r.clippedSamples>0)" "+r.clippedSamples+" samples beyond full scale were clipped." else ""))}}
         OrderedAudioEffects.Kind.CROSSFADE->CrossfadeAudio.render(stageInput,wet,item.crossfade,cancelled)
         OrderedAudioEffects.Kind.FADE->FadeAudio.render(stageInput,wet,item.fade,cancelled)
         OrderedAudioEffects.Kind.CLICK->ClickRepair.render(stageInput,wet,item.click,cancelled)
         OrderedAudioEffects.Kind.HUM->HumRepair.render(stageInput,wet,item.hum,cancelled)
         OrderedAudioEffects.Kind.BREATH,OrderedAudioEffects.Kind.PLOSIVE->IntervalRepair.render(stageInput,wet,item.interval.copy(mode=if(item.kind==OrderedAudioEffects.Kind.BREATH)IntervalRepair.Mode.BREATH else IntervalRepair.Mode.PLOSIVE),cancelled)
         OrderedAudioEffects.Kind.SILENCE,OrderedAudioEffects.Kind.DELETE->TimeSelectionEdit.render(stageInput,wet,item.startMs,item.endMs,if(item.kind==OrderedAudioEffects.Kind.DELETE)TimeSelectionEdit.Mode.DELETE else TimeSelectionEdit.Mode.SILENCE,cancelled)
         OrderedAudioEffects.Kind.PAN_RANGE->PanRangeMute.render(stageInput,wet,item.pan,cancelled)
         OrderedAudioEffects.Kind.LIMITER->{val report=Limiter.render(stageInput,wet,item.lim,cancelled);progress("Limiter maximum reduction: "+String.format(java.util.Locale.US,"%.1f dB",report.maximumReductionDb))}
         OrderedAudioEffects.Kind.DEESSER->{val report=Deesser.render(stageInput,wet,item.deess,cancelled);progress("De-esser maximum reduction: Sibilant Sh "+String.format(java.util.Locale.US,"%.1f dB",report.shMaximumDb)+", Sibilant S "+String.format(java.util.Locale.US,"%.1f dB",report.sMaximumDb))}
         else->error("Filter has no renderer")
        }
        if(item.kind==OrderedAudioEffects.Kind.DELETE || item.kind==OrderedAudioEffects.Kind.TRIM || item.kind==OrderedAudioEffects.Kind.CROSSFADE || item.kind==OrderedAudioEffects.Kind.TEMPO_PITCH) {
         require(item.mix==100){"Time deletion requires full effect"}
         val saved=if(prepared!=null)File(stageInput.parentFile,"ordered_back_"+UUID.randomUUID()+".wav").also{returned=it;AlignedRateConversion.render(wet,it,info.sampleRate,AlignedRateConversion.framesAt(WavIO.read(wet).let{w->w.dataSize/w.frameSize},runRate,info.sampleRate),cancelled)}else wet
         VerifiedAudioCopy.save(saved,DraftJournal.identity(saved,cancelled),output,cancelled=cancelled)
        } else {
         val back=if(prepared!=null)File(stageInput.parentFile,"ordered_back_"+UUID.randomUUID()+".wav").also{returned=it;AlignedRateConversion.render(wet,it,info.sampleRate,stageFrames,cancelled)}else wet
         AlignedPreviewPcm.save(stageInput,back,output,item.mix,cancelled)
        }
       }finally{wet.delete();prepared?.delete();returned?.delete()}
      }
     }
    }
   }
   if(cancelled())throw java.util.concurrent.CancellationException("Filter chain cancelled")
   return draft
  }catch(t:Throwable){ResourceCleanup.afterFailure(t,{draft.close()});throw t}
 }
}
