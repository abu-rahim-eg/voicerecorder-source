package com.fathi.voicerecorder.ui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fathi.voicerecorder.DeepFilterSettings

@Composable
internal fun DeepFilterControls(value:DeepFilterSettings,change:(DeepFilterSettings)->Unit){
 var advanced by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
 fun update(next:DeepFilterSettings){try{next.validate();change(next);error=null}catch(e:IllegalArgumentException){error=e.message}}
 Text("Standard DeepFilterNet3 native settings. App wet mix is separate. 0 decibels of attenuation is unchanged audio; 100 decibels means no attenuation cap. Every preview starts a fresh model state.")
 EffectValueControl("Attenuation limit",value.attenuationDb.toInt(),0..100," dB",true){update(value.copy(attenuationDb=it.toFloat()))}
 BypassControl("Enable native post-filter",value.postFilter){update(value.copy(postFilter=it))}
 Text("Post-filter beta: "+value.beta)
 EffectFineControl("Post-filter beta",value.beta,0f,1f,.01f,""){update(value.copy(beta=it))}
 Text("Beta 0 disables the post-filter. The app supports beta 0 to 1, not an upstream optimum recommendation. Stronger post-filtering can alter speech.")
 TextButton(onClick={advanced=!advanced}){Text(if(advanced)"Hide advanced native settings" else "Show advanced native settings")}
 if(advanced){
  Text("Local-SNR stage thresholds, not noise strength. Minimum <= DF maximum <= ERB maximum. App-supported range minus 100 to 100 decibels. Raising the minimum may suppress speech; lowering maxima may skip enhancement. No channel mask reduction setting: each channel is processed by its own model, never averaged.")
  EffectValueControl("Minimum local SNR",value.minimumSnr.toInt(),-100..100," dB",true){update(value.copy(minimumSnr=it.toFloat()))}
  EffectValueControl("Maximum DF local SNR",value.maximumDfSnr.toInt(),-100..100," dB",true){update(value.copy(maximumDfSnr=it.toFloat()))}
  EffectValueControl("Maximum ERB local SNR",value.maximumErbSnr.toInt(),-100..100," dB",true){update(value.copy(maximumErbSnr=it.toFloat()))}
 }
 TextButton(onClick={change(DeepFilterSettings());error=null}){Text("Reset native DeepFilter settings")}
 error?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
}
