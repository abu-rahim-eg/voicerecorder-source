package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import com.fathi.voicerecorder.Deesser
import com.fathi.voicerecorder.counted
import com.fathi.voicerecorder.SpecControls

/** De-esser settings in the spec's order: Sibilant Sh, Sibilant S, then the shared settings. */
@Composable
internal fun DeesserControls(p:Deesser.Parameters,enabled:Boolean=true,onChange:(Deesser.Parameters)->Unit){
 val view=LocalView.current
 LaunchedEffect(p.notice){if(p.notice.isNotEmpty())view.announceForAccessibility(p.notice)}
 Column{
  Text("De-esser with two targets. Sibilant Sh is the lower region, Sibilant S the higher one. Each target has its own detector around its centre frequency, its own depth and its own listen button. It reacts to energy in a region, not to letters, so other sounds in the same region also trigger it. Look-ahead gives the gain time to arrive before the sound. Gain moves in steps of about 5 to 6 milliseconds, so a shorter attack behaves like that step.")
  Text(p.detect.description+".")
  if(p.notice.isNotEmpty())Text(p.notice)
  val all=SpecControls.deesser
  Text("Three sections: Sibilant Sh with "+all.count{it.id.startsWith("sh_")}+" controls, Sibilant S with "+all.count{it.id.startsWith("s_")}+" controls, and "+all.count{!it.id.startsWith("sh_") && !it.id.startsWith("s_")}+" shared. Each section name and its count are read before its controls.")
  DeesserSection("Sibilant Sh, the lower region",p,all.filter{it.id.startsWith("sh_")},enabled,onChange)
  DeesserSection("Sibilant S, the higher region",p,all.filter{it.id.startsWith("s_")},enabled,onChange)
  DeesserSection("Shared by both targets",p,all.filter{!it.id.startsWith("sh_") && !it.id.startsWith("s_")},enabled,onChange)
  TextButton(enabled=enabled,onClick={view.announceForAccessibility(SpecControls.deesserReadAll(p))}){Text("Read all de-esser settings")}
  TextButton(enabled=enabled,onClick={onChange(Deesser.Parameters());view.announceForAccessibility("De-esser reset to its defaults: Sibilant Sh and Sibilant S both on, wide, all shared settings at their defaults")}){Text("Reset de-esser to its defaults")}
 }
}

@Composable
private fun DeesserSection(title:String,p:Deesser.Parameters,items:List<com.fathi.voicerecorder.ControlDef>,enabled:Boolean,onChange:(Deesser.Parameters)->Unit){
 Text(title+", "+counted(items.size,"control"),modifier=Modifier.semantics{heading()})
 items.forEach{def->
  if(def.id.endsWith("_width"))Text("Width: "+Deesser.Width.values()[SpecControls.deesserValue(p,def.id).toInt()].description+".")
  SpecControlView(def,SpecControls.deesserValue(p,def.id),enabled){onChange(SpecControls.withDeesser(p,def.id,it))}
  if(def.id.endsWith("_knee"))Text("A wide knee with a low threshold can dull the voice.")
  if(def.id.endsWith("_autoMakeup"))Text("Adds back half of this target's average reduction. The two targets add up, so each target is capped at half its own average reduction.")
 }
}
