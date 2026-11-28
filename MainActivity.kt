package com.myvideo.player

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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val Black = Color(0xFF050508)
private val Panel = Color(0xFF15151D)
private val Blue = Color(0xFF28BFFF)
private val Purple = Color(0xFF9B5CFF)

data class VideoFile(val uri: Uri, val title: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VideoHome() }
    }
}

@Composable
private fun VideoHome() {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var videos by remember { mutableStateOf(listOf<VideoFile>()) }
    var selected by remember { mutableStateOf<VideoFile?>(null) }
    var query by remember { mutableStateOf("") }
    var speed by remember { mutableFloatStateOf(1f) }
    var playing by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val added = uris.map { uri ->
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            var name = "Video file"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
            VideoFile(uri, name)
        }
        videos = (videos + added).distinctBy { it.uri }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Black, surface = Panel, primary = Blue,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF071522), Black, Black))).padding(horizontal = 16.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MyVideo", fontSize = 29.sp, fontWeight = FontWeight.ExtraBold)
                    Text("YOUR LOCAL VIDEO LIBRARY", color = Color(0xFF9EAAB7), fontSize = 10.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = { picker.launch(arrayOf("video/*")) }) {
                    Icon(Icons.Default.Add, "Add videos", tint = Color.White)
                }
            }

            if (selected != null) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black, RoundedCornerShape(16.dp)),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                            controllerAutoShow = true
                        }
                    },
                    update = { it.player = player }
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(selected!!.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        speed = when (speed) { 0.5f -> 1f; 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; else -> 0.5f }
                        player.playbackParameters = PlaybackParameters(speed)
                    }) { Text("${speed}x", color = Blue) }
                }
            } else {
                Box(Modifier.fillMaxWidth().height(170.dp).background(Panel, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.OndemandVideo, null, tint = Blue, modifier = Modifier.size(54.dp))
                        Text("Your videos, beautifully played", fontWeight = FontWeight.Bold)
                        Text("Choose videos stored on this phone", color = Color.LightGray, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search videos") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true, shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Blue, unfocusedBorderColor = Color(0xFF343C48),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Video library", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${videos.size} videos", color = Color.LightGray, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (videos.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Button(onClick = { picker.launch(arrayOf("video/*")) }) { Icon(Icons.Default.VideoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Add videos") }
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 18.dp)) {
                    items(videos.filter { it.title.contains(query, true) }) { video ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp)
                                .background(Panel, RoundedCornerShape(15.dp))
                                .clickable {
                                    selected = video
                                    player.setMediaItem(MediaItem.fromUri(video.uri))
                                    player.prepare()
                                    player.play()
                                    playing = true
                                }.padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(54.dp).background(Brush.linearGradient(listOf(Blue, Purple)), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(video.title, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Icon(Icons.Default.ChevronRight, null, tint = Color.LightGray)
                        }
                    }
                }
            }
            if (selected != null) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }) { Text("−10 sec", color = Blue) }
                    TextButton(onClick = { if (player.isPlaying) player.pause() else player.play(); playing = player.isPlaying }) {
                        Icon(if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Blue)
                        Text(if (player.isPlaying) "Pause" else "Play", color = Blue)
                    }
                    TextButton(onClick = { player.seekTo(player.currentPosition + 10_000) }) { Text("+10 sec", color = Blue) }
                }
            }
        }
    }
}
