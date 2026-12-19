package com.fathi.voicerecorder.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
internal fun PlaybackAppDialog(onSelect: (String)->Unit,onDismiss: ()->Unit) {
 val context=LocalContext.current
 var apps by remember { mutableStateOf<List<Pair<String,String>>>(emptyList()) };var query by remember { mutableStateOf("") };var issue by remember { mutableStateOf<String?>(null) }
 LaunchedEffect(Unit) { try {
  apps=withContext(Dispatchers.IO) {
   val pm=context.packageManager
   @Suppress("DEPRECATION") val found=pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
   found.filter { it.activityInfo.packageName!=context.packageName }.map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
  }
 } catch(e: CancellationException) { throw e } catch(_: Exception) { issue="Cannot list visible launcher apps" } }
 AlertDialog(onDismissRequest=onDismiss,title={ Text("Playback capture source") },text={ Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())) {
  Text("Choose all eligible playback audio or one visible launcher app. Android consent, same-profile and app capture policy still apply; protected audio and calls may be unavailable. Choosing an app does not guarantee it permits recording. Shared-UID app groups are rejected rather than claiming isolation.")
  TextButton(onClick={ onSelect("") }) { Text("All eligible playback apps") }
  OutlinedTextField(value=query,onValueChange={ query=it },label={ Text("Search visible apps") },singleLine=true)
  for((pkg,label) in apps.filter { it.first.contains(query,true) || it.second.contains(query,true) }) TextButton(onClick={ onSelect(pkg) }) { Text(label+"\n"+pkg) }
  issue?.let { Text(it, modifier = Modifier.semantics{liveRegion=LiveRegionMode.Polite}) }
 } },confirmButton={ TextButton(onClick=onDismiss) { Text("Cancel") } })
}
