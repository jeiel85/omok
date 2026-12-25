package com.jeiel85.omok.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.jeiel85.omok.core.*
import kotlin.random.Random

/** The screens as pictures, for looking at them without a device: `android preview render` draws each of these. Nothing sounds and nothing moves by itself in any of them. */
@Composable
private fun Screen(game: String = "", tally: String = "", open: String = "", chose: Int = -1, ended: Boolean = false, looking: Boolean = false) {
    val sound = remember { object : Sounds { override fun stone(mine: Boolean) {}; override fun back() {}; override fun end(won: Boolean, lost: Boolean) {} } }
    MaterialTheme(lightColorScheme(primary = INK, onPrimary = CREAM, surface = PANEL, onSurface = INK)) {
        Table(remember { Tally(tally) }, sound, true, {}, {}, start = game, open = open, chose = chose, ended = ended, looking = looking, frozen = true)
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
@Preview(widthDp = 411, heightDp = 914) @Composable fun Level() = Screen(game(NORMAL, NORMAL, 12, 3), tally = "1;3;0;0;3;4;1;0;2;0", open = "level")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Anew() = Screen(game(NORMAL, NORMAL, 12, 3), open = "new")
@Preview(widthDp = 411, heightDp = 914) @Composable fun Rules() = Screen(open = "rules")
@Preview(widthDp = 914, heightDp = 411) @Composable fun Wide() = Screen(game(HARD, NORMAL, 30, 9), tally = "1;2;0;0;3;4;0;0;1;0")
@Preview(widthDp = 320, heightDp = 480) @Composable fun Small() = game(NORMAL, HARD, 16, 4).let { Screen(it, chose = free(it)) }
