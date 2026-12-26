package com.jeiel85.omok.core

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** The board has so many lines each way; a place is its row times that plus its column. */
const val N = 13
const val EMPTY = 0
const val BLACK = 1
const val WHITE = 2
fun other(colour: Int) = 3 - colour
/** The four ways a row can run: across, down, and the two slants. */
val WAYS = arrayOf(intArrayOf(1, 0), intArrayOf(0, 1), intArrayOf(1, 1), intArrayOf(1, -1))
/** What is at a column and row: a colour, EMPTY, or -1 beyond the edge. */
fun at(cells: IntArray, x: Int, y: Int) = if (x < 0 || y < 0 || x >= N || y >= N) -1 else cells[y * N + x]

/** The stones of a row of five or more through a place, of the colour that is there; null if there is none. */
fun five(cells: IntArray, place: Int): List<Int>? {
    val c = cells[place]; if (c == EMPTY) return null
    for ((dx, dy) in WAYS) {
        var x = place % N; var y = place / N
        while (at(cells, x - dx, y - dy) == c) { x -= dx; y -= dy }
        val row = ArrayList<Int>(); while (at(cells, x, y) == c) { row += y * N + x; x += dx; y += dy }
        if (row.size >= 5) return row
    }
    return null
}

/**
 * A game: black first, in turn; five or more in a row wins (no move is forbidden). It can be written as its moves and read again;
 * a save that is not a game that could have been played is not read at all.
 */
class Board(saved: String = "") {
    val cells = IntArray(N * N)
    val moves = ArrayList<Int>()
    var winner = 0; private set
    var line: List<Int> = emptyList(); private set
    val turn get() = if (moves.size % 2 == 0) BLACK else WHITE
    val full get() = moves.size == N * N
    val over get() = winner != 0 || full

    init {
        val read = saved.split(",").filter { it.isNotEmpty() }.map { it.toIntOrNull() }
        if (read.any { it == null || !put(it) }) { cells.fill(EMPTY); moves.clear(); winner = 0; line = emptyList() }
    }

    /** The colour whose turn it is takes a place. Not on a taken place, not beyond the board, not after the end. */
    fun put(place: Int): Boolean {
        if (over || place !in cells.indices || cells[place] != EMPTY) return false
        val c = turn; cells[place] = c; moves += place
        five(cells, place)?.let { winner = c; line = it }
        return true
    }

    /** Takes the last stone off again. */
    fun back(): Boolean {
        if (moves.isEmpty()) return false
        cells[moves.removeAt(moves.lastIndex)] = EMPTY; winner = 0; line = emptyList(); return true
    }

    val log get() = moves.joinToString(",")
}

/** What a shape is worth to the one who makes it. */
const val FIVE = 1_000_000
const val OPEN_FOUR = 100_000
const val FOUR = 10_000
const val OPEN_THREE = 1_000
const val THREE = 100
const val OPEN_TWO = 100
const val TWO = 10

/**
 * What a stone of a colour on an empty place would make, as a number: each of the four ways through it is looked at for how many of the colour
 * would be in a row there, whether the ends are free, and whether more of the colour stand one gap further on. Two shapes that cannot both be stopped count for more.
 */
fun worth(cells: IntArray, place: Int, c: Int): Int {
    val x = place % N; val y = place / N; var sum = 0; var fours = 0; var threes = 0
    for ((dx, dy) in WAYS) {
        var len = 1; var open = 0; var far = 0
        for (s in intArrayOf(1, -1)) {
            var k = 1; while (at(cells, x + s * dx * k, y + s * dy * k) == c) { len++; k++ }
            if (at(cells, x + s * dx * k, y + s * dy * k) == EMPTY) {
                open++
                var m = k + 1; var more = 0; while (at(cells, x + s * dx * m, y + s * dy * m) == c) { more++; m++ }
                far = max(far, more)
            }
        }
        val v = when {
            len >= 5 -> FIVE
            len == 4 -> if (open == 2) OPEN_FOUR else if (open == 1) FOUR else 0
            // (Four with a gap in it: the gap makes five.)
            len + far >= 4 -> FOUR
            len == 3 -> if (open == 2) OPEN_THREE else if (open == 1) THREE else 0
            len + far == 3 && open == 2 -> OPEN_THREE * 3 / 4
            len == 2 -> if (open == 2) OPEN_TWO else if (open == 1) TWO else 0
            else -> open
        }
        if (v in FOUR until FIVE) fours++
        if (v in OPEN_THREE * 3 / 4..OPEN_THREE) threes++
        sum += v
    }
    if (sum < FIVE) sum += if (fours >= 2) OPEN_FOUR else if (fours == 1 && threes >= 1) OPEN_FOUR / 2 else if (threes >= 2) OPEN_FOUR / 5 else 0
    return sum
}

/** The empty places worth thinking about: those within two of a stone. On an empty board, the middle. */
fun around(cells: IntArray): List<Int> {
    val near = BooleanArray(N * N); var any = false
    for (p in cells.indices) if (cells[p] != EMPTY) {
        any = true; val x = p % N; val y = p / N
        for (yy in max(0, y - 2)..min(N - 1, y + 2)) for (xx in max(0, x - 2)..min(N - 1, x + 2)) if (cells[yy * N + xx] == EMPTY) near[yy * N + xx] = true
    }
    return if (!any) listOf(N * N / 2) else near.indices.filter { near[it] }.ifEmpty { cells.indices.filter { cells[it] == EMPTY } }
}

const val EASY = 0
const val NORMAL = 1
const val HARD = 2
val LEVELS = listOf("쉬움", "보통", "어려움")

/**
 * Where the one whose turn it is would play. At every level a five is made if there is one, and the other's five is stopped.
 * Beyond that: the easy one often does not see what the other is building and takes any of its three best places; the middle one takes the place worth most
 * to itself and to the other together; the hard one also looks at what each of its best places would leave the other to do next.
 * The board is given back as it was.
 */
fun think(board: Board, level: Int, rng: Random): Int {
    val cells = board.cells; val me = board.turn; val you = other(me)
    val near = around(cells); val mine = near.map { worth(cells, it, me) }; val yours = near.map { worth(cells, it, you) }
    fun any(of: List<Int>) = near.indices.filter { of[it] >= FIVE }.let { if (it.isEmpty()) -1 else near[it[rng.nextInt(it.size)]] }
    any(mine).let { if (it >= 0) return it }; any(yours).let { if (it >= 0) return it }
    val value = when (level) {
        EASY -> near.indices.map { mine[it] + if (rng.nextInt(100) < 55) yours[it] * 9 / 10 else yours[it] / 20 }
        else -> near.indices.map { mine[it] + yours[it] * 9 / 10 }
    }
    val order = near.indices.sortedByDescending { value[it] }
    if (level == EASY) return near[order[rng.nextInt(min(3, order.size))]]
    if (level == NORMAL) { val top = order.takeWhile { value[it] == value[order[0]] }; return near[top[rng.nextInt(top.size)]] }
    // The hard one: each of the best eight is tried on the board, and what the other could then make, and what it could itself make after that, is weighed in.
    var best = Int.MIN_VALUE; val picks = ArrayList<Int>()
    for (i in order.take(8)) {
        cells[near[i]] = me
        val after = around(cells); val threat = after.maxOfOrNull { worth(cells, it, you) } ?: 0; val next = after.maxOfOrNull { worth(cells, it, me) } ?: 0
        cells[near[i]] = EMPTY
        // (What it could make next counts no higher than a four free at both ends: a five to come is one stone the other simply stops,
        // and counted in full it would have every four played at once, ahead of stopping the other's three.)
        val v = value[i] - threat / 2 + min(next, OPEN_FOUR) / 4
        if (v > best) { best = v; picks.clear() }; if (v == best) picks += near[i]
    }
    return picks[rng.nextInt(picks.size)]
}

/** What is remembered: games won, lost and drawn at each level. */
class Tally(saved: String = "") {
    val won = IntArray(LEVELS.size); val lost = IntArray(LEVELS.size); val drawn = IntArray(LEVELS.size)

    init {
        val p = saved.split(";").map { it.toIntOrNull() }
        if (p.size == 1 + 3 * LEVELS.size && p[0] == 1 && p.all { it != null && it in 0..99_999 }) for (i in LEVELS.indices) { won[i] = p[1 + 3 * i]!!; lost[i] = p[2 + 3 * i]!!; drawn[i] = p[3 + 3 * i]!! }
    }

    /** Writes a finished game down: 1 won, 2 lost, 0 drawn (the winner's colour, the player being black). */
    fun note(level: Int, winner: Int) { when (winner) { BLACK -> won[level]++; WHITE -> lost[level]++; else -> drawn[level]++ } }

    /** Forgets everything. */
    fun wipe() { won.fill(0); lost.fill(0); drawn.fill(0) }

    val log get() = "1;" + LEVELS.indices.joinToString(";") { "${won[it]};${lost[it]};${drawn[it]}" }
}
