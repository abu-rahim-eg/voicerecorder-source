package com.fathi.voicerecorder.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fathi.voicerecorder.LinkedAudioLibrary
import com.fathi.voicerecorder.AppLog
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.*

/** Linked sources can be browsed/played without copying. WAV decisions can open in-place; other editing uses explicit import. */
@Composable
internal fun LinkedAudioControl(revision: Int,onImport: (Uri)->Unit,onEditInPlace:(LinkedAudioLibrary.Entry)->Unit) {
    val context=LocalContext.current;val library=remember { LinkedAudioLibrary(context) };val scope=rememberCoroutineScope()
    var roots by remember { mutableStateOf(listOf<LinkedAudioLibrary.Entry>()) }
    var stack by remember { mutableStateOf(listOf<LinkedAudioLibrary.Entry>()) }
    var children by remember { mutableStateOf(listOf<LinkedAudioLibrary.Entry>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(revision) { roots=withContext(Dispatchers.IO) {library.list()} }
    val folderOwner=remember { com.fathi.voicerecorder.ProjectOperationOwner({}, {AppLog.error("Linked folder ownership failed",it)}) }
    var folderJob by remember {mutableStateOf<Job?>(null)}
    var folderBusy by remember {mutableStateOf(false)}
    DisposableEffect(folderOwner){onDispose{folderOwner.dispose()}}
    fun closeFolder(){folderJob?.cancel();stack=emptyList();children=emptyList()}
    fun open(entry: LinkedAudioLibrary.Entry,parentStack:List<LinkedAudioLibrary.Entry> = stack) {
        val token=folderOwner.begin() ?: return
        folderBusy=true;error=null
        AppLog.log("Linked folder read-only listing requested")
        val operation=scope.launch(start=CoroutineStart.LAZY) {
            try {
                val found=withContext(Dispatchers.IO) {
                    val coroutine=kotlin.coroutines.coroutineContext
                    library.children(entry.uri){!coroutine.isActive}
                }
                if(folderOwner.current(token)){children=found;stack=parentStack+entry;error=null}
                AppLog.log("Linked folder listing finished: "+found.size+" supported entries")
            }catch(e:CancellationException){AppLog.log("Linked folder listing cancelled");throw e}
            catch(e:Exception){AppLog.error("Linked folder open failed",e);if(folderOwner.current(token))error="Cannot read folder: "+(e.message ?: "permission unavailable")}
            finally{if(folderOwner.current(token))folderBusy=false}
        }
        folderJob=operation
        operation.invokeOnCompletion{scope.launch(Dispatchers.Main.immediate){if(folderJob===operation)folderBusy=false};folderOwner.complete(token)}
        folderOwner.attach(token){operation.cancel()};operation.start()
    }
    Column {
        if(roots.isNotEmpty())Text("Linked external sources (read-only, no audio copied)")
        LazyColumn(Modifier.heightIn(max=180.dp)) {items(roots,key={it.uri.toString()}) { entry -> Column {
            TextButton(enabled=!folderBusy,onClick={if(entry.folder)open(entry) else playing=entry.uri}) {Text((if(entry.folder)"Open folder: " else "Play linked file: ")+entry.name)}
            if(!entry.folder && entry.name.endsWith(".wav",ignoreCase=true))TextButton(onClick={stack=emptyList();onEditInPlace(entry)}){Text("Edit WAV in place, no copy: "+entry.name)}
            if(!entry.folder)TextButton(onClick={onImport(entry.uri)}) {Text("Copy linked file for editing: "+entry.name)}
            TextButton(onClick={library.remove(entry.uri);roots=library.list()}) {Text("Remove link: "+entry.name)}
        } } }
        if(folderBusy)TextButton(onClick={folderJob?.cancel()}){Text("Cancel folder listing")}
        SpokenNotice(error)
    }
    if(stack.isNotEmpty()) AlertDialog(onDismissRequest={closeFolder()},title={Text("Folder: "+stack.last().name)},text={Column {
        if(folderBusy)Text("Reading folder. Close cancels after the current provider call returns.")
        Text("Read-only links. Edit WAV in place opens project decisions and mixed preview without copying or moving the source. Other formats still need explicit copy for the existing editors. Removing a link never deletes source audio.")
        LazyColumn(Modifier.heightIn(max=360.dp)) {items(children,key={it.uri.toString()}) {entry ->Column {
            TextButton(enabled=!folderBusy,onClick={if(entry.folder)open(entry) else playing=entry.uri}) {Text((if(entry.folder)"Open folder: " else "Play: ")+entry.name)}
            if(!entry.folder && entry.name.endsWith(".wav",ignoreCase=true))TextButton(onClick={stack=emptyList();onEditInPlace(entry)}){Text("Edit WAV in place, no copy: "+entry.name)}
            if(!entry.folder)TextButton(onClick={onImport(entry.uri)}) {Text("Copy to recordings for editing: "+entry.name)}
        }}}
    }},confirmButton={TextButton(onClick={closeFolder()}) {Text("Close folder browser")}},dismissButton={if(stack.size>1)TextButton(enabled=!folderBusy,onClick={
        val parent=stack[stack.lastIndex-1];open(parent,stack.dropLast(2))
    }) {Text("Parent folder")}})
    playing?.let {uri ->LinkedAudioPlayer(uri) {playing=null}}
}

@Composable
private fun LinkedAudioPlayer(uri: Uri,onDismiss: ()->Unit) {
    val context=LocalContext.current
    val player=remember(uri) {ExoPlayer.Builder(context).build().apply{
        setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true)
        setHandleAudioBecomingNoisy(true)
    }}
    var position by remember(player) {mutableStateOf(0L)};var duration by remember(player) {mutableStateOf(0L)};var active by remember(player) {mutableStateOf(false)};var loop by remember(player) {mutableStateOf(false)};var issue by remember(player) {mutableStateOf<String?>(null)}
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(player) {
        val listener=object: androidx.media3.common.Player.Listener {override fun onPlayerError(error: androidx.media3.common.PlaybackException) {issue="Linked playback failed: "+com.fathi.voicerecorder.PlaybackError.spoken(error.errorCodeName)+".";AppLog.error("Linked playback failed",error)}}
        val observer=androidx.lifecycle.LifecycleEventObserver {_,event ->if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)player.pause()}
        lifecycle.lifecycle.addObserver(observer);player.addListener(listener)
        AppLog.log("Linked read-only playback opened")
        player.setMediaItem(MediaItem.fromUri(uri));player.prepare()
        onDispose {AppLog.log("Linked playback closed");lifecycle.lifecycle.removeObserver(observer);player.release()}
    }
    LaunchedEffect(player) {while(isActive) {position=player.currentPosition.coerceAtLeast(0);duration=player.duration.coerceAtLeast(0);active=player.isPlaying;delay(200)}}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Linked audio playback")},text={Column {
        Text("Read-only source. No audio copied or modified.")
        PreviewControls("Linked audio",position,duration,active,loop,onSeek={AppLog.log("Linked playback seek requested");player.seekTo(it.coerceIn(0L,duration.coerceAtLeast(0)))},onToggle={
            if(player.isPlaying){AppLog.log("Linked playback pause requested");player.pause()}
            else {
                if(player.playerError!=null){issue=null;player.prepare()}
                if(player.playbackState==androidx.media3.common.Player.STATE_ENDED)player.seekTo(0)
                AppLog.log("Linked playback play requested");player.play()
            }
        },onLoop={AppLog.log("Linked playback loop="+it);loop=it;player.repeatMode=if(it)androidx.media3.common.Player.REPEAT_MODE_ONE else androidx.media3.common.Player.REPEAT_MODE_OFF})
        SpokenNotice(issue)
    }},confirmButton={TextButton(onClick=onDismiss) {Text("Close linked playback")}})
}
