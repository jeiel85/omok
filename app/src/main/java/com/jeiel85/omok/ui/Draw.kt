package com.jeiel85.omok.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.jeiel85.omok.core.*
import kotlin.math.min
import kotlin.math.roundToInt

val TABLE = Color(0xFF2F3B33)
val WOOD = Color(0xFFE3B565)
val GRAIN = Color(0xFFD3A250)
val LINE = Color(0xFF4A3320)
val INK = Color(0xFF2A1E14)
val CREAM = Color(0xFFFFF6E0)
val PANEL = Color(0xFFFFF9EC)
val RED = Color(0xFFD8452F)
val GOLD = Color(0xFFF4C542)

/** A number between 0 and 1 that is always the same for the same two numbers. */
private fun chance(a: Int, b: Int): Float { var h = a * 374761393 + b * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65536f }

/** How the board lies in a space: a square as large as fits, in the middle; the lines stand in from its edge by a little more than half a step. */
class Lay(val size: Size) {
    val side = min(size.width, size.height)
    val left = (size.width - side) / 2
    val top = (size.height - side) / 2
    val step = side / (N - 1 + 1.5f)
    fun x(column: Int) = left + step * (.75f + column)
    fun y(row: Int) = top + step * (.75f + row)
    /** The place nearest a point, or -1 if the point is more than half a step off the lines. */
    fun place(at: Offset): Int {
        val c = ((at.x - left) / step - .75f).roundToInt(); val r = ((at.y - top) / step - .75f).roundToInt()
        return if (c in 0 until N && r in 0 until N) r * N + c else -1
    }
}

/**
 * The board with its stones. `chosen` is a place the player has pointed at and not yet played (a faint stone), or -1; `shown` is how many of the moves are drawn
 * as far as `settled` (0–1) for the last of them, so that a stone comes down rather than appears.
 */
fun DrawScope.board(b: Board, chosen: Int, settled: Float) {
    val lay = Lay(size); val s = lay.step
    // The wood, with a few lines of grain, and a darker edge.
    drawRoundRect(Color(0x55000000), Offset(lay.left + s * .1f, lay.top + s * .16f), Size(lay.side, lay.side), androidx.compose.ui.geometry.CornerRadius(s * .3f))
    drawRoundRect(WOOD, Offset(lay.left, lay.top), Size(lay.side, lay.side), androidx.compose.ui.geometry.CornerRadius(s * .3f))
    for (n in 0 until 22) { val y = lay.top + lay.side * (n + chance(n, 1)) / 22f; drawLine(GRAIN.copy(alpha = .35f + .3f * chance(n, 2)), Offset(lay.left + s * .2f, y), Offset(lay.left + lay.side - s * .2f, y + (chance(n, 3) - .5f) * s * .5f), s * (.04f + .05f * chance(n, 4))) }
    drawRoundRect(Color(0xFFB98A3E), Offset(lay.left, lay.top), Size(lay.side, lay.side), androidx.compose.ui.geometry.CornerRadius(s * .3f), style = Stroke(s * .08f))
    for (i in 0 until N) {
        drawLine(LINE, Offset(lay.x(0), lay.y(i)), Offset(lay.x(N - 1), lay.y(i)), s * (if (i == 0 || i == N - 1) .07f else .04f))
        drawLine(LINE, Offset(lay.x(i), lay.y(0)), Offset(lay.x(i), lay.y(N - 1)), s * (if (i == 0 || i == N - 1) .07f else .04f))
    }
    for ((c, r) in listOf(3 to 3, 9 to 3, 6 to 6, 3 to 9, 9 to 9)) drawCircle(LINE, s * .11f, Offset(lay.x(c), lay.y(r)))

    fun stone(place: Int, colour: Int, alpha: Float = 1f, lift: Float = 0f) {
        val at = Offset(lay.x(place % N), lay.y(place / N) - lift * s * .5f); val r = s * .46f * (1f + lift * .12f)
        drawCircle(Color(0x66000000), r, at + Offset(s * .05f, s * (.07f + lift * .3f)), alpha = alpha * (1f - lift * .5f))
        if (colour == BLACK) drawCircle(Brush.radialGradient(listOf(Color(0xFF6A6A70), Color(0xFF1B1B1F), Color(0xFF09090B)), at + Offset(-r * .35f, -r * .4f), r * 1.5f), r, at, alpha = alpha)
        else { drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFF1EDE4), Color(0xFFC9C3B6)), at + Offset(-r * .35f, -r * .4f), r * 1.6f), r, at, alpha = alpha); drawCircle(Color(0x33000000), r, at, alpha = alpha, style = Stroke(s * .025f)) }
    }
    val last = b.moves.lastOrNull() ?: -1
    for (place in b.cells.indices) if (b.cells[place] != EMPTY) stone(place, b.cells[place], lift = if (place == last) 1f - settled else 0f)
    // The last stone has a mark on it; the five that won have rings.
    if (last >= 0 && settled >= 1f) drawCircle(RED, s * .11f, Offset(lay.x(last % N), lay.y(last / N)))
    for (place in b.line) drawCircle(GOLD, s * .5f, Offset(lay.x(place % N), lay.y(place / N)), style = Stroke(s * .1f))
    if (chosen >= 0 && b.cells[chosen] == EMPTY) {
        val at = Offset(lay.x(chosen % N), lay.y(chosen / N)); stone(chosen, b.turn, alpha = .5f)
        drawCircle(RED, s * .56f, at, style = Stroke(s * .07f))
    }
}
