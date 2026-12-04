package com.mymusic.player

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

private val Background = Color(0xFF101010)
private val Panel = Color(0xFF242424)
private val Green = Color(0xFF1ED760)
private val Secondary = Color(0xFFB3B3B3)

private data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val uri: android.net.Uri
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 16, 16)
        window.navigationBarColor = android.graphics.Color.rgb(8, 8, 8)
        setContent { MyMusicApp() }
    }
}

@Composable
private fun MyMusicApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    var currentSong by remember { mutableStateOf<Song?>(null) }
    var playing by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var search by remember { mutableStateOf("") }
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED)
    }

    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }

    fun refreshSongs() {
        val result = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )
        val filter = MediaStore.Audio.Media.IS_MUSIC + " != 0"
        context.contentResolver.query(collection, columns, filter, null, MediaStore.Audio.Media.TITLE + " ASC")?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                result.add(
                    Song(
                        id,
                        cursor.getString(titleIndex) ?: "Unknown title",
                        cursor.getString(artistIndex)?.takeUnless { it == "<unknown>" } ?: "Unknown artist",
                        cursor.getString(albumIndex) ?: "Unknown album",
                        cursor.getLong(durationIndex),
                        ContentUris.withAppendedId(collection, id)
                    )
                )
            }
        }
        songs = result
    }

    fun startSong(song: Song) {
        val startIndex = songs.indexOf(song).coerceAtLeast(0)
        player.setMediaItems(songs.map { MediaItem.fromUri(it.uri) }, startIndex, 0L)
        player.prepare()
        player.play()
        currentSong = song
        playing = true
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                if (index >= 0 && index < songs.size) currentSong = songs[index]
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) refreshSongs()
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Background,
        surface = Panel,
        primary = Green,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Column(Modifier.fillMaxSize().background(Background)) {
            when (tab) {
                1 -> SearchPage(
                    search = search,
                    onSearch = { search = it },
                    songs = songs.filter {
                        it.title.contains(search, true) || it.artist.contains(search, true) || it.album.contains(search, true)
                    },
                    onPlay = { startSong(it) }
                )
                2 -> LibraryPage(
                    songs = songs,
                    hasPermission = hasPermission,
                    onPermission = { permissionRequest.launch(audioPermission()) },
                    onRefresh = { refreshSongs() },
                    onPlay = { startSong(it) }
                )
                else -> HomePage(
                    songs = songs,
                    hasPermission = hasPermission,
                    onPermission = { permissionRequest.launch(audioPermission()) },
                    onPlay = { startSong(it) },
                    onLibrary = { tab = 2 }
                )
            }

            if (currentSong != null) {
                MiniPlayer(
                    song = currentSong!!,
                    playing = playing,
                    onToggle = { if (player.isPlaying) player.pause() else player.play() },
                    onPrevious = { player.seekToPreviousMediaItem() },
                    onNext = { player.seekToNextMediaItem() }
                )
            }

            NavigationBar(containerColor = Color(0xFF080808)) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Home, "Home") },
                    label = { Text("Home") },
                    colors = navColors()
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Search, "Search") },
                    label = { Text("Search") },
                    colors = navColors()
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.LibraryMusic, "Your Library") },
                    label = { Text("Your Library") },
                    colors = navColors()
                )
            }
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = Green,
    selectedTextColor = Color.White,
    unselectedIconColor = Secondary,
    unselectedTextColor = Secondary,
    indicatorColor = Color(0xFF292929)
)

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
private fun HomePage(
    songs: List<Song>,
    hasPermission: Boolean,
    onPermission: () -> Unit,
    onPlay: (Song) -> Unit,
    onLibrary: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.GraphicEq, null, tint = Background)
            }
            Text("  MyPlayer", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onLibrary) { Icon(Icons.Default.LibraryMusic, "Library") }
        }

        Column(Modifier.weight(1f).padding(horizontal = 18.dp)) {
            Text("Your Music. Your World.", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Listen to music saved on your device.", color = Secondary, fontSize = 13.sp)
            Spacer(Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = true, onClick = {}, label = { Text("All") })
                FilterChip(selected = false, onClick = onLibrary, label = { Text("Songs") })
                FilterChip(selected = false, onClick = onLibrary, label = { Text("Albums") })
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF235A3C), Color(0xFF183326))))
                    .clickable(onClick = onLibrary).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LibraryMusic, null, tint = Green, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Your local library", fontWeight = FontWeight.Bold)
                    Text(songs.size.toString() + " songs on this device", color = Color(0xFFD1E8D8), fontSize = 12.sp)
                }
                Icon(Icons.Default.ChevronRight, null)
            }

            Spacer(Modifier.height(22.dp))
            Text("Your music", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))

            if (hasPermission && songs.isNotEmpty()) {
                Text("Albums", color = Secondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                val albums = songs.groupBy { it.album }.entries.toList()
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
                    items(albums, key = { it.key }) { album ->
                        Column(Modifier.width(132.dp).clip(RoundedCornerShape(14.dp)).background(Panel)
                            .clickable { album.value.firstOrNull()?.let(onPlay) }.padding(10.dp)) {
                            Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF176B43), Color(0xFF263B31)))), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Album, null, tint = Green, modifier = Modifier.size(42.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(album.key, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("${album.value.size} tracks", color = Secondary, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (!hasPermission) {
                EmptyState("Find music on your phone", "Allow audio access to scan your local songs.", "Allow access", onPermission)
            } else if (songs.isEmpty()) {
                EmptyState("No songs found", "Add audio files to your phone, then refresh the library.", "Open library", onLibrary)
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(songs.take(40), key = { it.id }) { song ->
                        SongRow(song, onClick = { onPlay(song) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPage(search: String, onSearch: (String) -> Unit, songs: List<Song>, onPlay: (Song) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 20.dp)) {
        Text("Search", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = search,
            onValueChange = onSearch,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Songs, artists, albums") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Green,
                unfocusedBorderColor = Color.DarkGray,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            )
        )
        Spacer(Modifier.height(16.dp))
        if (search.isBlank()) {
            Text("Search your downloaded music", color = Secondary)
        } else if (songs.isEmpty()) {
            Text("No matching songs", color = Secondary)
        } else {
            LazyColumn {
                items(songs, key = { it.id }) { song -> SongRow(song, onClick = { onPlay(song) }) }
            }
        }
    }
}

@Composable
private fun LibraryPage(
    songs: List<Song>,
    hasPermission: Boolean,
    onPermission: () -> Unit,
    onRefresh: () -> Unit,
    onPlay: (Song) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your Library", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(songs.size.toString() + " local songs", color = Secondary)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Refresh") }
        }
        Spacer(Modifier.height(14.dp))
        if (!hasPermission) {
            EmptyState("Audio access needed", "Grant permission to show music stored on this device.", "Allow access", onPermission)
        } else if (songs.isEmpty()) {
            EmptyState("Your library is empty", "No local audio files were found.", "Refresh", onRefresh)
        } else {
            LazyColumn {
                items(songs, key = { it.id }) { song -> SongRow(song, onClick = { onPlay(song) }) }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.MusicOff, null, tint = Secondary, modifier = Modifier.size(46.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Spacer(Modifier.height(5.dp))
        Text(message, color = Secondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Background)) {
            Text(action, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SongRow(song: Song, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(49.dp).clip(RoundedCornerShape(7.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF245A40), Color(0xFF343434)))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.MusicNote, null, tint = Green) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Secondary, fontSize = 12.sp)
        }
        Text(formatDuration(song.duration), color = Secondary, fontSize = 11.sp)
        Spacer(Modifier.width(5.dp))
        Icon(Icons.Default.MoreVert, null, tint = Secondary)
    }
}

@Composable
private fun MiniPlayer(
    song: Song,
    playing: Boolean,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(9.dp)).background(Color(0xFF303030))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF235A3C)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Album, null, tint = Green)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, color = Secondary)
        }
        IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, "Previous") }
        IconButton(onClick = onToggle) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", tint = Green) }
        IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Next") }
    }
}

private fun formatDuration(duration: Long): String {
    val seconds = duration / 1000
    return String.format("%d:%02d", seconds / 60, seconds % 60)
}
