@file:OptIn(ExperimentalMaterial3Api::class)

package com.oeemre.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player

@Composable
fun PlayerScreen(vm: PlayerVm, onClose: () -> Unit) {
    val md = vm.current?.mediaMetadata
    val art = md?.artworkUri
    val bg = MaterialTheme.colorScheme.background
    val fg = MaterialTheme.colorScheme.onBackground
    val primary = MaterialTheme.colorScheme.primary
    val tint by animateColorAsState(rememberArtColor(art, primary), tween(700), label = "tint")
    val scale by animateFloatAsState(if (vm.playing) 1f else 0.9f, spring(dampingRatio = 0.6f), label = "scale")
    var showEq by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val songId = vm.current?.mediaId?.toLongOrNull()
    val fav = songId != null && vm.isFav(songId)
    val sliderColors = SliderDefaults.colors(
        thumbColor = fg, activeTrackColor = fg, inactiveTrackColor = fg.copy(alpha = 0.2f)
    )

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(bg, tint, 0.85f), bg, bg)))) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Kapat", Modifier.size(32.dp)) }
                Text("ŞİMDİ ÇALIYOR", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().padding(8.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .shadow(24.dp, RoundedCornerShape(32.dp))
            ) { CoverBox(art, Modifier.fillMaxWidth().aspectRatio(1f), 32.dp) }
            Spacer(Modifier.height(20.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(md?.title?.toString() ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(md?.artist?.toString() ?: "", style = MaterialTheme.typography.bodyLarge, color = fg.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { songId?.let { vm.toggleFav(it) } }) {
                    Icon(if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favori", tint = if (fav) primary else fg)
                }
            }

            Slider(
                value = (drag ?: vm.position.toFloat()).coerceAtMost(maxOf(1f, vm.duration.toFloat())),
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { vm.seekTo(it.toLong()) }; drag = null },
                valueRange = 0f..maxOf(1f, vm.duration.toFloat()),
                colors = sliderColors
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(fmt((drag ?: vm.position.toFloat()).toLong()), style = MaterialTheme.typography.labelMedium)
                Text(fmt(vm.duration), style = MaterialTheme.typography.labelMedium)
            }

            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Icons.Default.Shuffle, "Karıştır", tint = if (vm.shuffle) primary else fg.copy(alpha = 0.6f))
                }
                IconButton(onClick = { vm.prev() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Default.SkipPrevious, "Önceki", Modifier.size(38.dp)) }
                FilledIconButton(
                    onClick = { vm.toggle() }, modifier = Modifier.size(76.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = fg, contentColor = bg)
                ) { Icon(if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Oynat/Duraklat", Modifier.size(42.dp)) }
                IconButton(onClick = { vm.next() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Default.SkipNext, "Sonraki", Modifier.size(38.dp)) }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    Icon(
                        if (vm.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Tekrar",
                        tint = if (vm.repeat != Player.REPEAT_MODE_OFF) primary else fg.copy(alpha = 0.6f)
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.cycleSpeed() }) {
                    Icon(Icons.Default.Speed, null); Spacer(Modifier.width(4.dp)); Text("${vm.speed}x")
                }
                TextButton(onClick = { showEq = true }) {
                    Icon(Icons.Default.Equalizer, null); Spacer(Modifier.width(4.dp)); Text("Ekolayzer")
                }
                TextButton(onClick = { showSleep = true }) {
                    Icon(Icons.Default.Bedtime, null); Spacer(Modifier.width(4.dp))
                    Text(if (vm.sleepLeft > 0) fmt(vm.sleepLeft) else "Uyku")
                }
            }

            Text("Uygulama sesi (cihaz sesinden bağımsız)", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.7f), modifier = Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VolumeUp, null)
                Slider(value = vm.volume, onValueChange = { vm.setVolume(it) }, colors = sliderColors, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                Text("${(vm.volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSleep) SleepDialog(vm) { showSleep = false }
    if (showEq) EqSheet { showEq = false }
}

@Composable
fun SleepDialog(vm: PlayerVm, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Uyku zamanlayıcısı") },
        text = {
            Column {
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    TextButton(onClick = { vm.setSleep(m); onClose() }) { Text("$m dakika sonra durdur") }
                }
                if (vm.sleepLeft > 0) TextButton(onClick = { vm.setSleep(0); onClose() }) { Text("Zamanlayıcıyı kapat") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Kapat") } }
    )
}

@Composable
fun EqSheet(onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        val fx = PlaybackService.fx
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Ekolayzer", style = MaterialTheme.typography.titleLarge)
            if (fx == null || fx.bands == 0) {
                Text("Ekolayzer şu an kullanılamıyor. Önce bir şarkı çalıp tekrar dene.")
                Spacer(Modifier.height(16.dp))
                return@Column
            }
            var on by remember { mutableStateOf(fx.enabled) }
            val levels = remember { mutableStateListOf<Float>().apply { for (i in 0 until fx.bands) add(fx.level(i).toFloat()) } }
            var bass by remember { mutableFloatStateOf(fx.bassStrength().toFloat()) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Etkin", Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = { on = it; fx.enabled = it })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fx.presets.forEachIndexed { i, n ->
                    AssistChip(onClick = {
                        fx.usePreset(i); on = true; fx.enabled = true
                        for (b in 0 until fx.bands) levels[b] = fx.level(b).toFloat()
                    }, label = { Text(n) })
                }
            }
            for (i in 0 until fx.bands) {
                val hz = fx.freqs[i]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz", Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = levels[i],
                        onValueChange = { levels[i] = it; fx.setLevel(i, it.toInt()); if (!on) { on = true; fx.enabled = true } },
                        valueRange = fx.minLvl.toFloat()..fx.maxLvl.toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(levels[i] / 100).toInt()} dB", Modifier.width(48.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
                }
            }
            Text("Bas güçlendirici", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            Slider(value = bass, onValueChange = { bass = it; fx.setBass(it.toInt()) }, valueRange = 0f..1000f)
            Spacer(Modifier.height(16.dp))
        }
    }
}
