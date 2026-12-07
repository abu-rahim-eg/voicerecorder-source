package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.*

/** One Add effect window for a track, a clip or the master: search box, Favorites, then the six groups.
 * Every filter has its own explicit name. Picking one calls onPick and closes. */
@Composable
internal fun AddEffectDialog(target:String,favorites:List<OrderedAudioEffects.Kind>,onPick:(OrderedAudioEffects.Kind)->Unit,onDismiss:()->Unit){
 var query by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Add effect to "+target)},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
  OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,label={Text("Search effects")},modifier=Modifier.fillMaxWidth())
  val shownFavorites=favorites.filter{QuickFilters.matches(it,query)}
  if(shownFavorites.isNotEmpty()){
   Text("Favorites",style=MaterialTheme.typography.titleSmall)
   shownFavorites.forEach{k->TextButton(modifier=Modifier.semantics{contentDescription="Add favorite "+k.label},onClick={onPick(k)}){Text(k.label)}}
  }
  var any=shownFavorites.isNotEmpty()
  for(category in OrderedAudioEffects.Category.values()){
   val kinds=OrderedAudioEffects.Kind.values().filter{it.category==category && QuickFilters.matches(it,query)}
   if(kinds.isEmpty())continue
   any=true
   Text(category.label,style=MaterialTheme.typography.titleSmall)
   kinds.forEach{k->TextButton(modifier=Modifier.semantics{contentDescription="Add "+k.label+", "+category.label+(if(QuickFilters.changesLength(k))", changes length" else "")},onClick={onPick(k)}){Text(k.label+if(QuickFilters.changesLength(k))" (changes length)" else "")}}
  }
  if(!any)Text("No effect matches "+query)
  Text("Filters that change length cannot be added to a clip that has fades. Clear its fades first.")
 }},confirmButton={},dismissButton={TextButton(onClick=onDismiss){Text("Close")}})
}

/** Add, remove and reorder the quick buttons of one track, with the default list and reset choices. */
@Composable
internal fun QuickFiltersDialog(target:String,initial:List<OrderedAudioEffects.Kind>,usesDefault:Boolean,store:QuickFiltersStore,
 onSave:(List<OrderedAudioEffects.Kind>)->Unit,onFollowDefault:()->Unit,onDismiss:()->Unit){
 var list by remember{mutableStateOf(initial)}
 var adding by remember{mutableStateOf(false)}
 var note by remember{mutableStateOf<String?>(null)}
 val view=androidx.compose.ui.platform.LocalView.current
 fun speak(t:String){note=t;view.announceForAccessibility(t)}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Customize quick filters: "+target)},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())){
  Text(if(usesDefault)"This track follows the default list." else "This track has its own list.")
  Text(list.size.toString()+" of "+QuickFilters.MAX+" quick filters.")
  if(list.isEmpty())Text("No quick filters")
  list.forEachIndexed{i,k->
   HorizontalDivider()
   Text((i+1).toString()+". "+k.label)
   Row{
    TextButton(enabled=i>0,modifier=Modifier.semantics{contentDescription="Move "+k.label+" earlier, number "+(i+1)+" of "+list.size},onClick={list=QuickFilters.move(list,k,-1);speak(k.label+" is now number "+(i)+" of "+list.size)}){Text("Earlier")}
    TextButton(enabled=i<list.lastIndex,modifier=Modifier.semantics{contentDescription="Move "+k.label+" later, number "+(i+1)+" of "+list.size},onClick={list=QuickFilters.move(list,k,1);speak(k.label+" is now number "+(i+2)+" of "+list.size)}){Text("Later")}
    TextButton(modifier=Modifier.semantics{contentDescription="Remove "+k.label+" from quick filters"},onClick={list=QuickFilters.remove(list,k);speak(k.label+" removed")}){Text("Remove")}
   }
  }
  HorizontalDivider()
  TextButton(enabled=list.size<QuickFilters.MAX,onClick={adding=true}){Text("Add a filter to the quick list")}
  TextButton(onClick={list=QuickFilters.DEFAULT;speak("List set to the original eight filters. Press Save to keep it")}){Text("Reset this list to the original eight")}
  TextButton(onClick={try{store.save(list);speak("Saved as the default for new tracks and tracks without their own list")}catch(e:Exception){note=e.message}}){Text("Use this list as the default for new tracks")}
  TextButton(onClick={store.resetToOriginalDefault();speak("Default list reset to the original eight")}){Text("Reset the default list to the original eight")}
  TextButton(onClick={onFollowDefault()}){Text("Make this track follow the default list")}
  note?.let{Text(it)}
 }},confirmButton={TextButton(onClick={onSave(list)}){Text("Save for this track")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
 if(adding)AddEffectDialog("quick list",emptyList(),{k->adding=false;try{list=QuickFilters.add(list,k);speak(k.label+" added as number "+list.size)}catch(e:Exception){note=e.message}},{adding=false})
}
