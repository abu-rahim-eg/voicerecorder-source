package com.fathi.voicerecorder.ui

import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import com.fathi.voicerecorder.AppLog
import java.io.File

/** Standalone export/preparation windows own one paused source player. No automatic playback. */
@Composable
internal fun FilePreviewPlayer(file: File, startLooped: Boolean = false) {
 val context=LocalContext.current
 val player=remember(file) { ExoPlayer.Builder(context).build().apply {
  setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true)
  setHandleAudioBecomingNoisy(true)
 } }
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
 DisposableEffect(player,lifecycle) {
  val observer=androidx.lifecycle.LifecycleEventObserver { _,event -> if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) player.pause() }
  lifecycle.lifecycle.addObserver(observer)
  onDispose {lifecycle.lifecycle.removeObserver(observer)}
 }
 var position by remember(file) {mutableStateOf(0L)};var duration by remember(file) {mutableStateOf(0L)}
 var playing by remember(file) {mutableStateOf(false)};var loop by remember(file) {mutableStateOf(startLooped)}
 var error by remember(file) {mutableStateOf<String?>(null)}
 DisposableEffect(player) {
  val listener=object:Player.Listener {
   override fun onPlayerError(e: androidx.media3.common.PlaybackException) { error="The player stopped on this file. It may be damaged or in a format the player cannot open.";AppLog.error("File preview playback failed "+e.errorCodeName,e) }
  }
  player.addListener(listener)
  onDispose {
   try{com.fathi.voicerecorder.ResourceCleanup.all({player.removeListener(listener)},{player.release()})}
   catch(e:Exception){AppLog.error("File preview cleanup failed",e)}
  }
 }
 LaunchedEffect(player){
  try{player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));player.repeatMode=if(loop)Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF;player.prepare()}
  catch(e:Exception){error="The player could not start on this file. It may be in use or in a format the player cannot open.";AppLog.error("File preview initialization failed",e)}
 }
 LaunchedEffect(player) {while(true) {position=player.currentPosition;duration=player.duration.coerceAtLeast(0);playing=player.isPlaying;delay(100)}}
 SpokenNotice(error)
 WaveformNavigation(file,position){player.seekTo(it.coerceIn(0L,duration))}
 PreviewControls("Source: "+file.name,position,duration,playing,loop,
  onSeek={player.seekTo(it.coerceIn(0L,duration))},
  onToggle={if(player.isPlaying)player.pause() else {if(player.playerError!=null){error=null;player.prepare()};if(player.playbackState==Player.STATE_ENDED)player.seekTo(0);player.play()}},
  onLoop={loop=it;player.repeatMode=if(it)Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF},sourcePath=file.absolutePath)
}
