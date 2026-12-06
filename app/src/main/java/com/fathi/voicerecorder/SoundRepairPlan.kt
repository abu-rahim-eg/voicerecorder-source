package com.fathi.voicerecorder

/** Immutable four-tool snapshot. Tool selection in the UI never changes this plan. */
internal data class SoundRepairPlan(
 val click:ClickRepair.Parameters?=null,
 val hum:HumRepair.Parameters?=null,
 val plosive:IntervalRepair.Parameters?=null,
 val breath:IntervalRepair.Parameters?=null
) {
 enum class Tool(val label:String) {CLICK("Isolated click repair"),HUM("Mains hum repair"),PLOSIVE("Selected plosive repair"),BREATH("Selected breath repair")}
 fun render(draft:EnhancementDraft,cancel:()->Boolean={false}) {
  click?.let {p ->draft.renderDenoise(1350) {i,o ->ClickRepair.render(i,o,p,cancel)}}
  hum?.let {p ->draft.renderDenoise(1400) {i,o ->HumRepair.render(i,o,p,cancel)}}
  plosive?.let {p ->require(p.mode==IntervalRepair.Mode.PLOSIVE);draft.renderDenoise(1410) {i,o ->IntervalRepair.render(i,o,p,cancel)}}
  breath?.let {p ->require(p.mode==IntervalRepair.Mode.BREATH);draft.renderDenoise(1420) {i,o ->IntervalRepair.render(i,o,p,cancel)}}
 }
}
