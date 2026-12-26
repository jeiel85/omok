package com.jeiel85.omok.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeiel85.omok.R
import com.jeiel85.omok.core.*
import com.jeiel85.omok.shop.Ads
import com.jeiel85.omok.shop.NoAds
import com.jeiel85.omok.shop.Offer
import com.jeiel85.omok.shop.Shop
import com.jeiel85.omok.shop.Why
import kotlin.random.Random

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and nothing moves by itself in any of them. */
/** No sound: the previews are looked at only. */
private object Hush : Sounds { override fun stone(mine: Boolean) {}; override fun back() {}; override fun end(won: Boolean, lost: Boolean) {} }

@Composable
private fun Screen(game: String = "", tally: String = "", open: String = "", chose: Int = -1, ended: Boolean = false, looking: Boolean = false) {
    MaterialTheme(lightColorScheme(primary = INK, onPrimary = CREAM, surface = PANEL, onSurface = INK)) {
        Table(remember { Tally(tally) }, Hush, true, {}, {}, start = game, open = open, chose = chose, ended = ended, looking = looking, frozen = true, leave = {})
    }
}

/** A game between two levels (black's, white's), stopped after so many stones or at its end, as it is written down for the level given. */
private fun game(black: Int, white: Int, stones: Int, seed: Int, level: Int = NORMAL): String {
    val b = Board(); val rng = Random(seed)
    while (!b.over && b.moves.size < stones) b.put(think(b, if (b.turn == BLACK) black else white, rng))
    return "$level|${b.log}"
}
/** The first seed from a number on with which a game between two levels ends as wanted (BLACK or WHITE the winner). */
private fun ending(black: Int, white: Int, winner: Int, from: Int, level: Int): String {
    for (seed in from until from + 200) { val g = game(black, white, 999, seed, level); if (Board(g.substringAfter('|')).winner == winner) return g }
    return game(black, white, 999, from, level)
}
private fun free(game: String) = Board(game.substringAfter('|')).let { b -> around(b.cells).maxByOrNull { worth(b.cells, it, BLACK) } ?: -1 }

@Preview(widthDp = 411, heightDp = 914) @Composable fun First() = Screen()
@Preview(widthDp = 411, heightDp = 914) @Composable fun Middle() = game(HARD, HARD, 22, 5).let { Screen(it, tally = "1;2;0;0;3;4;0;0;1;0", chose = free(it)) }
@Preview(widthDp = 411, heightDp = 914) @Composable fun Won() = Screen(ending(HARD, EASY, BLACK, 1, EASY), tally = "1;3;0;0;3;4;0;0;1;0", ended = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Lost() = Screen(ending(EASY, HARD, WHITE, 1, HARD), tally = "1;3;0;0;3;4;0;0;2;0", ended = true, looking = true)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Paused() = Screen(game(NORMAL, NORMAL, 12, 3), tally = "1;3;0;0;3;4;1;0;2;0", open = "pause")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Anew() = Screen(game(NORMAL, NORMAL, 12, 3), open = "new")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen(open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen(game(HARD, NORMAL, 30, 9), tally = "1;2;0;0;3;4;0;0;1;0")
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = game(NORMAL, HARD, 16, 4).let { Screen(it, chose = free(it)) }

/** The screens around the table. A shop that says what it is told to, and where the ad would be a grey band (or no ads at all): neither can be had where the pictures are drawn. */
@Composable
private fun Shell(page: String = "", first: Screen = Screen.Title, tally: String = "", game: String = "", offer: Offer = Offer.Closed(Why.NotOnSale), band: Boolean = false) {
    val shop = remember { object : Shop { override val offer = offer; override fun buy(activity: android.app.Activity) {}; override fun ask() {} } }
    val ads = remember { if (!band) NoAds else object : Ads {
        override val on = true
        @Composable override fun Banner(modifier: Modifier) = Box(modifier.fillMaxWidth().height(60.dp).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Text("광고 자리", color = Color.White, fontSize = 13.sp) }
        override fun finished() {}; override fun between(then: () -> Unit) = then()
    } }
    MaterialTheme(lightColorScheme(primary = INK, onPrimary = CREAM, surface = PANEL, onSurface = INK)) {
        App(remember { Tally(tally) }, game, Hush, remember { Taste(true, true, false) { _, _ -> } }, shop, ads, {}, {}, "0.2.1", first = first, page = page, frozen = true)
    }
}
private const val PLAYED = "1;3;1;0;3;4;1;0;2;0"
@Preview(widthDp = 411, heightDp = 914) @Composable fun Mark() = Shell(first = Screen.Logo)
@Preview(widthDp = 411, heightDp = 914) @Composable fun Menu() = Shell()
@Preview(widthDp = 411, heightDp = 914) @Composable fun MenuGoing() = Shell(game = "1|84,85,98", band = true)
@Preview(widthDp = 914, heightDp = 411) @Composable fun MenuWide() = Shell(game = "1|84,85,98", band = true)
@Preview(widthDp = 320, heightDp = 480) @Composable fun MenuSmall() = Shell(game = "2|84,85,98", band = true)
@Preview(widthDp = 411, heightDp = 914, fontScale = 1.5f) @Composable fun MenuLarge() = Shell(game = "1|84,85,98")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Choose() = Shell("level", tally = PLAYED, game = "1|84,85,98")
@Preview(widthDp = 411, heightDp = 1100) @Composable fun HowTo() = Shell("how")
@Preview(widthDp = 411, heightDp = 1000) @Composable fun Setting() = Shell("settings", tally = PLAYED)
@Preview(widthDp = 411, heightDp = 1000) @Composable fun SettingSale() = Shell("settings", offer = Offer.Open("₩2,500"))
@Preview(widthDp = 411, heightDp = 914) @Composable fun Credit() = Shell("credits")

// ---------------------------------------------------------------- the pictures of the store page (tools/store.sh)

private const val PHONE = "spec:width=1080px,height=1920px,dpi=420"
private const val COVER = "spec:width=1024px,height=500px,dpi=160"
/** The wide picture at the head of the store page: the title's board, and the name beside it. */
@Preview(device = COVER) @Composable fun StoreCover() {
    Box(Modifier.fillMaxSize()) { Image(ImageBitmap.imageResource(R.drawable.title), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.62f)); Box(Modifier.align(BiasAlignment(0f, .86f))) { Name(200.dp, Hush, true) } }
}
@Preview(device = PHONE) @Composable fun Store1() = Shell()
@Preview(device = PHONE) @Composable fun Store2() = Shell("level", tally = PLAYED)
@Preview(device = PHONE) @Composable fun Store3() = Middle()
@Preview(device = PHONE) @Composable fun Store4() = Screen(ending(HARD, EASY, BLACK, 1, EASY), tally = "1;3;0;0;3;4;0;0;1;0", ended = true, looking = true)
@Preview(device = PHONE) @Composable fun Store5() = Shell("how")
