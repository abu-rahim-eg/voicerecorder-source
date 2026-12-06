package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.Limiter
import com.fathi.voicerecorder.SpecControls

/** Limiter settings in the spec's order. Release time is only used with manual release. */
@Composable
internal fun LimiterControls(p:Limiter.Parameters,enabled:Boolean=true,onChange:(Limiter.Parameters)->Unit){
 val view=LocalView.current
 LaunchedEffect(p.notice){if(p.notice.isNotEmpty())view.announceForAccessibility(p.notice)}
 Column{
  Text("Limiter. Holds the loudest peak at the output ceiling. Look-ahead gives the gain time to arrive before the peak. True peak limiting reads peaks between samples at the chosen oversampling; it is an estimate, not a proof. Algorithm: "+Limiter.PRESETS[p.algorithm].description+".")
  if(p.notice.isNotEmpty())Text(p.notice)
  SpecControls.limiter.forEach{def->
   if(def.id=="release" && p.autoRelease)Text("Release time is not used while release is auto.")
   else SpecControlView(def,SpecControls.limiterValue(p,def.id),enabled){onChange(SpecControls.withLimiter(p,def.id,it))}
  }
  TextButton(enabled=enabled,onClick={view.announceForAccessibility(SpecControls.limiterReadAll(p))}){Text("Read all limiter settings")}
  TextButton(enabled=enabled,onClick={onChange(Limiter.Parameters());view.announceForAccessibility("Limiter reset to its defaults")}){Text("Reset limiter")}
 }
}
