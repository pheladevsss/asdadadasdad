package com.oeemre.player

import android.app.Application
import android.content.ComponentName
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class PlayerVm(private val app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val plStore = PlaylistStore(app)
    private val prefs = app.getSharedPreferences("prefs", 0)
    private var controller: MediaController? = null

    var songs by mutableStateOf(emptyList<Song>()); private set
    var overrides by mutableStateOf(emptyMap<Long, Custom>()); private set
    var playlists by mutableStateOf(plStore.load()); private set
    var query by mutableStateOf("")

    var current by mutableStateOf<MediaItem?>(null); private set
    var playing by mutableStateOf(false); private set
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    var speed by mutableFloatStateOf(1f); private set
    var sleepLeft by mutableLongStateOf(0L); private set

    private var volumeState by mutableFloatStateOf(prefs.getFloat("vol", 1f))
    val volume: Float get() = volumeState
    var themeMode by mutableIntStateOf(prefs.getInt("theme", 0)); private set
    private var accentState by mutableIntStateOf(prefs.getInt("accent", 0))
    val accent: Int get() = accentState
    private var sortState by mutableIntStateOf(prefs.getInt("sort", 0))
    val sort: Int get() = sortState

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
    }

    init {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        f.addListener({
            val c = f.get()
            controller = c
            c.volume = volume
            c.addListener(listener)
            sync(c)
        }, ContextCompat.getMainExecutor(app))
        viewModelScope.launch {
            while (true) {
                delay(500)
                controller?.let {
                    if (it.isPlaying) position = it.currentPosition
                    duration = it.duration.coerceAtLeast(0L)
                }
                val end = PlaybackService.instance?.sleepEnd ?: 0L
                sleepLeft = if (end > 0L) maxOf(0L, end - SystemClock.elapsedRealtime()) else 0L
            }
        }
    }

    private fun sync(p: Player) {
        current = p.currentMediaItem
        playing = p.isPlaying
        position = p.currentPosition
        duration = p.duration.coerceAtLeast(0L)
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
        speed = p.playbackParameters.speed
    }

    fun load() {
        viewModelScope.launch(Dispatchers.IO) {
            val l = loadSongs(app)
            val ov = l.mapNotNull { s -> store.get(s.id)?.let { s.id to it } }.toMap()
            withContext(Dispatchers.Main) { songs = l; overrides = ov }
        }
    }

    // ---- görünen bilgiler ----
    fun title(s: Song) = overrides[s.id]?.title ?: s.title
    fun artist(s: Song) = overrides[s.id]?.artist ?: s.artist
    fun coverUri(s: Song): Uri =
        overrides[s.id]?.cover?.let { Uri.fromFile(File(it)) }
            ?: ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), s.albumId)
    fun groupCover(g: List<Song>): Uri =
        coverUri(g.firstOrNull { overrides[it.id]?.cover != null } ?: g.first())

    private fun sortedSongs(): List<Song> = when (sort) {
        1 -> songs.sortedByDescending { title(it).lowercase() }
        2 -> songs.sortedByDescending { it.added }
        3 -> songs.sortedWith(compareBy({ artist(it).lowercase() }, { title(it).lowercase() }))
        else -> songs.sortedBy { title(it).lowercase() }
    }

    val shown: List<Song>
        get() {
            val q = query.trim()
            val l = sortedSongs()
            return if (q.isEmpty()) l else l.filter {
                title(it).contains(q, true) || artist(it).contains(q, true) || it.album.contains(q, true)
            }
        }

    fun playlistSongs(id: String): List<Song> {
        val byId = songs.associateBy { it.id }
        return playlists.firstOrNull { it.id == id }?.songs?.mapNotNull { byId[it] } ?: emptyList()
    }

    private fun toItem(s: Song) = MediaItem.Builder()
        .setMediaId(s.id.toString())
        .setUri(s.uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title(s)).setArtist(artist(s)).setAlbumTitle(s.album)
                .setArtworkUri(coverUri(s)).build()
        ).build()

    // ---- oynatma ----
    fun playList(list: List<Song>, start: Int = 0, shuffleOn: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        c.shuffleModeEnabled = shuffleOn
        c.setMediaItems(list.map(::toItem), start.coerceIn(0, list.lastIndex), 0L)
        c.prepare(); c.play()
    }
    fun shuffleAll(list: List<Song>) { if (list.isNotEmpty()) playList(list, list.indices.random(), true) }
    fun playNext(s: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) playList(listOf(s))
        else c.addMediaItem(c.currentMediaItemIndex + 1, toItem(s))
    }
    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { controller?.seekToNextMediaItem() }
    fun prev() { controller?.seekToPreviousMediaItem() }
    fun seekTo(ms: Long) { controller?.seekTo(ms); position = ms }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }
    fun cycleSpeed() {
        val l = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        val i = l.indexOf(speed).let { if (it < 0) 1 else it }
        controller?.setPlaybackSpeed(l[(i + 1) % l.size])
    }
    fun setSleep(min: Int) { PlaybackService.instance?.startSleep(min) }

    /** Uygulama içi ses seviyesi: cihaz sesinden bağımsız çarpan (0..1). */
    fun setVolume(v: Float) {
        volumeState = v; controller?.volume = v
        prefs.edit().putFloat("vol", v).apply()
    }
    fun setTheme(i: Int) { themeMode = i; prefs.edit().putInt("theme", i).apply() }
    fun setAccent(i: Int) { accentState = i; prefs.edit().putInt("accent", i).apply() }
    fun setSort(i: Int) { sortState = i; prefs.edit().putInt("sort", i).apply() }

    // ---- çalma listeleri ----
    private fun savePl(l: List<Playlist>) { playlists = l; plStore.save(l) }
    fun isFav(id: Long) = playlists.firstOrNull { it.id == "fav" }?.songs?.contains(id) == true
    fun toggleFav(id: Long) { if (isFav(id)) removeFromPlaylist("fav", id) else addToPlaylist("fav", id) }
    fun createPlaylist(name: String, songId: Long? = null) {
        val n = name.trim()
        if (n.isEmpty()) return
        savePl(playlists + Playlist(System.currentTimeMillis().toString(), n, listOfNotNull(songId)))
    }
    fun deletePlaylist(id: String) { if (id != "fav") savePl(playlists.filter { it.id != id }) }
    fun addToPlaylist(pid: String, sid: Long) {
        savePl(playlists.map { if (it.id == pid && sid !in it.songs) it.copy(songs = it.songs + sid) else it })
    }
    fun removeFromPlaylist(pid: String, sid: Long) {
        savePl(playlists.map { if (it.id == pid) it.copy(songs = it.songs - sid) else it })
    }

    // ---- düzenleme ----
    fun saveEdit(s: Song, newTitle: String, newArtist: String, cover: Uri?, wholeAlbum: Boolean) {
        val targets = if (wholeAlbum && s.albumId != 0L) songs.filter { it.albumId == s.albumId } else listOf(s)
        val coverPath = cover?.let { saveCover(s, it) }
        val m = overrides.toMutableMap()
        for (t in targets) {
            val old = m[t.id]
            val t2 = if (t.id == s.id) newTitle.trim().takeIf { it.isNotEmpty() && it != t.title } else old?.title
            val a2 = newArtist.trim().takeIf { it.isNotEmpty() && it != t.artist }
            val artistFinal = if (t.id == s.id || wholeAlbum) a2 else old?.artist
            val n = Custom(t2, artistFinal, coverPath ?: old?.cover)
            store.put(t.id, n)
            if (n.title == null && n.artist == null && n.cover == null) m.remove(t.id) else m[t.id] = n
        }
        overrides = m
        refreshQueue()
    }

    fun resetEdit(s: Song) {
        store.remove(s.id)
        overrides = overrides - s.id
        refreshQueue()
    }

    private fun saveCover(s: Song, src: Uri): String? {
        val dir = File(app.filesDir, "covers").apply { mkdirs() }
        val f = File(dir, "${s.albumId}_${System.currentTimeMillis()}.jpg")
        val bmp = app.contentResolver.openInputStream(src)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val max = 1024
        val scaled = if (maxOf(bmp.width, bmp.height) > max) {
            val r = max.toFloat() / maxOf(bmp.width, bmp.height)
            Bitmap.createScaledBitmap(bmp, (bmp.width * r).toInt(), (bmp.height * r).toInt(), true)
        } else bmp
        FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return f.absolutePath
    }

    private fun refreshQueue() {
        val c = controller ?: return
        val byId = songs.associateBy { it.id.toString() }
        for (i in 0 until c.mediaItemCount) {
            val s = byId[c.getMediaItemAt(i).mediaId] ?: continue
            c.replaceMediaItem(i, toItem(s))
        }
        current = c.currentMediaItem
    }

    override fun onCleared() {
        controller?.release()
        super.onCleared()
    }
}
