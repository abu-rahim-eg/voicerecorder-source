package com.fathi.voicerecorder

/** Read-only checks before expensive preparation. Does not promise the model is installed,
 * provider access, runtime performance, interval validity after time edits or listening quality. */
internal object OrderedEffectsCompatibility {
 fun issues(effects:OrderedAudioEffects,rate:Int,channels:Int):List<String> {
  require(rate in 8000..192000 && channels in 1..2)
  if(effects.bypass)return emptyList()
  return effects.items.filter{!it.bypass && it.mix>0}.mapNotNull{i->
   val reason=when(i.kind){
    OrderedAudioEffects.Kind.MULTIBAND->try{i.multiband.validate(rate);null}catch(e:IllegalArgumentException){e.message ?: "Unsupported multiband crossovers"}
    OrderedAudioEffects.Kind.DEEPFILTER->if(rate!=48000)"requires 48000 Hz; stereo uses independent channel models, no downmix" else null
    OrderedAudioEffects.Kind.FULLSUBNET->if(rate!=16000)"requires 16000 Hz and more than 256 samples per channel; stereo uses independent models" else null
    OrderedAudioEffects.Kind.GTCRN->if(rate!=16000)"requires 16000 Hz; stereo uses independent models, no resampling/downmix" else null
    OrderedAudioEffects.Kind.ROOM->if(rate!=44100)"requires 44100 Hz; no automatic resampling" else null
    OrderedAudioEffects.Kind.SILERO->if(rate !in listOf(8000,16000))"requires 8000 or 16000 Hz; stereo uses independent models, no conversion" else null
    OrderedAudioEffects.Kind.DEESSER->try{i.deess.validateFor(rate,channels);null}catch(e:IllegalArgumentException){e.message ?: "unsupported de-esser settings"}
    OrderedAudioEffects.Kind.LIMITER->try{i.lim.validateFor(rate,channels);null}catch(e:IllegalArgumentException){e.message ?: "unsupported limiter settings"}
    OrderedAudioEffects.Kind.COMPRESSOR,OrderedAudioEffects.Kind.SATURATION->try{i.dynamics.validate(rate);if(i.dynamics.truePeakGuard && i.dynamics.mix!=1.0)"measured true-peak guard requires 100% dynamics wet mix" else null}catch(e:IllegalArgumentException){e.message ?: "unsupported dynamics settings"}
    OrderedAudioEffects.Kind.BALANCE->if(channels!=2 && i.balancePercent!=0)"needs a stereo source; this source has 1 channel. Use a stereo file or set balance to center" else null
    OrderedAudioEffects.Kind.PAN_RANGE->if(channels!=2 && !i.pan.isIdentity)"needs a stereo source; this source has 1 channel, so there is no stereo position to separate by. Use a stereo file or turn every range off" else null
    else->null
   }
   reason?.let{"${i.kind.label}: $it"}
  }
 }
 fun requireSupported(effects:OrderedAudioEffects,rate:Int,channels:Int){val issues=issues(effects,rate,channels);require(issues.isEmpty()){issues.joinToString("\n")}}
 fun preservesTimeline(i:OrderedAudioEffects.Item)=i.bypass || i.mix==0 || i.kind !in setOf(OrderedAudioEffects.Kind.DELETE,OrderedAudioEffects.Kind.GAPS,OrderedAudioEffects.Kind.TRIM,OrderedAudioEffects.Kind.CROSSFADE,OrderedAudioEffects.Kind.TEMPO_PITCH)
}
