package com.jeiel85.omok.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.core.content.edit
import com.jeiel85.omok.core.Breaks
import com.jeiel85.omok.core.Tally
import com.jeiel85.omok.shop.NoAds
import com.jeiel85.omok.shop.PlayAds
import com.jeiel85.omok.shop.PlayShop

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    private lateinit var tally: Tally
    private lateinit var shop: PlayShop
    private val kept by lazy { getSharedPreferences("play", Context.MODE_PRIVATE) }
    private var asked = false
    /** In a build that can be debugged, what happens is also written to the log (tag "omok"), for tools/play.py: the board is a picture, and a screen-reader dump does not say where the stones are. */
    private val tell: ((String) -> Unit)? by lazy { if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { words: String -> Log.d("omok", words); Unit } else null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        tally = Tally(kept.getString("tally", "").orEmpty())
        shop = PlayShop(this, kept, tell)
        bars(false)
        // (A debug build can be opened at the table, with the game that was written down, for tools/play.py: --ez table true; without ads, so that none comes between its touches: --ez ads false;
        // or with a full-screen ad due after the very first game, to see one: --ez eager true.)
        val table = tell != null && intent.getBooleanExtra("table", false)
        val ads = if (tell != null && !intent.getBooleanExtra("ads", true)) NoAds else PlayAds(this, { shop.free }, if (tell != null && intent.getBooleanExtra("eager", false)) Breaks(1, 0) else Breaks(), tell)
        val taste = Taste(kept.getBoolean("sound", true), kept.getBoolean("feel", true), kept.getBoolean("once", false)) { name, on -> kept.edit { putBoolean(name, on) } }
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        setContent {
            sound.on = taste.sound
            MaterialTheme(lightColorScheme(primary = INK, onPrimary = CREAM, surface = PANEL, onSurface = INK)) {
                App(
                    tally, kept.getString("game", "").orEmpty(), sound, taste, shop, ads, save = { game -> kept.edit { putString("game", game); putString("tally", tally.log) } }, buy = { shop.buy(this) },
                    version = version, first = if (table) Screen.Play else Screen.Logo, bars = ::bars, tell = tell,
                )
            }
        }
    }
    /** The marks of the system's bar at the top: dark over the title's pale mat, light over everything else. (What lies at the foot is always dark.) */
    private fun bars(dark: Boolean) = enableEdgeToEdge(if (dark) SystemBarStyle.light(0, 0) else SystemBarStyle.dark(0), SystemBarStyle.dark(0))
    // (Coming back, Play is asked again what is owned: a purchase may have been made, or given back, meanwhile.)
    override fun onResume() { super.onResume(); if (asked) shop.ask(); asked = true }
    override fun onDestroy() { shop.close(); sound.release(); super.onDestroy() }
}
