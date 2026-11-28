package com.oeemre.player

import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.common.C

/** Equalizer + bas güçlendirici. Servis içinde yaşar, ayarlar kalıcıdır. */
class Fx(private val prefs: SharedPreferences) {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null

    var bands = 0; private set
    var minLvl = 0; private set
    var maxLvl = 0; private set
    var freqs: List<Int> = emptyList(); private set
    var presets: List<String> = emptyList(); private set

    fun attach(session: Int) {
        release()
        if (session == C.AUDIO_SESSION_ID_UNSET) return
        try {
            val e = Equalizer(0, session)
            eq = e
            bands = e.numberOfBands.toInt()
            minLvl = e.bandLevelRange[0].toInt()
            maxLvl = e.bandLevelRange[1].toInt()
            freqs = (0 until bands).map { e.getCenterFreq(it.toShort()) / 1000 }
            presets = (0 until e.numberOfPresets.toInt()).map { e.getPresetName(it.toShort()) }
            val saved = prefs.getString("eq_levels", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
            if (saved != null && saved.size == bands) {
                saved.forEachIndexed { i, v -> e.setBandLevel(i.toShort(), v.toShort()) }
            }
            e.enabled = prefs.getBoolean("eq_on", false)
        } catch (t: Throwable) { eq = null; bands = 0 }
        try {
            val b = BassBoost(0, session)
            bass = b
            if (b.strengthSupported) {
                b.setStrength(prefs.getInt("bass", 0).toShort())
                b.enabled = true
            }
        } catch (t: Throwable) { bass = null }
    }

    var enabled: Boolean
        get() = eq?.enabled ?: false
        set(v) { eq?.enabled = v; prefs.edit().putBoolean("eq_on", v).apply() }

    fun level(i: Int): Int = eq?.getBandLevel(i.toShort())?.toInt() ?: 0
    fun setLevel(i: Int, v: Int) { eq?.setBandLevel(i.toShort(), v.toShort()); saveLevels() }
    fun usePreset(i: Int) { eq?.usePreset(i.toShort()); saveLevels() }
    fun bassStrength(): Int = prefs.getInt("bass", 0)
    fun setBass(v: Int) {
        bass?.let { if (it.strengthSupported) it.setStrength(v.toShort()) }
        prefs.edit().putInt("bass", v).apply()
    }

    private fun saveLevels() {
        prefs.edit().putString("eq_levels", (0 until bands).joinToString(",") { level(it).toString() }).apply()
    }

    fun release() {
        eq?.release(); bass?.release()
        eq = null; bass = null
    }
}
