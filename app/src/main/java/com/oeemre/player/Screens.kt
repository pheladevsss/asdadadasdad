@file:OptIn(ExperimentalMaterial3Api::class)

package com.oeemre.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

sealed interface Detail {
    data class Album(val id: Long) : Detail
    data class Artist(val name: String) : Detail
    data class Pl(val id: String) : Detail
}

@Composable
fun AppShell(vm: PlayerVm) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Song?>(null) }
    var addTo by remember { mutableStateOf<Song?>(null) }

    BackHandler(enabled = showPlayer) { showPlayer = false }
    BackHandler(enabled = !showPlayer && detail != null) { detail = null }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    if (vm.current != null) MiniPlayer(vm) { showPlayer = true }
                    NavigationBar {
                        listOf(
                            "Şarkılar" to Icons.Default.MusicNote,
                            "Albümler" to Icons.Default.Album,
                            "Sanatçılar" to Icons.Default.Person,
                            "Listeler" to Icons.Default.LibraryMusic
                        ).forEachIndexed { i, (label, icon) ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i; detail = null },
                                icon = { Icon(icon, label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val d = detail
                if (d != null) {
                    DetailScreen(vm, d, onBack = { detail = null }, onEdit = { editing = it }, onAdd = { addTo = it })
                } else when (tab) {
                    0 -> SongsTab(vm, onEdit = { editing = it }, onAdd = { addTo = it }, onSettings = { showSettings = true })
                    1 -> AlbumsTab(vm) { detail = Detail.Album(it) }
                    2 -> ArtistsTab(vm) { detail = Detail.Artist(it) }
                    else -> PlaylistsTab(vm) { detail = Detail.Pl(it) }
                }
            }
        }
        AnimatedVisibility(
            visible = showPlayer,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) { PlayerScreen(vm, onClose = { showPlayer = false }) }
    }

    if (showSettings) SettingsSheet(vm) { showSettings = false }
    editing?.let { EditDialog(vm, it) { editing = null } }
    addTo?.let { AddToPlaylistDialog(vm, it) { addTo = null } }
}

@Composable
fun SongsTab(vm: PlayerVm, onEdit: (Song) -> Unit, onAdd: (Song) -> Unit, onSettings: () -> Unit) {
    var sortMenu by remember { mutableStateOf(false) }
    val list = vm.shown
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = vm.query, onValueChange = { vm.query = it },
                modifier = Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Şarkı, sanatçı veya albüm ara") },
                leadingIcon = { Icon(Icons.Default.Search, null) }
            )
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.Sort, "Sırala") }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    listOf("A → Z", "Z → A", "Yeni eklenen", "Sanatçı").forEachIndexed { i, n ->
                        DropdownMenuItem(
                            text = { Text(n, fontWeight = if (vm.sort == i) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { vm.setSort(i); sortMenu = false }
                        )
                    }
                }
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Ayarlar") }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { vm.playList(list, 0) }) {
                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Çal")
            }
            FilledTonalButton(onClick = { vm.shuffleAll(list) }) {
                Icon(Icons.Default.Shuffle, null); Spacer(Modifier.width(4.dp)); Text("Karıştır")
            }
            Spacer(Modifier.weight(1f))
            Text("${list.size} şarkı", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (vm.songs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Şarkı bulunamadı.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { s ->
                    SongRow(vm, s, onPlay = { vm.playList(list, list.indexOf(s)) }, onEdit = { onEdit(s) }, onAdd = { onAdd(s) })
                }
            }
        }
    }
}

@Composable
fun AlbumsTab(vm: PlayerVm, onOpen: (Long) -> Unit) {
    val groups = remember(vm.songs, vm.overrides) {
        vm.songs.groupBy { it.albumId }.values.sortedBy { it.first().album.lowercase() }
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Albümler", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 16.dp, bottom = 8.dp)
        )
        LazyVerticalGrid(
            GridCells.Fixed(2), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(groups, key = { it.first().albumId }) { g ->
                val s = g.first()
                Column(Modifier.clickable { onOpen(s.albumId) }) {
                    CoverBox(vm.groupCover(g), Modifier.fillMaxWidth().aspectRatio(1f), 22.dp)
                    Text(
                        s.album.ifBlank { "Bilinmeyen albüm" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        vm.artist(s), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ArtistsTab(vm: PlayerVm, onOpen: (String) -> Unit) {
    val groups = remember(vm.songs, vm.overrides) {
        vm.songs.groupBy { vm.artist(it) }.entries.sortedBy { it.key.lowercase() }
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Sanatçılar", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 16.dp, bottom = 8.dp)
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(groups, key = { it.key }) { e ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(e.key) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Cover(vm.groupCover(e.value), 56.dp, 28.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(e.key, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.value.size} şarkı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsTab(vm: PlayerVm, onOpen: (String) -> Unit) {
    var creating by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Çalma listeleri", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            FilledTonalIconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Yeni liste") }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(vm.playlists, key = { it.id }) { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(p.id) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) { Icon(if (p.id == "fav") Icons.Default.Favorite else Icons.Default.LibraryMusic, null, tint = MaterialTheme.colorScheme.primary) }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text("${p.songs.size} şarkı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (creating) NameDialog("Yeni çalma listesi", onDone = { vm.createPlaylist(it) }, onClose = { creating = false })
}

@Composable
fun DetailScreen(vm: PlayerVm, d: Detail, onBack: () -> Unit, onEdit: (Song) -> Unit, onAdd: (Song) -> Unit) {
    var confirmDel by remember { mutableStateOf(false) }
    val title: String
    val list: List<Song>
    var plId: String? = null
    when (d) {
        is Detail.Album -> {
            list = vm.songs.filter { it.albumId == d.id }.sortedBy { vm.title(it).lowercase() }
            title = list.firstOrNull()?.album?.ifBlank { null } ?: "Albüm"
        }
        is Detail.Artist -> {
            list = vm.songs.filter { vm.artist(it) == d.name }.sortedBy { vm.title(it).lowercase() }
            title = d.name
        }
        is Detail.Pl -> {
            list = vm.playlistSongs(d.id)
            title = vm.playlists.firstOrNull { it.id == d.id }?.name ?: ""
            plId = d.id
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri") }
            Spacer(Modifier.weight(1f))
            if (plId != null && plId != "fav") {
                IconButton(onClick = { confirmDel = true }) { Icon(Icons.Default.Delete, "Listeyi sil") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(if (list.isNotEmpty()) vm.groupCover(list) else null, 120.dp, 26.dp)
            Column(Modifier.padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${list.size} şarkı", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.playList(list, 0) }, enabled = list.isNotEmpty()) { Icon(Icons.Default.PlayArrow, "Çal") }
                    FilledTonalButton(onClick = { vm.shuffleAll(list) }, enabled = list.isNotEmpty()) { Icon(Icons.Default.Shuffle, "Karıştır") }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { s ->
                val pid = plId
                SongRow(
                    vm, s,
                    onPlay = { vm.playList(list, list.indexOf(s)) },
                    onEdit = { onEdit(s) }, onAdd = { onAdd(s) },
                    extra = if (pid != null) ("Listeden çıkar" to { vm.removeFromPlaylist(pid, s.id) }) else null
                )
            }
        }
    }
    if (confirmDel) {
        AlertDialog(
            onDismissRequest = { confirmDel = false },
            title = { Text("Liste silinsin mi?") },
            text = { Text("\"$title\" listesi silinecek. Şarkı dosyaları silinmez.") },
            confirmButton = {
                TextButton(onClick = { plId?.let { vm.deletePlaylist(it) }; confirmDel = false; onBack() }) { Text("Sil") }
            },
            dismissButton = { TextButton(onClick = { confirmDel = false }) { Text("İptal") } }
        )
    }
}
