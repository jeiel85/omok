package com.jeiel85.omok.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.jeiel85.omok.core.Board
import com.jeiel85.omok.core.LEVELS
import com.jeiel85.omok.core.Tally
import com.jeiel85.omok.shop.Ads
import com.jeiel85.omok.shop.Shop

/** The screens of the game: the studio's mark, the title with its menu, and the table. */
enum class Screen { Logo, Title, Play }

/** A little shake in the hand: a tick (a stone was put), a good one (won, or drawn), a bad one (lost). */
enum class Shake { Tick, Good, Bad }
private fun View.shake(s: Shake) = performHapticFeedback(when (s) {
    Shake.Tick -> HapticFeedbackConstants.CLOCK_TICK
    Shake.Good -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    Shake.Bad -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
})

/** What was won, lost and drawn at a level, as a screen shows it: plain numbers, so that a screen is drawn again when they change (the tally itself is not something Compose watches). */
data class Score(val won: Int, val lost: Int, val drawn: Int) {
    val games get() = won + lost + drawn
    override fun toString() = "${won}승 ${lost}패" + if (drawn > 0) " ${drawn}무" else ""
}
fun Tally.scores() = LEVELS.indices.map { Score(won[it], lost[it], drawn[it]) }

/** What the player set: sound, the shakes in the hand, and whether one touch puts a stone. `keep` writes a setting down under its name. */
class Taste(sound: Boolean, feel: Boolean, once: Boolean, private val keep: (String, Boolean) -> Unit) {
    var sound by mutableStateOf(sound); private set
    var feel by mutableStateOf(feel); private set
    var once by mutableStateOf(once); private set
    fun sound(on: Boolean) { sound = on; keep("sound", on) }
    fun feel(on: Boolean) { feel = on; keep("feel", on) }
    fun once(on: Boolean) { once = on; keep("once", on) }
}

/**
 * The whole game: which screen is up, and what goes from one to the next. Opened, it shows the studio's mark, then the title; 게임 시작 asks for the level and goes to the table;
 * a game that is not over is written down as it is played, so the title can go on with it, also after the game was closed.
 * `saved` is the game as it was written down ("level|moves"), `save` writes it (and the tally) down. `first` and `page` are the screen, and the page of the title ("level", "how", "settings", "credits"), to begin on.
 * `bars` is told whether the marks of the system's bars must be dark. `tell`, if given, is told which screen is up: "screen title -", "screen title settings", "screen play -".
 */
@Composable
fun App(tally: Tally, saved: String, sound: Sounds, taste: Taste, shop: Shop, ads: Ads, save: (String) -> Unit, buy: () -> Unit, version: String, first: Screen = Screen.Logo, page: String = "",
        frozen: Boolean = false, bars: (Boolean) -> Unit = {}, tell: ((String) -> Unit)? = null) {
    var screen by rememberSaveable { mutableStateOf(first) }
    var open by rememberSaveable { mutableStateOf(page) }
    var game by remember { mutableStateOf(saved) }
    // (Counted up whenever the tally may have changed.)
    var beat by remember { mutableIntStateOf(0) }
    val view = LocalView.current
    val feel = remember(view) { { s: Shake -> if (taste.feel) view.shake(s) } }
    fun keep(now: String) { game = now; save(now); beat++ }

    LaunchedEffect(screen, open) { bars(screen == Screen.Title && open == ""); tell?.invoke("screen ${screen.name.lowercase()} ${if (screen == Screen.Title && open != "") open else "-"}") }

    AnimatedContent(screen, Modifier.fillMaxSize(), transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) }, label = "screen") { s ->
        when (s) {
            Screen.Logo -> Logo({ screen = Screen.Title }, frozen)
            Screen.Title -> Box(Modifier.fillMaxSize()) {
                val scores = beat.let { tally.scores() }
                val level = game.substringBefore('|', "").toIntOrNull()?.takeIf { it in LEVELS.indices } ?: -1
                val going = remember(game) { Board(game.substringAfter('|', "")).let { level >= 0 && it.moves.isNotEmpty() && !it.over } }
                // (Under an open page the title is not there for a screen reader: only the page is read and touched.)
                Box(if (open != "") Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) {
                    Title(if (going) level else -1, sound, ads, frozen, start = { open = "level" }, resume = { screen = Screen.Play }, show = { open = it })
                }
                // (The page that is going away is still drawn while it slides out.)
                var last by remember { mutableStateOf(open) }
                if (open != "") last = open
                BackHandler(open != "") { open = "" }
                AnimatedVisibility(open != "", enter = slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(200)), exit = slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(160))) {
                    when (last) {
                        "level" -> Levels(scores, going, pick = { tell?.invoke("new $it"); keep("$it|"); open = ""; screen = Screen.Play }) { open = "" }
                        "how" -> How { open = "" }
                        "settings" -> Settings(taste, shop, scores, version, buy, wipe = { tally.wipe(); keep(game) }) { open = "" }
                        else -> Credits(version) { open = "" }
                    }
                }
            }
            Screen.Play -> Table(
                tally, sound, taste.sound, setSound = { taste.sound(!taste.sound) }, save = { keep(it) }, start = game, once = taste.once, ads = ads, feel = feel,
                leave = { screen = Screen.Title }, frozen = frozen, tell = tell,
            )
        }
    }
}
