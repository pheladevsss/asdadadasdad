package com.oeemre.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject

data class Song(
    val id: Long, val uri: Uri, val title: String, val artist: String,
    val album: String, val albumId: Long, val duration: Long, val added: Long
)

/** Kullanıcının uygulama içinde yaptığı düzenlemeler (dosyaya dokunulmaz). */
data class Custom(val title: String?, val artist: String?, val cover: String?)

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("overrides", Context.MODE_PRIVATE)

    fun get(id: Long): Custom? {
        val s = sp.getString(id.toString(), null) ?: return null
        val j = JSONObject(s)
        return Custom(
            j.optString("t").ifEmpty { null },
            j.optString("a").ifEmpty { null },
            j.optString("c").ifEmpty { null }
        )
    }

    fun put(id: Long, o: Custom) {
        if (o.title == null && o.artist == null && o.cover == null) { remove(id); return }
        val j = JSONObject().put("t", o.title ?: "").put("a", o.artist ?: "").put("c", o.cover ?: "")
        sp.edit().putString(id.toString(), j.toString()).apply()
    }

    fun remove(id: Long) { sp.edit().remove(id.toString()).apply() }
}

data class Playlist(val id: String, val name: String, val songs: List<Long>)

class PlaylistStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("playlists", Context.MODE_PRIVATE)

    fun load(): List<Playlist> {
        val arr = JSONArray(sp.getString("all", "[]"))
        val l = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ids = o.getJSONArray("s")
            Playlist(o.getString("id"), o.getString("n"), (0 until ids.length()).map { ids.getLong(it) })
        }.toMutableList()
        if (l.none { it.id == "fav" }) l.add(0, Playlist("fav", "Favoriler", emptyList()))
        return l
    }

    fun save(l: List<Playlist>) {
        val arr = JSONArray()
        l.forEach { p ->
            val ids = JSONArray()
            p.songs.forEach { ids.put(it) }
            arr.put(JSONObject().put("id", p.id).put("n", p.name).put("s", ids))
        }
        sp.edit().putString("all", arr.toString()).apply()
    }
}

fun loadSongs(ctx: Context): List<Song> {
    val out = mutableListOf<Song>()
    val coll = if (Build.VERSION.SDK_INT >= 29)
        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val proj = arrayOf(
        MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATE_ADDED
    )
    val sel = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 30000"
    ctx.contentResolver.query(coll, proj, sel, null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { c ->
        val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val iT = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val iA = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val iAl = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val iAlId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
        val iD = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val iAdd = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        while (c.moveToNext()) {
            val id = c.getLong(iId)
            val artist = c.getString(iA)?.takeIf { it != "<unknown>" } ?: "Bilinmeyen sanatçı"
            out += Song(
                id, ContentUris.withAppendedId(coll, id),
                c.getString(iT) ?: "Bilinmeyen", artist,
                c.getString(iAl) ?: "", c.getLong(iAlId), c.getLong(iD), c.getLong(iAdd)
            )
        }
    }
    return out
}
