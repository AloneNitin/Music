package com.mymusic.player

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ContentUris
import android.content.Intent
import android.content.ContentValues
import android.media.MediaMetadataRetriever
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import java.util.Locale
import kotlin.math.roundToInt

private val Ink = Color(0xFFFFFFFF)
private val SurfaceDark = Color(0xFFF5F5F5)
private val Red = Color(0xFFE53935)
private val Muted = Color(0xFF667085)

private data class VideoEntry(
    val id: Long,
    val title: String,
    val uri: Uri,
    val duration: Long,
    val size: Long,
    val date: Long,
    val folder: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.WHITE
        window.navigationBarColor = android.graphics.Color.WHITE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        setContent { NovaPlayerApp() }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try { enterPictureInPictureMode(PictureInPictureParams.Builder().build()) } catch (_: Exception) { }
        }
    }
}

@Composable
private fun NovaPlayerApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nova_player", 0) }
    val player = remember { NovaPlayerEngine.get(context) }
    var videos by remember { mutableStateOf(emptyList<VideoEntry>()) }
    var current by remember { mutableStateOf<VideoEntry?>(null) }
    var search by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Home") }
    var permission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, videoPermission()) == PackageManager.PERMISSION_GRANTED)
    }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()) }
    var history by remember { mutableStateOf(prefs.getStringSet("history", emptySet())?.toList() ?: emptyList()) }
    var speed by remember { mutableFloatStateOf(1f) }
    var repeat by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf("Name") }
    var networkDialog by remember { mutableStateOf(false) }
    var networkUrl by remember { mutableStateOf("") }
    var isFullScreen by remember { mutableStateOf(false) }
    var subtitleUri by remember { mutableStateOf<Uri?>(null) }
    var subtitleDelay by remember { mutableLongStateOf(0L) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var aspectMode by remember { mutableIntStateOf(0) }
    var rotation by remember { mutableIntStateOf(0) }
    var fileInfo by remember { mutableStateOf<VideoEntry?>(null) }
    val playlists = remember {
        mutableStateMapOf<String, Set<String>>().apply {
            prefs.all.filterKeys { it.startsWith("playlist_") }.forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                this[key.removePrefix("playlist_")] = (value as? Set<String>)?.toSet() ?: emptySet()
            }
        }
    }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var playlistName by remember { mutableStateOf("") }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var addToPlaylistVideo by remember { mutableStateOf<VideoEntry?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission = it
    }
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && current != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            subtitleUri = uri
            val mime = when (context.contentResolver.getType(uri)?.lowercase(Locale.ROOT)) {
                "application/x-subrip" -> MimeTypes.APPLICATION_SUBRIP
                "text/vtt" -> MimeTypes.TEXT_VTT
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val config = MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(mime)
                .setLanguage("und").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
            val itemBuilder = MediaItem.Builder().setUri(current!!.uri)
            context.contentResolver.getType(current!!.uri)?.let { itemBuilder.setMimeType(it) }
            val item = itemBuilder.setSubtitleConfigurations(listOf(config)).build()
            player.setMediaItem(item)
            player.prepare()
            player.seekTo(prefs.getLong("pos_${current!!.id}", 0L))
            player.play()
            NovaPlaybackService.start(context)
        }
    }

    fun refresh() {
        val list = mutableListOf<VideoEntry>()
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION, MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.RELATIVE_PATH
        )
        val selection: String?
        val selectionArgs: Array<String>?
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selection = "${MediaStore.MediaColumns.IS_TRASHED}=0 AND ${MediaStore.MediaColumns.IS_PENDING}=0"
            selectionArgs = null
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selection = "${MediaStore.MediaColumns.IS_PENDING}=0"
            selectionArgs = null
        } else {
            selection = null
            selectionArgs = null
        }
        context.contentResolver.query(collection, columns, selection, selectionArgs, MediaStore.Video.Media.DATE_ADDED + " DESC")?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val duration = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val size = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val date = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val folder = c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            while (c.moveToNext()) {
                val videoId = c.getLong(id)
                list.add(VideoEntry(videoId, c.getString(name) ?: "Video", ContentUris.withAppendedId(collection, videoId),
                    c.getLong(duration), c.getLong(size), c.getLong(date), if (folder >= 0) c.getString(folder) ?: "Videos" else "Videos"))
            }
        }
        videos = list
    }

    fun playVideo(video: VideoEntry) {
        current = video
        prefs.edit().putString("last_video", video.id.toString()).apply()
        history = (listOf(video.id.toString()) + history.filterNot { it == video.id.toString() }).take(30)
        prefs.edit().putStringSet("history", history.toSet()).apply()
        val videoBuilder = MediaItem.Builder().setUri(video.uri)
        context.contentResolver.getType(video.uri)?.let { videoBuilder.setMimeType(it) }
        val item = if (subtitleUri != null) {
            val type = if (context.contentResolver.getType(subtitleUri!!)?.contains("vtt") == true) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
            videoBuilder.setSubtitleConfigurations(listOf(
                MediaItem.SubtitleConfiguration.Builder(subtitleUri!!).setMimeType(type).setLanguage("und").build()
            )).build()
        } else videoBuilder.build()
        val playlistQueue = if (tab == "Playlists" && selectedPlaylist != null) videos.filter { playlists[selectedPlaylist]?.contains(it.id.toString()) == true } else videos
        val queue = playlistQueue.ifEmpty { listOf(video) }
        val startIndex = queue.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
        val queueItems = queue.map { entry ->
            if (entry.id == video.id) item else {
                val builder = MediaItem.Builder().setUri(entry.uri)
                context.contentResolver.getType(entry.uri)?.let { builder.setMimeType(it) }
                builder.build()
            }
        }
        player.setMediaItems(queueItems, startIndex, prefs.getLong("pos_${video.id}", 0L))
        player.prepare()
        player.play()
        NovaPlaybackService.start(context)
        tab = "Player"
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val cause = error.cause?.message
                playerError = buildString {
                    append(error.errorCodeName)
                    append(": ")
                    append(error.message ?: "This video could not be played.")
                    if (!cause.isNullOrBlank()) append("\nDetails: ").append(cause)
                    append("\n\nCheck that the file is a supported video format and can be opened by other players.")
                }
            }
        }
        player.addListener(listener)
        onDispose {
            current?.let { prefs.edit().putLong("pos_${it.id}", player.currentPosition).apply() }
            player.removeListener(listener)
        }
    }
    LaunchedEffect(permission) { if (permission) refresh() }
    LaunchedEffect(player.isPlaying) { }

    val filtered = videos.filter { it.title.contains(search, true) || it.folder.contains(search, true) }
    val ordered = when (sort) {
        "Date" -> filtered.sortedByDescending { it.date }
        "Size" -> filtered.sortedByDescending { it.size }
        "Duration" -> filtered.sortedByDescending { it.duration }
        else -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color.Black,
        onPrimary = Color.White,
        background = Ink,
        onBackground = Color(0xFF17202A),
        surface = SurfaceDark,
        onSurface = Color(0xFF17202A),
        secondary = Red
    )) {
        if (tab == "Player" && current != null) {
            BackHandler { tab = "Home"; isFullScreen = false; (context as? ComponentActivity)?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            PlayerScreen(
                title = current!!.title, player = player, speed = speed, repeat = repeat, isPlaying = isPlaying,
                onSpeed = { speed = it; player.setPlaybackParameters(PlaybackParameters(it)) },
                onRepeat = { repeat = !repeat; player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF },
                onSubtitle = { subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream")) },
                onFullscreen = {
                    isFullScreen = !isFullScreen
                    (context as? ComponentActivity)?.requestedOrientation = if (isFullScreen) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                },
                onPrevious = { player.seekToPreviousMediaItem() },
                onNext = { player.seekToNextMediaItem() },
                onBack = { tab = "Home" },
                onSeek = { delta -> player.seekTo((player.currentPosition + delta).coerceAtLeast(0L)) },
                onGesture = { vertical, dx ->
                    val audio = context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
                    if (dx < 0) {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (now - (vertical / 18f).roundToInt()).coerceIn(0, max), 0)
                    } else {
                        val activity = context as? ComponentActivity
                        if (activity != null) {
                            val attrs = activity.window.attributes
                            val base = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                            attrs.screenBrightness = (base - vertical / 900f).coerceIn(0.05f, 1f)
                            activity.window.attributes = attrs
                        }
                    }
                },
                onDelay = { subtitleDelay += it; playerError = "Subtitle delay setting: ${subtitleDelay} ms. Media3 1.5.1 does not expose a reliable per-item subtitle offset for all external formats." },
                onAudioTracks = { TrackSelectionDialogBuilder(context, "Audio tracks", player, C.TRACK_TYPE_AUDIO).build().show() },
                onTextTracks = { TrackSelectionDialogBuilder(context, "Subtitle tracks", player, C.TRACK_TYPE_TEXT).build().show() },
                aspectMode = aspectMode, onAspect = { aspectMode = (aspectMode + 1) % 4 },
                rotationDegrees = rotation, onRotate = { rotation = (rotation + 90) % 360 }
            )
            playerError?.let { msg ->
                AlertDialog(onDismissRequest = { playerError = null }, title = { Text("Novaplay") },
                    text = { Text(msg) }, confirmButton = { TextButton(onClick = { playerError = null }) { Text("OK") } })
            }
        } else {
            Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NOVAPLAY", color = Red, fontWeight = FontWeight.Black, fontSize = 23.sp, letterSpacing = 2.sp)
                        Text("Your videos. Your control.", color = Muted, fontSize = 11.sp)
                    }
                    IconButton(onClick = { networkDialog = true }) { Icon(Icons.Default.Language, "Network video") }
                    IconButton(onClick = { if (permission) refresh() else permissionLauncher.launch(videoPermission()) }) { Icon(Icons.Default.Refresh, "Refresh") }
                }
                if (current != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).background(SurfaceDark, RoundedCornerShape(12.dp)).clickable { tab = "Player" }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayCircle, null, tint = Red)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Continue watching", color = Muted, fontSize = 11.sp)
                            Text(current!!.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Default.ChevronRight, null)
                    }
                }
                OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    placeholder = { Text("Search videos or folders") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Home", "Folders", "Favorites", "History", "Playlists").forEach { item ->
                        FilterChip(selected = tab == item, onClick = { tab = item }, label = { Text(item) })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${videos.size} videos", color = Muted, modifier = Modifier.weight(1f))
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { expanded = true }) { Icon(Icons.Default.Sort, null); Text("Sort: ${sort}") }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            listOf("Name", "Date", "Size", "Duration").forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { sort = option; expanded = false })
                            }
                        }
                    }
                }
                if (!permission) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.VideoLibrary, null, tint = Red, modifier = Modifier.size(54.dp))
                            Text("Allow video access to scan your phone")
                            Button(onClick = { permissionLauncher.launch(videoPermission()) }) { Text("Allow access") }
                        }
                    }
                } else {
                    val visible = when (tab) {
                        "Favorites" -> ordered.filter { favorites.contains(it.id.toString()) }
                        "History" -> history.mapNotNull { id -> videos.find { it.id.toString() == id } }
                        "Folders" -> ordered.distinctBy { it.folder }
                        "Playlists" -> if (selectedPlaylist != null) ordered.filter { playlists[selectedPlaylist]?.contains(it.id.toString()) == true } else emptyList()
                        else -> ordered
                    }
                    if (tab == "Playlists") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(selectedPlaylist ?: "Your playlists", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            if (selectedPlaylist != null) TextButton(onClick = { selectedPlaylist = null }) { Text("Back") }
                            TextButton(onClick = { playlistName = ""; showCreatePlaylist = true }) { Text("+ New") }
                        }
                        if (selectedPlaylist == null) {
                            Column(Modifier.padding(horizontal = 12.dp)) {
                                playlists.keys.toList().forEach { name ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(SurfaceDark, RoundedCornerShape(12.dp)).clickable { selectedPlaylist = name }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.QueueMusic, null, tint = Red)
                                        Spacer(Modifier.width(12.dp))
                                        Text(name, modifier = Modifier.weight(1f))
                                        Text("${playlists[name]?.size ?: 0} videos", color = Muted)
                                    }
                                }
                            }
                        } else {
                            Column(Modifier.padding(horizontal = 12.dp)) {
                                visible.forEach { video ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(SurfaceDark, RoundedCornerShape(12.dp)).clickable { playVideo(video) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Movie, null, tint = Red)
                                        Spacer(Modifier.width(10.dp))
                                        Text(video.title, modifier = Modifier.weight(1f), maxLines = 1)
                                        TextButton(onClick = {
                                            val updated = (playlists[selectedPlaylist] ?: emptySet()) - video.id.toString()
                                            playlists[selectedPlaylist!!] = updated
                                            prefs.edit().putStringSet("playlist_$selectedPlaylist", updated).apply()
                                        }) { Text("Remove") }
                                    }
                                }
                            }
                        }
                    } else
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        if (visible.isEmpty()) {
                            Text(if (tab == "Favorites") "No favorites yet. Tap the star on a video." else "No videos found on this device.",
                                color = Muted, modifier = Modifier.padding(24.dp))
                        }
                        visible.forEach { video ->
                            VideoRow(video, isFavorite = favorites.contains(video.id.toString()), isFolder = tab == "Folders",
                                onClick = { if (tab == "Folders") { search = video.folder; tab = "Home" } else playVideo(video) },
                                onFavorite = {
                                    favorites = if (favorites.contains(video.id.toString())) favorites - video.id.toString() else favorites + video.id.toString()
                                    prefs.edit().putStringSet("favorites", favorites).apply()
                                },
                                onInfo = { fileInfo = video },
                                onShare = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/*"
                                        putExtra(Intent.EXTRA_STREAM, video.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share video"))
                                },
                                onAddToPlaylist = { addToPlaylistVideo = video })
                        }
                    }
                }
            }
        }
        if (showCreatePlaylist) {
            AlertDialog(onDismissRequest = { showCreatePlaylist = false }, title = { Text("Create playlist") },
                text = { OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text("Playlist name") }, singleLine = true) },
                confirmButton = { TextButton(onClick = {
                    val name = playlistName.trim()
                    if (name.isNotEmpty() && !playlists.containsKey(name)) {
                        playlists[name] = emptySet()
                        prefs.edit().putStringSet("playlist_$name", emptySet()).apply()
                    }
                    showCreatePlaylist = false
                }) { Text("Create") } },
                dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel") } })
        }
        addToPlaylistVideo?.let { video ->
            AlertDialog(onDismissRequest = { addToPlaylistVideo = null }, title = { Text("Add to playlist") },
                text = { Column {
                    if (playlists.isEmpty()) Text("Create a playlist first from the Playlists tab.")
                    playlists.keys.forEach { name ->
                        TextButton(onClick = {
                            val updated = (playlists[name] ?: emptySet()) + video.id.toString()
                            playlists[name] = updated
                            prefs.edit().putStringSet("playlist_$name", updated).apply()
                            addToPlaylistVideo = null
                        }) { Text(name) }
                    }
                } },
                confirmButton = { TextButton(onClick = { addToPlaylistVideo = null }) { Text("Close") } })
        }
        fileInfo?.let { video ->
            AlertDialog(onDismissRequest = { fileInfo = null }, title = { Text("Video details") },
                text = { Text("Name: ${video.title}\\nFolder: ${video.folder}\\nDuration: ${durationText(video.duration)}\\nSize: ${sizeText(video.size)}\\nDate added: ${video.date}") },
                confirmButton = { TextButton(onClick = { fileInfo = null }) { Text("Close") } })
        }
        if (networkDialog) {
            AlertDialog(onDismissRequest = { networkDialog = false }, title = { Text("Play network video") },
                text = { Column {
                    Text("Enter a direct video URL or a video address on your local Wi-Fi.")
                    OutlinedTextField(value = networkUrl, onValueChange = { networkUrl = it }, label = { Text("https:// or http:// URL") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                } },
                confirmButton = { TextButton(onClick = {
                    val uri = Uri.parse(networkUrl.trim())
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        current = VideoEntry(-1, uri.lastPathSegment ?: "Network video", uri, 0, 0, 0, "Network")
                        player.setMediaItem(MediaItem.fromUri(uri)); player.prepare(); player.play(); NovaPlaybackService.start(context); tab = "Player"; networkDialog = false
                    }
                }) { Text("Play") } },
                dismissButton = { TextButton(onClick = { networkDialog = false }) { Text("Cancel") } })
        }
    }
}

@Composable
private fun VideoRow(video: VideoEntry, isFavorite: Boolean, isFolder: Boolean, onClick: () -> Unit, onFavorite: () -> Unit, onInfo: () -> Unit, onShare: () -> Unit, onAddToPlaylist: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(SurfaceDark, RoundedCornerShape(12.dp))
        .clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(62.dp, 48.dp).background(Color(0xFF263B54), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(if (isFolder) Icons.Default.Folder else Icons.Default.Movie, null, tint = Red, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (isFolder) video.folder else video.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (isFolder) "Folder" else "${durationText(video.duration)} • ${sizeText(video.size)}", color = Muted, fontSize = 11.sp)
        }
        if (!isFolder) {
            var menu by remember { mutableStateOf(false) }
            IconButton(onClick = onFavorite) { Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite", tint = if (isFavorite) Red else Muted) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More options", tint = Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("File details") }, onClick = { menu = false; onInfo() })
                    DropdownMenuItem(text = { Text("Share video") }, onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text("Add to playlist") }, onClick = { menu = false; onAddToPlaylist() })
                }
            }
        }
        Icon(Icons.Default.PlayArrow, null, tint = Red)
    }
}

@Composable
private fun PlayerScreen(
    title: String, player: ExoPlayer, speed: Float, repeat: Boolean, isPlaying: Boolean,
    onSpeed: (Float) -> Unit, onRepeat: () -> Unit, onSubtitle: () -> Unit,
    onFullscreen: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onBack: () -> Unit, onSeek: (Long) -> Unit, onGesture: (Float, Float) -> Unit,
    onDelay: (Long) -> Unit, onAudioTracks: () -> Unit, onTextTracks: () -> Unit,
    aspectMode: Int, onAspect: () -> Unit, rotationDegrees: Int, onRotate: () -> Unit
) {
    var speedMenu by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    val equalizer = remember(player.audioSessionId) { try { if (player.audioSessionId != 0) Equalizer(0, player.audioSessionId) else null } catch (_: Exception) { null } }
    DisposableEffect(equalizer) { onDispose { try { equalizer?.release() } catch (_: Exception) { } } }
    var loopStart by remember { mutableLongStateOf(-1L) }
    var loopEnd by remember { mutableLongStateOf(-1L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTouchKey by remember { mutableIntStateOf(0) }
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var gestureProgress by remember { mutableFloatStateOf(0.5f) }
    LaunchedEffect(controlsTouchKey) {
        controlsVisible = true
        kotlinx.coroutines.delay(3000)
        controlsVisible = false
    }
    LaunchedEffect(gestureHint) {
        if (gestureHint != null) {
            kotlinx.coroutines.delay(1100)
            gestureHint = null
        }
    }
    LaunchedEffect(player, loopStart, loopEnd) {
        while (true) {
            if (loopStart >= 0L && loopEnd > loopStart && player.currentPosition >= loopEnd) player.seekTo(loopStart)
            kotlinx.coroutines.delay(150)
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        if (controlsVisible) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF202124)).padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { controlsTouchKey++; onBack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
                Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { controlsTouchKey++; onFullscreen() }) { Icon(Icons.Default.ScreenRotation, "Auto rotate", tint = Color.White) }
                IconButton(onClick = { controlsTouchKey++; showTools = !showTools }) { Icon(Icons.Default.Tune, "Player tools", tint = Red) }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            }, update = { view ->
                view.player = player
                view.resizeMode = when (aspectMode) { 1 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH; 2 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT; 3 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM; else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT }
                view.rotation = rotationDegrees.toFloat()
            })
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures(
                    onTap = { controlsTouchKey++ },
                    onDoubleTap = { point ->
                        val forward = point.x > size.width / 2
                        onSeek(if (forward) 10_000L else -10_000L)
                        controlsTouchKey++
                    }
                )
            })
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                detectVerticalDragGestures(onVerticalDrag = { change, drag ->
                    change.consume()
                    val volumeSide = change.position.x >= size.width / 2
                    gestureHint = if (volumeSide) "VOLUME" else "BRIGHTNESS"
                    gestureProgress = (gestureProgress - drag / 500f).coerceIn(0f, 1f)
                    onGesture(drag, if (volumeSide) -1f else 1f)
                })
            })
            if (gestureHint != null) {
                Box(Modifier.align(Alignment.Center).background(Color(0xCC202124), RoundedCornerShape(18.dp)).padding(horizontal = 22.dp, vertical = 14.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (gestureHint == "VOLUME") Icons.Default.VolumeUp else Icons.Default.Brightness6, null, tint = Color.White, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(gestureHint!!, color = Color.White, fontWeight = FontWeight.Bold)
                        Box(Modifier.width(6.dp).height(86.dp).background(Color(0xFF667085), RoundedCornerShape(8.dp)), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(gestureProgress).background(Red, RoundedCornerShape(8.dp)))
                        }
                        Text("Swipe up / down", color = Color.LightGray, fontSize = 11.sp)
                    }
                }
            }
        }
        if (showTools && controlsVisible) {
            Column(Modifier.fillMaxWidth().background(SurfaceDark).padding(10.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    Box {
                        TextButton(onClick = { speedMenu = true }) { Text("${speed}x speed") }
                        DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                            listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f).forEach {
                                DropdownMenuItem(text = { Text("${it}x") }, onClick = { onSpeed(it); speedMenu = false })
                            }
                        }
                    }
                    TextButton(onClick = onSubtitle) { Icon(Icons.Default.Subtitles, null); Text("Load subs") }
                    TextButton(onClick = onAudioTracks) { Icon(Icons.Default.Audiotrack, null); Text("Audio") }
                    TextButton(onClick = onTextTracks) { Icon(Icons.Default.ClosedCaption, null); Text("Tracks") }
                    TextButton(onClick = onRepeat) { Icon(Icons.Default.Repeat, null); Text(if (repeat) "Repeat on" else "Repeat off") }
                }
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onAspect) { Text("Aspect: ${listOf("Fit", "Width", "Height", "Zoom")[aspectMode]}") }
                    TextButton(onClick = onRotate) { Text("Rotate 90°") }
                }
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { onDelay(-250L) }) { Text("Subtitle −250ms") }
                    TextButton(onClick = { onDelay(250L) }) { Text("Subtitle +250ms") }
                }
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { showEqualizer = !showEqualizer }) { Text(if (showEqualizer) "Hide EQ" else "Equalizer") }
                }
                if (showEqualizer) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf("Flat", "Bass", "Rock", "Pop", "Classical", "Dance").forEach { preset ->
                            TextButton(enabled = equalizer != null, onClick = {
                                equalizer?.let { eq ->
                                    val range = eq.bandLevelRange
                                    val values = when (preset) {
                                        "Bass" -> listOf(600, 450, 150, 0, 0)
                                        "Rock" -> listOf(450, 250, -150, 250, 500)
                                        "Pop" -> listOf(-100, 250, 450, 200, -100)
                                        "Classical" -> listOf(300, 150, -100, 150, 350)
                                        "Dance" -> listOf(500, 250, 0, 250, 500)
                                        else -> listOf(0, 0, 0, 0, 0)
                                    }
                                    for (band in 0 until eq.numberOfBands.toInt()) {
                                        val level = (values[band.coerceAtMost(values.lastIndex)] * 10).toShort()
                                        eq.setBandLevel(band.toShort(), level.coerceIn(range[0], range[1]))
                                    }
                                    eq.enabled = true
                                }
                            }) { Text(preset) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { loopStart = player.currentPosition; loopEnd = -1L }) { Text("Set A") }
                    TextButton(onClick = { if (loopStart >= 0L) loopEnd = player.currentPosition }) { Text("Set B") }
                    TextButton(onClick = { loopStart = -1L; loopEnd = -1L }) { Text("Clear A–B") }
                }
                Text(if (loopEnd > loopStart && loopStart >= 0L) "A–B repeat active" else "Double-tap left/right to seek 10 seconds. Swipe vertically on left for brightness and right for volume.", color = Muted, fontSize = 11.sp)
            }
        }
        if (controlsVisible) {
            Row(Modifier.fillMaxWidth().background(Color(0xF21B1B1F)).padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                PlayerControlIcon(Icons.Default.SkipPrevious, "Previous", onClick = { controlsTouchKey++; onPrevious() })
                PlayerControlIcon(Icons.Default.Replay10, "Back 10 seconds", onClick = { controlsTouchKey++; onSeek(-10_000L) })
                Box(Modifier.size(58.dp).background(Red, RoundedCornerShape(22.dp)).clickable {
                    controlsTouchKey++
                    if (isPlaying) player.pause() else player.play()
                }, contentAlignment = Alignment.Center) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play pause", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                PlayerControlIcon(Icons.Default.Forward10, "Forward 10 seconds", onClick = { controlsTouchKey++; onSeek(10_000L) })
                PlayerControlIcon(Icons.Default.SkipNext, "Next", onClick = { controlsTouchKey++; onNext() })
            }
        }
    }
}


@Composable
private fun PlayerControlIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).background(Color(0xFF34343A), RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(25.dp))
    }
}

private fun videoPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

private fun durationText(ms: Long): String {
    val s = ms / 1000
    return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}
private fun sizeText(bytes: Long): String = if (bytes > 1024L * 1024L) String.format(Locale.ROOT, "%.1f MB", bytes / 1048576f) else "${bytes / 1024} KB"