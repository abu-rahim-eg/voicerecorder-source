package com.fathi.voicerecorder.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import com.fathi.voicerecorder.*

/** Add a starter or saved template to the end of the list, or save the current list under a name. */
@Composable
internal fun FilterTemplatesDialog(chain:OrderedAudioEffects,onChange:(OrderedAudioEffects,String)->Unit,onDismiss:()->Unit){
 val view=LocalView.current
 val root=remember{LargeModelStore.root()}
 val templateRead=remember{runCatching{NoiseTemplates.list(root)}}
 var saved by remember{mutableStateOf(templateRead.getOrDefault(emptyList()))}
 LaunchedEffect(Unit){templateRead.exceptionOrNull()?.let{view.announceForAccessibility("Could not read the saved noise-reduction templates. "+(it.message ?: it.javaClass.simpleName)+". Starter templates still work.");AppLog.error("Could not read saved noise-reduction templates",it)}}
 var name by remember{mutableStateOf("")}
 var message by remember{mutableStateOf<String?>(null)}
 fun say(t:String){message=t;view.announceForAccessibility(t)}
 AlertDialog(onDismissRequest=onDismiss,title={Text("Noise-reduction templates")},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState())){
  Text("Adding a template puts its filters at the end of this list. Nothing already in the list is changed. Press Apply filter list afterward to keep it.")
  message?.let{Text(it,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})}
  Text("Starter templates")
  NoiseTemplates.STARTERS.forEach{s->
   Text(s.name+": "+s.help)
   TextButton(onClick={try{onChange(NoiseTemplates.addTo(chain,NoiseTemplates.starter(s.name)),s.name+" added, "+filterCount(s.kinds.size))}catch(e:Exception){say(e.message ?: "Could not add")}}){Text("Add starter "+s.name)}
  }
  HorizontalDivider()
  Text("Your own templates, kept in the Filter folder and shared by all projects")
  if(saved.isEmpty())Text("None saved yet")
  saved.forEach{n->
   TextButton(onClick={try{val t=NoiseTemplates.load(root,n);onChange(NoiseTemplates.addTo(chain,t),n+" added: "+NoiseTemplates.summary(t))}catch(e:Exception){say(e.message ?: "Could not add")}}){Text("Add template "+n)}
   TextButton(onClick={NoiseTemplates.delete(root,n);saved=NoiseTemplates.list(root);say("Template "+n+" deleted")}){Text("Delete template "+n)}
  }
  HorizontalDivider()
  OutlinedTextField(value=name,onValueChange={name=it},singleLine=true,label={Text("Template name, for example Room hiss strong")})
  TextButton(onClick={try{NoiseTemplates.save(root,name,chain);saved=NoiseTemplates.list(root);say("Template "+name.trim()+" saved with "+filterCount(chain.items.size))}catch(e:Exception){say(e.message ?: "Could not save")}}){Text("Save this filter list as a template")}
 }},confirmButton={TextButton(onClick=onDismiss){Text("Close")}})
}
