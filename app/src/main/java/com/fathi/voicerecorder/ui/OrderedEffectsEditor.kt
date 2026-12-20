package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*

/** One editor reused by file/track/clip. Changes remain local until Apply. */
@Composable
internal fun OrderedEffectsEditor(title:String,initial:OrderedAudioEffects,onApply:(OrderedAudioEffects)->Unit,onDismiss:()->Unit,rate:Int?=null,channels:Int?=null,transport:(@Composable ()->Unit)?=null,onAudition:((OrderedAudioEffects)->Unit)?=null,onPanSolo:((String,PanRangeMute.Parameters)->Unit)?=null,initialSelected:String?=null,hearBox:Boolean=false){
 var chain by remember{mutableStateOf(initial)}
 var wholeBypass by remember{mutableStateOf(initial.bypass)}
 var adding by remember{mutableStateOf(false)}
 var selected by remember{mutableStateOf<String?>(initialSelected ?: initial.items.firstOrNull()?.id)}
 var issue by remember{mutableStateOf<String?>(null)}
 var numbering by remember{mutableStateOf(false)}
 var searching by remember{mutableStateOf(false)}
 var templating by remember{mutableStateOf(false)}
 var presetsOpen by remember{mutableStateOf(false)}
 var presetName by remember{mutableStateOf("")}
 var presetList by remember{mutableStateOf<List<EnhancementPreset>>(emptyList())}
 var presetNote by remember{mutableStateOf<String?>(null)}
 val view=LocalView.current
 val context=LocalContext.current
 fun speak(text:String){view.announceForAccessibility(text)}
 fun moveOne(id:String,direction:Int){val next=FilterOrder.moveSelected(chain,setOf(id),direction);if(next!=null){chain=next;speak(FilterOrder.announceMove(next,setOf(id))+next.misplaced().firstOrNull()?.let{". "+it} ?: "")}}
 /** Adds at the logical place and speaks where it landed. */
 fun addFilter(kind:OrderedAudioEffects.Kind){try{val before=chain.items.map{it.id}.toSet();val next=chain.addInPlace(listOf(kind));val added=next.items.first{it.id !in before};chain=next;selected=added.id;issue=null;speak(FilterOrder.copyLabel(next,added.id)+" added as number "+FilterOrder.numberOf(next,added.id)+" of "+next.items.size)}catch(e:Exception){issue=e.message;speak(e.message ?: "Cannot add this filter")}}
 fun addNormalize(anchor:String?,before:Boolean){try{val next=if(anchor==null)chain.add(listOf(OrderedAudioEffects.Kind.NORMALIZE)) else FilterOrder.insertNextTo(chain,anchor,OrderedAudioEffects.Kind.NORMALIZE,before)
  val added=next.items.first{n->chain.items.none{it.id==n.id}};chain=next;selected=added.id;issue=null;speak(FilterOrder.copyLabel(next,added.id)+" added as number "+FilterOrder.numberOf(next,added.id)+" of "+next.items.size)}catch(e:Exception){issue=e.message}}
 fun replace(item:OrderedAudioEffects.Item){try{chain=chain.replace(item);issue=null}catch(e:Exception){issue=e.message}}

 AlertDialog(onDismissRequest=onDismiss,title={Text(title)},text={Column(Modifier.heightIn(max=560.dp)){
 if(hearBox)HearWithFilterCheckbox()
 Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
  EffectsEntryStrip(title){kind->
   if(kind==null)adding=true else try{addFilter(kind)}catch(e:Exception){issue=e.message}
  }
  Text("Execution is top to bottom. Originals stay unchanged. Bypass retains settings. Time edits change duration; later interval settings refer to the preceding result. Clip processing precedes track processing and master processing. Track time edits do not move other tracks.")
  BypassControl("Bypass all filters in this list",wholeBypass){wholeBypass=it}
  onAudition?.let{audition->TextButton(onClick={audition(chain.copy(bypass=wholeBypass))}){Text("Preview input / result / removed")}}
  TextButton(onClick={adding=true}){Text("Add filters")}
  TextButton(onClick={searching=true}){Text("Add effect, search by name")}
  TextButton(onClick={templating=true}){Text("Noise-reduction templates, add or save")}
  TextButton(onClick={addNormalize(null,false)}){Text("Add Normalize at the end")}
  TextButton(enabled=chain.items.isNotEmpty(),onClick={numbering=true}){Text("Numbered filter list, select and reorder")}
  TextButton(onClick={presetNote=null;presetList=EnhancementPresets.list(context.filesDir);presetsOpen=true}){Text("Named presets, save or open")}
  if(rate!=null && channels!=null)OrderedEffectsCompatibility.issues(chain.copy(bypass=wholeBypass),rate,channels).forEach{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
  chain.misplaced().forEach{Text(it)}
  if(chain.items.isEmpty())Text("No filters")
  chain.items.forEachIndexed{index,item->
   val name=FilterOrder.copyLabel(chain,item.id)
   HorizontalDivider()
   // The name carries the copy number, the position is said separately, so two copies never read the same.
   Text("Number "+(index+1)+" of "+chain.items.size+": "+FilterOrder.copyLabel(chain,item.id)+(if(item.bypass)" (bypassed)" else ""),style=MaterialTheme.typography.titleSmall)
   TextButton(modifier=Modifier.semantics{customActions=listOf(
     CustomAccessibilityAction("Edit "+name){selected=item.id;speak("Editing "+name+", number "+(index+1));true},
     CustomAccessibilityAction(if(item.bypass)"Enable "+name else "Bypass "+name){replace(item.copy(bypass=!item.bypass));speak(name+if(item.bypass)" enabled" else " bypassed");true},
     CustomAccessibilityAction("Move up "+name){if(index>0){moveOne(item.id,-1);true}else false},
     CustomAccessibilityAction("Move down "+name){if(index<chain.items.lastIndex){moveOne(item.id,1);true}else false},
     CustomAccessibilityAction("Duplicate "+name){try{chain=chain.duplicate(item.id);issue=null;speak(name+" duplicated, "+filterCount(chain.items.size));true}catch(e:Exception){issue=e.message;speak(e.message ?: "Refused");false}},
     CustomAccessibilityAction("Remove "+name){chain=chain.remove(item.id);if(selected==item.id)selected=null;speak("Removed. "+filterCount(chain.items.size)+" left");true})},onClick={selected=if(selected==item.id)null else item.id}){Text("${index+1}. ${name}"+(if(selected==item.id) ", selected" else ""))}
   BypassControl("Bypass "+name,item.bypass){replace(item.copy(bypass=it))}
   Row{
    TextButton(enabled=index>0,modifier=Modifier.semantics{contentDescription="Move up "+name+", number "+(index+1)+" of "+chain.items.size},onClick={moveOne(item.id,-1)}){Text("Move up")}
    TextButton(enabled=index<chain.items.lastIndex,modifier=Modifier.semantics{contentDescription="Move down "+name+", number "+(index+1)+" of "+chain.items.size},onClick={moveOne(item.id,1)}){Text("Move down")}
    TextButton(modifier=Modifier.semantics{contentDescription="Duplicate "+name+", number "+(index+1)},onClick={try{chain=chain.duplicate(item.id);issue=null;speak(name+" duplicated, "+filterCount(chain.items.size))}catch(e:Exception){issue=e.message}}){Text("Duplicate")}
    TextButton(modifier=Modifier.semantics{contentDescription="Remove "+name+", number "+(index+1)},onClick={chain=chain.remove(item.id);if(selected==item.id)selected=null;speak("Removed. "+filterCount(chain.items.size)+" left")}){Text("Remove")}
   }
   Row{
    TextButton(modifier=Modifier.semantics{contentDescription="Add Normalize before "+name+", number "+(index+1)},onClick={addNormalize(item.id,true)}){Text("Add Normalize before")}
    TextButton(modifier=Modifier.semantics{contentDescription="Add Normalize after "+name+", number "+(index+1)},onClick={addNormalize(item.id,false)}){Text("Add Normalize after")}
   }
   if(selected==item.id)OrderedEffectSettings(item,onTools={kind->if(kind==null)adding=true else try{addFilter(kind)}catch(e:Exception){issue=e.message}},onAudition=onAudition?.let{audition->{value->audition(chain.replace(value).copy(bypass=wholeBypass))}},onPanSolo=onPanSolo){replace(it)}
  }
  issue?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite},color=MaterialTheme.colorScheme.error)}
 }
 transport?.invoke()
 }},confirmButton={TextButton(onClick={onApply(chain.copy(bypass=wholeBypass))}){Text("Apply filter list")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
 if(templating)FilterTemplatesDialog(chain,{next,message->chain=next;issue=null;templating=false;speak(message)},{templating=false})
 if(searching)AddEffectDialog(title,QuickFilters.DEFAULT,{k->searching=false;try{addFilter(k)}catch(e:Exception){issue=e.message}},{searching=false})
 if(numbering){
  var picked by remember{mutableStateOf(setOf<String>())}
  AlertDialog(onDismissRequest={numbering=false},title={Text("Numbered filters")},text={Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
   Text("Select one or more filters, then use Move selected up or Move selected down. Numbers follow the order and update after every move. "+filterCount(chain.items.size)+".")
   if(chain.items.isEmpty())Text("No filters")
   chain.items.forEachIndexed{i,item->BypassControl(FilterOrder.numbered(chain)[i]+if(item.id in picked)", selected" else "",item.id in picked){picked=if(it)picked+item.id else picked-item.id}}
   Row{
    TextButton(enabled=picked.isNotEmpty(),onClick={FilterOrder.moveSelected(chain,picked,-1)?.let{chain=it;speak(FilterOrder.announceMove(it,picked))} ?: speak("Cannot move up, a selected filter is already first")}){Text("Move selected up")}
    TextButton(enabled=picked.isNotEmpty(),onClick={FilterOrder.moveSelected(chain,picked,1)?.let{chain=it;speak(FilterOrder.announceMove(it,picked))} ?: speak("Cannot move down, a selected filter is already last")}){Text("Move selected down")}
   }
   Row{
    TextButton(enabled=chain.items.isNotEmpty(),onClick={picked=chain.items.map{it.id}.toSet()}){Text("Select all")}
    TextButton(enabled=picked.isNotEmpty(),onClick={picked=emptySet()}){Text("Clear selection")}
   }
  }},confirmButton={TextButton(onClick={numbering=false}){Text("Done")}})
 }
 if(presetsOpen){
  AlertDialog(onDismissRequest={presetsOpen=false},title={Text("Named presets")},text={Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
   Text("A preset stores every filter in this list with every value and detail, and restores it exactly. One file per preset.")
   OutlinedTextField(value=presetName,onValueChange={presetName=it},singleLine=true,label={Text("Preset name")})
   TextButton(enabled=presetName.isNotBlank() && chain.items.isNotEmpty(),onClick={
    try{
     EnhancementPresets.save(context.filesDir,presetName,chain)
     presetList=EnhancementPresets.list(context.filesDir)
     val note="Preset saved: "+presetName.trim()+", "+filterCount(chain.items.size)
     presetNote=note;speak(note)
    }catch(e:Exception){presetNote=e.message;speak(e.message ?: "The preset was not saved")}
   }){Text("Save this list as a preset")}
   presetNote?.let{Text(it)}
   if(presetList.isEmpty())Text("No presets saved yet")
   for(preset in presetList){
    TextButton(onClick={
     try{
      val loaded=EnhancementPresets.load(context.filesDir,preset.name)
      if(loaded==null){val note="That preset could not be opened";presetNote=note;speak(note)}
      else{
       chain=loaded.chain;wholeBypass=loaded.chain.bypass;selected=loaded.chain.items.firstOrNull()?.id
       val note=(loaded.note() ?: "Preset "+loaded.name+" opened, "+filterCount(loaded.chain.items.size))+" Apply to keep it."
       presetNote=note;speak(note)
      }
     }catch(e:Exception){presetNote=e.message;speak(e.message ?: "That preset could not be opened")}
    }){Text("Open preset "+preset.name)}
    TextButton(onClick={try{EnhancementPresets.delete(context.filesDir,preset.name);presetList=EnhancementPresets.list(context.filesDir);speak("Preset deleted: "+preset.name)}catch(e:Exception){presetNote=e.message}}){Text("Delete preset "+preset.name)}
   }
  }},confirmButton={TextButton(onClick={presetsOpen=false}){Text("Close")}})
 }
 if(adding){
  var choices by remember{mutableStateOf(setOf<OrderedAudioEffects.Kind>())}
  AlertDialog(onDismissRequest={adding=false},title={Text("Add filters")},text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){
   Text("Common editing tasks first within each group. This is a starting order, not measured personal usage. You control execution order after adding.")
   val orderedKinds=FilterOrder.orderedKinds()
   for(category in orderedKinds.map{it.category}.distinct()){
    Text(category.label,style=MaterialTheme.typography.titleSmall)
    orderedKinds.filter{it.category==category}.forEach{k->BypassControl(k.label,k in choices){choices=if(it)choices+k else choices-k}}
   }
  }},confirmButton={TextButton(enabled=choices.isNotEmpty(),onClick={try{chain=chain.add(FilterOrder.orderedKinds().filter{it in choices});adding=false;issue=null}catch(e:Exception){issue=e.message}}){Text("Add selected")}},dismissButton={TextButton(onClick={adding=false}){Text("Cancel")}})
 }
}

/** The three Normalize modes said the way they are heard, so the raw enum name never reaches the user. */
internal fun normalizeModeLabel(mode: Normalization.Mode): String = when (mode) {
    Normalization.Mode.PEAK -> "Peak"
    Normalization.Mode.LUFS -> "Loudness units"
    Normalization.Mode.LUFS_LIMITER -> "Loudness units plus limiter"
}

@Composable
private fun OrderedEffectSettings(i:OrderedAudioEffects.Item,onTools:((OrderedAudioEffects.Kind?)->Unit)?=null,onAudition:((OrderedAudioEffects.Item)->Unit)?=null,onPanSolo:((String,PanRangeMute.Parameters)->Unit)?=null,change:(OrderedAudioEffects.Item)->Unit){
 if(i.hasWetMix)EffectValueControl("Wet mix",i.mix,0..100,"%",true){change(i.copy(mix=it))}
 if(i.kind in setOf(OrderedAudioEffects.Kind.DEEPFILTER,OrderedAudioEffects.Kind.GTCRN,OrderedAudioEffects.Kind.SILERO))Text("Stereo uses a fresh model for each channel, never averaged to mono. The rate is converted for this stage and returned afterwards; independent processing may alter stereo balance/image. Android quality remains unqualified.")
 when(i.kind){
  OrderedAudioEffects.Kind.EQ->{
   var editingEq by remember(i.id){mutableStateOf(false)}
   TextButton(onClick={editingEq=true}){Text("Edit equalizer settings")}
   if(editingEq){
    val engine=remember(i.id){EqEngine().also{i.eq.applyTo(it)}}
    androidx.compose.ui.window.Dialog(onDismissRequest={editingEq=false},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
     Surface(Modifier.fillMaxSize()){Column{
      Text("EQ for this filter",modifier=Modifier.semantics{heading()})
      Row{TextButton(onClick={change(i.copy(eq=EqSnapshot.capture(engine)));editingEq=false}){Text("Apply EQ settings")};TextButton(onClick={editingEq=false}){Text("Cancel")}}
      Text("Opening another tool keeps current EQ in this local list draft. Cancel the list to discard it.")
      onAudition?.let{audition->TextButton(onClick={audition(i.copy(eq=EqSnapshot.capture(engine)))}){Text("Preview stage input / result / removed")}}
      EqualizerScreen(engine,Modifier.weight(1f),allowFileEdits=false,allowRegionMute=true,onTools=onTools?.let{open->{kind->change(i.copy(eq=EqSnapshot.capture(engine)));editingEq=false;open(kind)}})
     }}
    }
   }
  }
  OrderedAudioEffects.Kind.DEEPFILTER->DeepFilterControls(i.deepFilter){change(i.copy(deepFilter=it))}
  OrderedAudioEffects.Kind.FULLSUBNET->Text("Offline FullSubNet, 16 kilohertz. Stereo runs fresh independent channel models without downmixing; image/phase quality remains unqualified. Download both pinned models explicitly in Models first. Wet mix is original/result blend, not native model strength. No live claim. Device memory/speed and audio quality are unqualified.")
  OrderedAudioEffects.Kind.GTCRN,OrderedAudioEffects.Kind.ROOM->Text("Wet mix blends original and processed audio. It is not a measured percentage of noise or echo removed. Unsupported rate/channel input is refused; no automatic resampling.")
  OrderedAudioEffects.Kind.SILERO->SileroControls(i.silero,true){change(i.copy(silero=it))}
  OrderedAudioEffects.Kind.BREATH,OrderedAudioEffects.Kind.PLOSIVE->RepairIntervalControls(i.interval.copy(mode=if(i.kind==OrderedAudioEffects.Kind.BREATH)IntervalRepair.Mode.BREATH else IntervalRepair.Mode.PLOSIVE),true){change(i.copy(interval=it))}
  OrderedAudioEffects.Kind.DEESSER->DeesserControls(i.deess,true){change(i.copy(deess=it))}
  OrderedAudioEffects.Kind.LIMITER->LimiterControls(i.lim,true){change(i.copy(lim=it))}
  OrderedAudioEffects.Kind.COMPRESSOR,OrderedAudioEffects.Kind.SATURATION->DynamicsControls(i.dynamics,true){change(i.copy(dynamics=it))}
  OrderedAudioEffects.Kind.MULTIBAND->MultibandControls(i.multiband){change(i.copy(multiband=it))}
  OrderedAudioEffects.Kind.NOISE_GATE->{
   Text("Linked-channel noise gate, not speech detection or silence cutting. Opens at threshold, closes below threshold minus hysteresis after hold. Keeps duration and stereo. Attack can soften transients. Preview before applying to important audio.")
   EffectValueControl("Open threshold",i.noiseGate.thresholdDb.toInt(),-100..0," decibels",true){change(i.copy(noiseGate=i.noiseGate.copy(thresholdDb=it.toDouble())))}
   EffectValueControl("Open-close hysteresis",i.noiseGate.hysteresisDb.toInt(),0..24," dB",true){change(i.copy(noiseGate=i.noiseGate.copy(hysteresisDb=it.toDouble())))}
   EffectValueControl("Attack",i.noiseGate.attackMs.toInt(),0..1000," ms",true){change(i.copy(noiseGate=i.noiseGate.copy(attackMs=it.toDouble())))}
   EffectValueControl("Hold",i.noiseGate.holdMs.toInt(),0..5000," ms",true){change(i.copy(noiseGate=i.noiseGate.copy(holdMs=it.toDouble())))}
   EffectValueControl("Release",i.noiseGate.releaseMs.toInt(),0..5000," ms",true){change(i.copy(noiseGate=i.noiseGate.copy(releaseMs=it.toDouble())))}
   EffectValueControl("Closed reduction range",i.noiseGate.reductionDb.toInt(),0..120," dB",true){change(i.copy(noiseGate=i.noiseGate.copy(reductionDb=it.toDouble())))}
   Text(NoiseGateAudio.describe(i.noiseGate))
   Row{
    TextButton(onClick={change(i.copy(noiseGate=NoiseGateAudio.Parameters()))}){Text("Reset to the audible default")}
    TextButton(onClick={change(i.copy(noiseGate=NoiseGateAudio.Parameters.GENTLE))}){Text("Gentle preset, leaves pauses nearly as they are")}
   }
  }
  OrderedAudioEffects.Kind.TEMPO_PITCH->{
   Text("Changes speed and pitch with Sonic. Changes the length, so later time ranges move. Tempo in whole percent, pitch in quarter semitones. Sonic works in 16-bit steps inside, so this stage is not bit-exact float. Samples beyond full scale are clipped.")
   EffectValueControl("Tempo",i.tempoPercent,50..200," %",true,5){change(i.copy(tempoPercent=it))}
   if(i.keepPitch)PitchQuarterControl(i.pitchQuarters,true){change(i.copy(pitchQuarters=it))}
   TextButton(onClick={change(i.copy(keepPitch=!i.keepPitch,pitchQuarters=0))}){Text(if(i.keepPitch)"Mode: keep voice height. Press for tape style, speed moves the pitch" else "Mode: tape style. Press to keep voice height")}
  }
  OrderedAudioEffects.Kind.TRIM->{
   Text("Cuts a length from the start and from the end of this stage's input, typed in hours, minutes, seconds and hundredths. Changes the length, so later time ranges move. For exact positions with boxes and listening use the file's Trim start and end window.")
   EffectValueControl("Cut from start",i.trimStartMs.toInt(),0..OrderedAudioEffects.MAX_TRIM_MS.toInt()," ms",true, asTime = true){change(i.copy(trimStartMs=it.toLong()))}
   EffectValueControl("Cut from end",i.trimEndMs.toInt(),0..OrderedAudioEffects.MAX_TRIM_MS.toInt()," ms",true, asTime = true){change(i.copy(trimEndMs=it.toLong()))}
  }
  OrderedAudioEffects.Kind.CROSSFADE->{
   Text("Overlaps the audio just before a point with the audio just after it, so one part melts into the other. The point and the length are times from the start of this stage's input, in hours, minutes, seconds and hundredths. The result is shorter by the crossfade length, so later time ranges move.")
   EffectValueControl("Point",i.crossfade.pointMs.toInt(),0..3_600_000," ms",true, asTime = true){change(i.copy(crossfade=i.crossfade.copy(pointMs=it.toLong())))}
   EffectValueControl("Length",i.crossfade.lengthMs,1..CrossfadeAudio.MAX_MS," ms",true, asTime = true){change(i.copy(crossfade=i.crossfade.copy(lengthMs=it)))}
   TextButton(onClick={change(i.copy(crossfade=i.crossfade.copy(equalPower=!i.crossfade.equalPower)))}){Text(if(i.crossfade.equalPower)"Curve: equal power. Press for linear" else "Curve: linear. Press for equal power")}
  }
  OrderedAudioEffects.Kind.FADE->{
   Text("Fade in and fade out on this stage. Keeps duration and stereo. Choose 5 to 60 ms or a custom value up to 10000 ms. The two fades together must fit in the file.")
   FadeChoice("Fade in",i.fade.inMs,true){change(i.copy(fade=i.fade.copy(inMs=it)))}
   FadeChoice("Fade out",i.fade.outMs,true){change(i.copy(fade=i.fade.copy(outMs=it)))}
   TextButton(onClick={change(i.copy(fade=i.fade.copy(curve=if(i.fade.curve==FileFade.Curve.LINEAR)FileFade.Curve.EQUAL_POWER else FileFade.Curve.LINEAR)))}){Text("Curve: "+i.fade.curve.label+". Press to change")}
  }
  OrderedAudioEffects.Kind.GAIN->{
   EffectValueControl("Gain",i.gainDb.toInt(),-120..60," dB",true){change(i.copy(gainDb=it.toDouble()))}
  }
  OrderedAudioEffects.Kind.BALANCE->{
   Text("Balance: "+BalanceAudio.describe(i.balancePercent)+". Left is -100, center is 0, right is +100. The side you move toward keeps full level, the other side gets quieter. Needs a stereo file; keeps duration and float quality.")
   EffectValueControl("Balance percent, negative is left",i.balancePercent,BalanceAudio.MIN..BalanceAudio.MAX," percent",true){change(i.copy(balancePercent=it))}
   TextButton(enabled=i.balancePercent!=0,onClick={change(i.copy(balancePercent=0))}){Text("Set balance to center")}
  }
  OrderedAudioEffects.Kind.PAN_RANGE->{
   Text("Pan range mute. Mutes sound by its position in the stereo picture. Position goes from 0 at the centre to 100 fully on one speaker. Each range has a side, a start, an end and a mute depth. Only stereo position is used: sounds at the same position are muted together, and a mono file has no position and is refused. Keeps duration and float quality.")
   i.pan.ranges.forEachIndexed{index,r->
    val n=index+1
    Text("Range "+n+": "+PanRangeMute.describe(r))
    fun setRange(next:PanRangeMute.Range){change(i.copy(pan=i.pan.copy(ranges=i.pan.ranges.mapIndexed{k,v->if(k==index)next else v})))}
    TextButton(onClick={setRange(r.copy(side=if(r.side==PanRangeMute.Side.RIGHT)PanRangeMute.Side.LEFT else PanRangeMute.Side.RIGHT))}){Text("Range "+n+" side: "+r.side.label+". Press to change")}
    EffectValueControl("Range "+n+" start",r.startPct,0..99," on the 0 to 100 scale",true){setRange(r.copy(startPct=it,endPct=maxOf(r.endPct,it+1)))}
    EffectValueControl("Range "+n+" end",r.endPct,1..100," on the 0 to 100 scale",true){setRange(r.copy(endPct=it,startPct=minOf(r.startPct,it-1)))}
    EffectValueControl("Range "+n+" mute depth",r.depthDb,0..60," decibels down",true){setRange(r.copy(depthDb=it))}
    TextButton(onClick={setRange(r.copy(enabled=!r.enabled))}){Text("Range "+n+(if(r.enabled)" is on. Press to turn off" else " is off. Press to turn on"))}
    TextButton(onClick={change(i.copy(pan=i.pan.copy(ranges=i.pan.ranges.filterIndexed{k,_->k!=index})))}){Text("Remove range "+n)}
   }
   TextButton(enabled=i.pan.ranges.size<PanRangeMute.MAX_RANGES,onClick={change(i.copy(pan=i.pan.copy(ranges=i.pan.ranges+PanRangeMute.Range(PanRangeMute.Side.RIGHT,24,78,40))))}){Text("Add right range")}
   TextButton(enabled=i.pan.ranges.size<PanRangeMute.MAX_RANGES,onClick={change(i.copy(pan=i.pan.copy(ranges=i.pan.ranges+PanRangeMute.Range(PanRangeMute.Side.LEFT,24,78,40))))}){Text("Add left range")}
   if(onPanSolo!=null){
    val live=i.pan.ranges.mapIndexed{index,r->(index+1) to r}.filter{it.second.enabled && it.second.depthDb>0}
    if(live.isEmpty())Text("Turn on at least one pan range with a depth above zero to hear what it removes.")
    else {
     Text("Hear what the mute removes, over the whole file. It plays only the sound the filter takes away, so it is the same part that will be muted. Nothing in the recording changes.")
     live.forEach{pair->TextButton(onClick={onPanSolo("range "+pair.first,i.pan.copy(ranges=listOf(pair.second)))}){Text("Hear what range "+pair.first+" removes")}}
     TextButton(onClick={onPanSolo("all pan ranges",i.pan.copy(ranges=live.map{it.second}))}){Text("Hear what all pan ranges remove")}
     listOf(PanRangeMute.Side.RIGHT,PanRangeMute.Side.LEFT).forEach{side->val only=live.map{it.second}.filter{it.side==side}
      if(only.isNotEmpty())TextButton(onClick={onPanSolo("all "+side.label.lowercase(java.util.Locale.US)+" ranges",i.pan.copy(ranges=only))}){Text("Hear what all "+side.label.lowercase(java.util.Locale.US)+" ranges remove")}}
    }
   }
   EffectValueControl("Mute attack, how fast the mute comes in",i.pan.attackMs,0..500," ms",true){change(i.copy(pan=i.pan.copy(attackMs=it)))}
   EffectValueControl("Mute release, how fast the sound comes back",i.pan.releaseMs,1..2000," ms",true){change(i.copy(pan=i.pan.copy(releaseMs=it)))}
   EffectValueControl("Edge softness",i.pan.edgePct,0..20," on the 0 to 100 scale",true){change(i.copy(pan=i.pan.copy(edgePct=it)))}
   TextButton(onClick={change(i.copy(pan=PanRangeMute.Parameters(),mix=100))}){Text("Reset pan range mute")}
  }
  OrderedAudioEffects.Kind.PEAK_MATCH->Text("Matches the sample peak of the input to this list, not the peak before the immediately preceding filter. Later filters can change peaks again.")
  OrderedAudioEffects.Kind.NORMALIZE->{
   Normalization.Mode.values().forEach{mode->TextButton(onClick={change(i.copy(normalization=Normalization.Request(mode,if(mode==Normalization.Mode.PEAK)-1.0 else -16.0,if(mode==Normalization.Mode.PEAK)null else -1.0)))}){Text((if(mode==i.normalization.mode)"Selected: " else "")+normalizeModeLabel(mode))}}
   EffectValueControl("Target",i.normalization.target.toInt(),if(i.normalization.mode==Normalization.Mode.PEAK)-60..0 else -70..0,if(i.normalization.mode==Normalization.Mode.PEAK)" decibels" else " LUFS",true){change(i.copy(normalization=i.normalization.copy(target=it.toDouble())))}
   if(i.normalization.mode!=Normalization.Mode.PEAK)EffectValueControl("True peak ceiling",i.normalization.ceilingDbtp!!.toInt(),-24..0," decibels",true){change(i.copy(normalization=i.normalization.copy(ceilingDbtp=it.toDouble())))}
  }
  OrderedAudioEffects.Kind.CLICK->{
   EffectValueControl("Click threshold",i.click.thresholdDb.toInt(),-80..0," decibels",true){change(i.copy(click=i.click.copy(thresholdDb=it.toDouble())))}
   EffectValueControl("Click contrast",i.click.contrast.toInt(),1..30,"",true){change(i.copy(click=i.click.copy(contrast=it.toDouble())))}
   EffectValueControl("Click radius",i.click.radius,2..32," samples",true){change(i.copy(click=i.click.copy(radius=it)))}
   EffectValueControl("Click amount",i.click.amount,0..100,"%",true){change(i.copy(click=i.click.copy(amount=it)))}
  }
  OrderedAudioEffects.Kind.HUM->{
   EffectValueControl("Hum fundamental",i.hum.fundamentalHz.toInt(),20..200," Hz",true){change(i.copy(hum=i.hum.copy(fundamentalHz=it.toDouble())))}
   EffectValueControl("Hum harmonics",i.hum.harmonics,1..20,"",true){change(i.copy(hum=i.hum.copy(harmonics=it)))}
   EffectValueControl("Hum Q",i.hum.q.toInt(),1..100,"",true){change(i.copy(hum=i.hum.copy(q=it.toDouble())))}
   EffectValueControl("Hum amount",i.hum.amount,0..100,"%",true){change(i.copy(hum=i.hum.copy(amount=it)))}
  }
  OrderedAudioEffects.Kind.GAPS->{
   Text("Existing gap removal: shortens quiet intervals, not speech recognition. Duration changes. Later repair times refer to the shortened result.")
   EffectValueControl("Quiet threshold",i.gaps.thresholdDb.toInt(),-100..0," decibels",true){change(i.copy(gaps=i.gaps.copy(thresholdDb=it.toDouble())))}
   EffectValueControl("Minimum quiet interval",i.gaps.minimumMs,20..60000," ms",true){change(i.copy(gaps=i.gaps.copy(minimumMs=it,retainedMs=minOf(i.gaps.retainedMs,it))))}
   EffectValueControl("Retained interval",i.gaps.retainedMs,0..i.gaps.minimumMs," ms",true){change(i.copy(gaps=i.gaps.copy(retainedMs=it)))}
   EffectValueControl("Shortening amount",i.gaps.amount,0..100,"%",true){change(i.copy(gaps=i.gaps.copy(amount=it)))}
   EffectValueControl("Edge fade",i.gaps.fadeMs,0..1000," ms",true){change(i.copy(gaps=i.gaps.copy(fadeMs=it)))}
   Text(GapShortening.describe(i.gaps))
   TextButton(onClick={change(i.copy(gaps=i.gaps.copy(thresholdDb=GapShortening.Parameters.GENTLE.thresholdDb)))}){Text("Minus 40 dB preset, also removes room tone")}
  }
  OrderedAudioEffects.Kind.SILENCE,OrderedAudioEffects.Kind.DELETE->{
   val view=LocalView.current
   EffectValueControl("Selection start",i.startMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),0..Int.MAX_VALUE," ms",true, asTime = true){v->val next=v.toLong();if(next<i.endMs)change(i.copy(startMs=next)) else view.announceForAccessibility("The start must come before the end at "+com.fathi.voicerecorder.SpokenTime.length(i.endMs)+". Nothing changed.")}
   EffectValueControl("Selection end",i.endMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),1..Int.MAX_VALUE," ms",true, asTime = true){v->val next=v.toLong();if(next>i.startMs)change(i.copy(endMs=next)) else view.announceForAccessibility("The end must come after the start at "+com.fathi.voicerecorder.SpokenTime.length(i.startMs)+". Nothing changed.")}
   Text(if(i.kind==OrderedAudioEffects.Kind.DELETE)"Deletes time from this target's result. Other clip starts stay unchanged; use timeline ripple commands to move later clips." else "Keeps duration unchanged.")
  }
 }
}
