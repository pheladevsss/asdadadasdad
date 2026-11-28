@file:OptIn(ExperimentalMaterial3Api::class)

package com.oeemre.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun fmt(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun CoverBox(model: Any?, modifier: Modifier, corner: Dp = 12.dp) {
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.MusicNote, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxSize(0.4f)
        )
        AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
fun Cover(model: Any?, size: Dp, corner: Dp = 12.dp) = CoverBox(model, Modifier.size(size), corner)

/** Albüm kapağından baskın renk çıkarır (oynatıcı arka planı için). */
@Composable
fun rememberArtColor(model: Any?, fallback: Color): Color {
    val ctx = LocalContext.current
    var color by remember(model) { mutableStateOf(fallback) }
    LaunchedEffect(model) {
        if (model == null) return@LaunchedEffect
        val req = ImageRequest.Builder(ctx).data(model).allowHardware(false).size(128).build()
        val res = ctx.imageLoader.execute(req)
        val bmp = (res as? SuccessResult)?.drawable?.toBitmap()
        if (bmp != null) {
            val p = withContext(Dispatchers.Default) { Palette.from(bmp).generate() }
            val rgb = p.getDarkVibrantColor(p.getDarkMutedColor(p.getMutedColor(0)))
            if (rgb != 0) color = Color(rgb)
        }
    }
    return color
}

@Composable
fun SongRow(
    vm: PlayerVm, s: Song, onPlay: () -> Unit, onEdit: () -> Unit, onAdd: () -> Unit,
    extra: Pair<String, () -> Unit>? = null
) {
    val active = vm.current?.mediaId == s.id.toString()
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(vm.coverUri(s), 54.dp, 14.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                vm.title(s), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                vm.artist(s), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menü") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(if (vm.isFav(s.id)) "Favorilerden çıkar" else "Favorilere ekle") },
                    onClick = { menu = false; vm.toggleFav(s.id) }
                )
                DropdownMenuItem(text = { Text("Sıradaki olarak çal") }, onClick = { menu = false; vm.playNext(s) })
                DropdownMenuItem(text = { Text("Çalma listesine ekle") }, onClick = { menu = false; onAdd() })
                DropdownMenuItem(text = { Text("Kapak / sanatçı düzenle") }, onClick = { menu = false; onEdit() })
                extra?.let { (label, act) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; act() })
                }
            }
        }
    }
}

@Composable
fun MiniPlayer(vm: PlayerVm, onOpen: () -> Unit) {
    val md = vm.current?.mediaMetadata
    Surface(
        tonalElevation = 6.dp, shadowElevation = 4.dp,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clickable(onClick = onOpen)
    ) {
        Column {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(md?.artworkUri, 46.dp, 12.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(md?.title?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                    Text(md?.artist?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.prev() }) { Icon(Icons.Default.SkipPrevious, "Önceki") }
                IconButton(onClick = { vm.toggle() }) {
                    Icon(if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Oynat/Duraklat", Modifier.size(30.dp))
                }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Default.SkipNext, "Sonraki") }
            }
            LinearProgressIndicator(
                progress = { (vm.position.toFloat() / maxOf(1f, vm.duration.toFloat())).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
        }
    }
}

@Composable
fun NameDialog(title: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, singleLine = true, label = { Text("Liste adı") }) },
        confirmButton = { TextButton(onClick = { onDone(t); onClose() }) { Text("Oluştur") } },
        dismissButton = { TextButton(onClick = onClose) { Text("İptal") } }
    )
}

@Composable
fun AddToPlaylistDialog(vm: PlayerVm, s: Song, onClose: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog("Yeni çalma listesi", onDone = { vm.createPlaylist(it, s.id) }, onClose = onClose)
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Çalma listesine ekle") },
        text = {
            Column {
                vm.playlists.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { vm.addToPlaylist(p.id, s.id); onClose() }.padding(vertical = 12.dp)) {
                        Text(p.name, Modifier.weight(1f))
                        Text("${p.songs.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { creating = true }) { Text("Yeni liste") } },
        dismissButton = { TextButton(onClick = onClose) { Text("İptal") } }
    )
}

@Composable
fun EditDialog(vm: PlayerVm, s: Song, onClose: () -> Unit) {
    var title by remember { mutableStateOf(vm.title(s)) }
    var artist by remember { mutableStateOf(vm.artist(s)) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var album by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) cover = it }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).clickable { pick.launch("image/*") }) {
                    Cover(cover ?: vm.coverUri(s), 160.dp, 24.dp)
                }
                TextButton(onClick = { pick.launch("image/*") }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Kapak resmi seç") }
                OutlinedTextField(title, { title = it }, label = { Text("Şarkı adı") }, singleLine = true)
                OutlinedTextField(artist, { artist = it }, label = { Text("Sanatçı") }, singleLine = true)
                Row(Modifier.clickable { album = !album }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(album, { album = it })
                    Text("Sanatçı ve kapağı aynı albümdeki tüm şarkılara uygula", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.saveEdit(s, title, artist, cover, album); onClose() }) { Text("Kaydet") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.resetEdit(s); onClose() }) { Text("Sıfırla") }
                TextButton(onClick = onClose) { Text("İptal") }
            }
        }
    )
}

@Composable
fun SettingsSheet(vm: PlayerVm, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ayarlar", style = MaterialTheme.typography.titleLarge)
            Text("Tema", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Sistem", "Açık", "Koyu", "AMOLED").forEachIndexed { i, n ->
                    FilterChip(selected = vm.themeMode == i, onClick = { vm.setTheme(i) }, label = { Text(n) })
                }
            }
            Text("Vurgu rengi (ilk seçenek: dinamik / duvar kağıdı)", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ACCENTS.forEachIndexed { i, c ->
                    val sel = vm.accent == i
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(c ?: MaterialTheme.colorScheme.primary)
                            .border(if (sel) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(0.dp, Color.Transparent), CircleShape)
                            .clickable { vm.setAccent(i) },
                        contentAlignment = Alignment.Center
                    ) { if (c == null) Text("A", color = MaterialTheme.colorScheme.onPrimary) }
                }
            }
            Text("OE Emre Player v1.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
        }
    }
}
