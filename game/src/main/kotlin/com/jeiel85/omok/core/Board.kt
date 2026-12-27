package com.jeiel85.omok.core

/** Whose a place is. A leaf belongs to nobody and is in the way of both. */
const val NONE = 0
const val ME = 1
const val FOE = 2
const val LEAF = 3

class Row(val side: Int, val at: List<Int>)

/** The board: whose stone lies where, and of which kind. A place is row * N + column. */
class Board(val side: IntArray = IntArray(N * N), val kind: Array<Stone> = Array(N * N) { Stone.PLAIN }) {
    fun copy() = Board(side.copyOf(), kind.copyOf())
    fun put(at: Int, who: Int, what: Stone = Stone.PLAIN) { side[at] = who; kind[at] = what }
    fun take(at: Int) { side[at] = NONE; kind[at] = Stone.PLAIN }
    val full get() = side.none { it == NONE }
    val stones get() = side.count { it == ME || it == FOE }

    /** Every row of one side that is long enough: five, or four with a rainbow in it. */
    fun rows(who: Int): List<Row> {
        val found = ArrayList<Row>()
        for (y in 0 until N) for (x in 0 until N) for ((dx, dy) in WAYS) {
            if (side[y * N + x] != who || inside(x - dx, y - dy) && side[(y - dy) * N + x - dx] == who) continue
            val at = ArrayList<Int>(); var i = x; var j = y; while (inside(i, j) && side[j * N + i] == who) { at += j * N + i; i += dx; j += dy }
            if (at.size >= if (at.any { kind[it] == Stone.RAINBOW }) 4 else 5) found += Row(who, at)
        }
        return found
    }

    /** What it would be worth to have a stone there: every stretch of five through the place in which nobody is in the way counts by how much of it is there already. */
    fun worth(at: Int, who: Int): Int {
        val x = at % N; val y = at / N; var sum = 0; var fours = 0; var threes = 0
        for ((dx, dy) in WAYS) {
            var best = 0
            for (k in -4..0) {
                var have = 0; var open = true
                for (i in 0 until 5) { val px = x + (k + i) * dx; val py = y + (k + i) * dy; if (!inside(px, py)) { open = false; break }; val q = py * N + px; if (q == at) continue; val s = side[q]; if (s == who) have++ else if (s != NONE) { open = false; break } }
                if (open) { sum += PAY[have]; best = maxOf(best, have) }
            }
            if (best == 3) fours++ else if (best == 2) threes++
        }
        // (Two ways to five at once cannot both be stopped.)
        return sum + if (fours > 1) 6000 else if (fours == 1 && threes > 0) 1500 else if (threes > 1) 300 else 0
    }
    /** How much is there, in each direction, of a stretch of five through a stone that nobody is in the way of (0 if every stretch is stopped). */
    fun reach(at: Int): IntArray { val who = side[at]; val x = at % N; val y = at / N; return IntArray(4) { w -> val (dx, dy) = WAYS[w]; var best = 0; for (k in -4..0) { var have = 0; for (i in 0 until 5) { val px = x + (k + i) * dx; val py = y + (k + i) * dy; val s = if (inside(px, py)) side[py * N + px] else LEAF; if (s == who) have++ else if (s != NONE) { have = 0; break } }; best = maxOf(best, have) }; best } }
    /** Empty places near a stone (the middle, if there is none). */
    fun near(): List<Int> { val l = (0 until N * N).filter { at -> side[at] == NONE && around(at, 2).any { side[it] == ME || side[it] == FOE } }; return l.ifEmpty { listOf(N * N / 2).filter { side[it] == NONE } }.ifEmpty { (0 until N * N).filter { side[it] == NONE } } }

    companion object {
        const val N = Rules.N
        val WAYS = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
        private val PAY = intArrayOf(1, 8, 70, 700, 50_000)
        /** With a stone more, five are there. */
        const val FIVE = 50_000
        fun inside(x: Int, y: Int) = x in 0 until N && y in 0 until N
        fun around(at: Int, far: Int = 1): List<Int> { val x = at % N; val y = at / N; return (-far..far).flatMap { j -> (-far..far).map { i -> x + i to y + j } }.filter { (i, j) -> (i != x || j != y) && inside(i, j) }.map { (i, j) -> j * N + i } }
        fun beside(at: Int): List<Int> { val x = at % N; val y = at / N; return listOf(x to y + 1, x + 1 to y, x to y - 1, x - 1 to y).filter { (i, j) -> inside(i, j) }.map { (i, j) -> j * N + i } }
    }
}
