package com.fathi.voicerecorder.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import com.fathi.voicerecorder.*
import kotlinx.coroutines.*
import java.io.File

/** Read-only declaration before save, repeated on successful publication. */
@Composable internal fun WorkingAudioReadout(input:File,saved:String?,issue:String?=null){
 var notice by remember(input){mutableStateOf("Inspecting output rate/depth/channels")}
 val view=LocalView.current
 LaunchedEffect(input){notice=try{withContext(Dispatchers.IO){WorkingAudioNotice.describe(WavIO.read(input))}}catch(e:CancellationException){throw e}catch(e:Exception){"Cannot verify working output: "+e.message+". No format fallback."}}
 Text(notice)
 LaunchedEffect(saved,notice){if(saved!=null)view.announceForAccessibility("Saved separate result. "+notice)}
 LaunchedEffect(issue){issue?.let{view.announceForAccessibility(it)}}
 if(saved!=null)Text(notice,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
}
