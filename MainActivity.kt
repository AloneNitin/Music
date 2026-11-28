package com.mymusic.player

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay

private val Black = Color(0xFF050508)
private val Panel = Color(0xFF15151D)
private val Purple = Color(0xFFB45CFF)
private val Cyan = Color(0xFF35D8FF)

data class AudioTrack(val uri: Uri, val title: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusicHome() }
    }
}

@Composable
private fun MusicHome() {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    val token = remember {
        SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
    }
    val future = remember { MediaController.Builder(context, token).buildAsync() }

    DisposableEffect(future) {
        future.addListener({
            try { controller = future.get() } catch (_: Exception) { }
        }, context.mainExecutor)
        onDispose { controller?.release() }
    }

    var tracks by remember { mutableStateOf(listOf<AudioTrack>()) }
    var currentTitle by remember { mutableStateOf("Choose your first song") }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(1f) }
    var query by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val added = uris.map { uri ->
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            var name = "Audio file"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
            AudioTrack(uri, name)
        }
        tracks = (tracks + added).distinctBy { it.uri }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentTitle = mediaItem?.mediaMetadata?.title?.toString() ?: "MyMusic"
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                duration = (controller?.duration?.takeIf { it > 0 } ?: 1L).toFloat()
            }
        }
        controller?.addListener(listener)
        onDispose { controller?.removeListener(listener) }
    }

    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                position = it.currentPosition.toFloat()
                duration = (it.duration.takeIf { d -> d > 0 } ?: 1L).toFloat()
                playing = it.isPlaying
                currentTitle = it.currentMediaItem?.mediaMetadata?.title?.toString() ?: currentTitle
            }
            delay(500)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Black, surface = Panel, primary = Purple,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151022), Black, Black))).padding(horizontal = 18.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MyMusic", fontSize = 29.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("YOUR OFFLINE SOUNDTRACK", color = Color(0xFFAAA6B5), fontSize = 10.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                    Icon(Icons.Default.Add, "Add music", tint = Color.White)
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search your music") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF393544),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your library", fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${tracks.size} tracks", color = Color.LightGray, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (tracks.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.LibraryMusic, null, tint = Purple, modifier = Modifier.size(62.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Your music starts here", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Add audio files stored on this phone.", color = Color.LightGray)
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Add songs") }
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                    itemsIndexed(tracks.filter { it.title.contains(query, true) }) { _, track ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Panel, RoundedCornerShape(16.dp))
                                .clickable {
                                    val index = tracks.indexOf(track)
                                    val items = tracks.map { t ->
                                        MediaItem.Builder().setUri(t.uri)
                                            .setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).build()).build()
                                    }
                                    controller?.setMediaItems(items, index, 0L)
                                    controller?.prepare()
                                    controller?.play()
                                    currentTitle = track.title
                                }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(46.dp).background(
                                Brush.linearGradient(listOf(Purple, Cyan)), RoundedCornerShape(12.dp)
                            ), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, null, tint = Color.White)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(track.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            IconButton(onClick = {
                                val index = tracks.indexOf(track)
                                val items = tracks.map { t -> MediaItem.Builder().setUri(t.uri).setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).build()).build() }
                                controller?.setMediaItems(items, index, 0L); controller?.prepare(); controller?.play()
                            }) { Icon(Icons.Default.PlayArrow, "Play", tint = Purple) }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(Color(0xFF20182C), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).padding(14.dp)) {
                Text("NOW PLAYING", color = Purple, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text(currentTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                Slider(
                    value = position.coerceIn(0f, duration.coerceAtLeast(1f)),
                    onValueChange = { position = it; controller?.seekTo(it.toLong()) },
                    valueRange = 0f..duration.coerceAtLeast(1f),
                    colors = SliderDefaults.colors(thumbColor = Purple, activeTrackColor = Purple)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { controller?.seekToPreviousMediaItem() }) { Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White) }
                    FilledIconButton(onClick = {
                        if (controller?.isPlaying == true) controller?.pause() else controller?.play()
                    }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Purple)) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", tint = Color.White)
                    }
                    IconButton(onClick = { controller?.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, "Next", tint = Color.White) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
