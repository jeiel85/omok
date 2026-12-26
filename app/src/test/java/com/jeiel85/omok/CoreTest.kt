package com.jeiel85.omok

import com.jeiel85.omok.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    private fun p(x: Int, y: Int) = y * N + x
    /** A board with stones put straight on it (not a game played in turn): for looking at what a place is worth. */
    private fun cells(black: List<Int> = emptyList(), white: List<Int> = emptyList()) = IntArray(N * N).also { c -> black.forEach { c[it] = BLACK }; white.forEach { c[it] = WHITE } }
    /** A game in which black and white have these stones, put in turn (white's given first where it has more). */
    private fun game(black: List<Int>, white: List<Int>): Board { val b = Board(); for (i in 0 until maxOf(black.size, white.size)) { if (i < black.size) assertTrue(b.put(black[i])); if (i < white.size) assertTrue(b.put(white[i])) }; return b }
    /** Plays a game out between two ways of choosing a place. Gives the board at its end. */
    private fun play(black: (Board) -> Int, white: (Board) -> Int): Board { val b = Board(); while (!b.over) assertTrue(b.put(if (b.turn == BLACK) black(b) else white(b))); return b }
    private fun anywhere(rng: Random) = { b: Board -> b.cells.indices.filter { b.cells[it] == EMPTY }.let { it[rng.nextInt(it.size)] } }

    @Test fun `stones are put in turn, black first, never on a taken place, and can be taken back`() {
        val b = Board(); assertEquals(BLACK, b.turn); assertTrue(b.put(p(6, 6))); assertEquals(WHITE, b.turn); assertEquals(BLACK, b.cells[p(6, 6)])
        assertFalse("taken", b.put(p(6, 6))); assertFalse(b.put(-1)); assertFalse(b.put(N * N)); assertEquals(1, b.moves.size)
        assertTrue(b.put(p(7, 6))); assertEquals(WHITE, b.cells[p(7, 6)]); assertEquals(listOf(p(6, 6), p(7, 6)), b.moves); assertEquals("${p(6, 6)},${p(7, 6)}", b.log)
        assertTrue(b.back()); assertEquals(EMPTY, b.cells[p(7, 6)]); assertEquals(WHITE, b.turn); assertTrue(b.back()); assertFalse(b.back()); assertTrue(b.cells.all { it == EMPTY })
    }

    @Test fun `five in a row wins, each of the four ways, and so do six`() {
        for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
            val row = (0..4).map { p(3 + dx * it, 6 + dy * it) }; val b = Board()
            for (i in 0..4) { assertTrue(b.put(row[i])); if (i < 4) { assertEquals(0, b.winner); assertFalse(b.over); assertTrue(b.put(p(i, 12))) } }
            assertEquals("$dx $dy", BLACK, b.winner); assertTrue(b.over); assertEquals(row.sorted(), b.line.sorted()); assertFalse("nothing after the end", b.put(p(12, 12)))
            // Taken back, the game goes on.
            assertTrue(b.back()); assertEquals(0, b.winner); assertFalse(b.over); assertTrue(b.line.isEmpty())
        }
        // White wins too; and a stone that joins two and three into six is a win of six.
        val w = game(listOf(p(0, 0), p(2, 0), p(4, 0), p(6, 0), p(8, 0)), listOf(p(3, 5), p(3, 6), p(3, 8), p(3, 9), p(3, 10)))
        assertEquals(0, w.winner); assertTrue(w.put(p(12, 12))); assertTrue(w.put(p(3, 7))); assertEquals(WHITE, w.winner); assertEquals(6, w.line.size)
    }

    @Test fun `four are not five, and a row does not go on around the edge of the board`() {
        assertNull(five(cells(black = (0..3).map { p(it, 0) }), p(0, 0)))
        // The last three of one line and the first two of the next are side by side in the list of places, and not in a row.
        val wrapped = cells(black = listOf(p(10, 2), p(11, 2), p(12, 2), p(0, 3), p(1, 3))); for (at in listOf(p(12, 2), p(0, 3))) assertNull(five(wrapped, at))
        // Nor on a slant: the corner is the end.
        assertNull(five(cells(black = listOf(p(9, 0), p(10, 1), p(11, 2), p(12, 3), p(0, 5))), p(12, 3)))
        assertEquals(5, five(cells(black = (8..12).map { p(it, 12) }), p(10, 12))!!.size); assertNull(five(cells(), p(6, 6)))
        // Broken by the other colour.
        assertNull(five(cells(black = listOf(p(2, 4), p(3, 4), p(5, 4), p(6, 4), p(7, 4)), white = listOf(p(4, 4))), p(5, 4)))
    }

    @Test fun `a game is written as its moves and read again, and a save that is no game is not read`() {
        val b = game(listOf(p(6, 6), p(5, 5), p(7, 7)), listOf(p(6, 7), p(5, 6))); val again = Board(b.log)
        assertEquals(b.log, again.log); assertArrayEquals(b.cells, again.cells); assertEquals(b.turn, again.turn)
        val won = game((0..4).map { p(it, 0) }, (0..3).map { p(it, 5) }); val read = Board(won.log); assertEquals(BLACK, read.winner); assertEquals(5, read.line.size)
        for (wrong in listOf("x", "6,6", "5,-1", "5,${N * N}", "1,2,three", won.log + ",100")) { val r = Board(wrong); assertTrue(wrong, r.moves.isEmpty() && r.cells.all { it == EMPTY } && r.winner == 0) }
        assertTrue(Board("").moves.isEmpty()); assertEquals(listOf(84), Board("84").moves)
    }

    @Test fun `what a place is worth follows the shape a stone there would make`() {
        val mid = p(6, 6)
        assertTrue(worth(cells(black = (2..5).map { p(it, 6) }), mid, BLACK) >= FIVE)
        // Four with both ends free, with one end free, with none.
        val open = worth(cells(black = (3..5).map { p(it, 6) }), mid, BLACK); assertTrue(open in OPEN_FOUR until FIVE)
        val shut = worth(cells(black = (3..5).map { p(it, 6) }, white = listOf(p(2, 6))), mid, BLACK); assertTrue(shut in FOUR until OPEN_FOUR)
        assertTrue(worth(cells(black = (3..5).map { p(it, 6) }, white = listOf(p(2, 6), p(7, 6))), mid, BLACK) < THREE)
        // Four with a gap is a four: the gap makes five.
        assertTrue(worth(cells(black = listOf(p(3, 6), p(4, 6), p(8, 6))), p(5, 6), BLACK) < FOUR); assertTrue(worth(cells(black = listOf(p(3, 6), p(4, 6), p(7, 6))), p(5, 6), BLACK) >= FOUR)
        // Three free at both ends is worth more than two, and less than any four.
        val three = worth(cells(black = listOf(p(4, 6), p(5, 6))), mid, BLACK); val two = worth(cells(black = listOf(p(5, 6))), mid, BLACK); assertTrue(three in OPEN_THREE until FOUR); assertTrue(two in OPEN_TWO until OPEN_THREE)
        // Two threes at once, and a four with a three, cannot both be stopped: worth more than either alone.
        val double = worth(cells(black = listOf(p(4, 6), p(5, 6), p(6, 4), p(6, 5))), mid, BLACK); assertTrue(double > 2 * three + OPEN_THREE)
        val fourThree = worth(cells(black = listOf(p(3, 6), p(4, 6), p(5, 6), p(6, 4), p(6, 5)), white = listOf(p(2, 6))), mid, BLACK); assertTrue(fourThree > double && fourThree < OPEN_FOUR + FOUR)
        // The other colour's stones are worth nothing to it, and it is the same for white.
        assertEquals(worth(cells(black = listOf(p(4, 6), p(5, 6))), mid, BLACK), worth(cells(white = listOf(p(4, 6), p(5, 6))), mid, WHITE))
    }

    @Test fun `at every level a five is made, and before anything else the other's five is stopped`() {
        for (level in LEVELS.indices) for (seed in 1..20) {
            val rng = Random(seed)
            // White has four in a row with one end free; black has only three: white makes its five.
            val win = game(listOf(p(0, 0), p(1, 0), p(2, 0), p(12, 12)), listOf(p(4, 6), p(5, 6), p(6, 6), p(7, 6))).also { it.put(p(3, 6)) }
            assertEquals(WHITE, win.turn); assertEquals("level $level", p(8, 6), think(win, level, rng))
            // Black has four with one end free and white has nothing: white stops it.
            val stop = game(listOf(p(4, 6), p(5, 6), p(6, 6), p(7, 6)), listOf(p(3, 6), p(0, 0), p(12, 0)))
            assertEquals(WHITE, stop.turn); assertEquals("level $level", p(8, 6), think(stop, level, rng))
            // Both have four: its own five comes first.
            val both = game(listOf(p(4, 6), p(5, 6), p(6, 6), p(7, 6), p(0, 12)), listOf(p(4, 8), p(5, 8), p(6, 8), p(7, 8)))
            assertEquals(WHITE, both.turn); assertTrue(think(both, level, rng) in listOf(p(3, 8), p(8, 8)))
            // The board it thought on is as it was.
            assertEquals(9, both.moves.size); assertEquals(9, both.cells.count { it != EMPTY })
        }
        // Also where there is no five to make or stop, and the hard one tries places on the board itself: stone for stone as before.
        for (level in LEVELS.indices) for (seed in 1..10) {
            val quiet = game(listOf(p(6, 6), p(5, 5), p(7, 5)), listOf(p(6, 7), p(4, 4))); val before = quiet.cells.copyOf(); val moves = quiet.moves.toList()
            val place = think(quiet, level, Random(seed)); assertArrayEquals("level $level", before, quiet.cells); assertEquals(moves, quiet.moves); assertEquals(EMPTY, quiet.cells[place])
        }
    }

    @Test fun `the middle and the hard one stop three free at both ends, and make four of their own three`() {
        for (level in listOf(NORMAL, HARD)) for (seed in 1..20) {
            val stop = game(listOf(p(5, 6), p(6, 6), p(7, 6)), listOf(p(0, 0), p(12, 12)))
            assertTrue("level $level", think(stop, level, Random(seed)) in listOf(p(4, 6), p(8, 6), p(3, 6), p(9, 6)))
            val make = game(listOf(p(0, 0), p(12, 0), p(0, 12), p(12, 12)), listOf(p(5, 6), p(6, 6), p(7, 6)))
            // (Black's four stones are in the corners, with nothing to stop: it is white's turn, with its three in the middle.)
            assertEquals(WHITE, make.turn); assertTrue("level $level", think(make, level, Random(seed)) in listOf(p(4, 6), p(8, 6)))
        }
        // The hard one, with a three shut at one end of its own and the other's three free at both: it stops the three rather than spend its four.
        for (seed in 1..20) {
            val spend = game(listOf(p(5, 3), p(6, 3), p(7, 3), p(2, 8)), listOf(p(4, 8), p(5, 8), p(3, 8)))
            assertEquals(WHITE, spend.turn); assertTrue("seed $seed", think(spend, HARD, Random(seed)) in listOf(p(4, 3), p(8, 3), p(3, 3), p(9, 3)))
        }
        // The first stone goes in the middle; the answer to it is beside it.
        assertEquals(p(6, 6), think(Board(), NORMAL, Random(1)))
        val second = think(Board().also { it.put(p(6, 6)) }, NORMAL, Random(1)); assertTrue(kotlin.math.abs(second % N - 6) <= 2 && kotlin.math.abs(second / N - 6) <= 2 && second != p(6, 6))
    }

    @Test fun `every level beats a player who puts stones anywhere, as either colour`() {
        for (level in LEVELS.indices) for (seed in 1..8) {
            val a = play({ think(it, level, Random(seed + it.moves.size)) }, anywhere(Random(seed))); assertEquals("level $level black, seed $seed", BLACK, a.winner)
            val b = play(anywhere(Random(seed)), { think(it, level, Random(seed + it.moves.size)) }); assertEquals("level $level white, seed $seed", WHITE, b.winner)
            assertTrue(a.moves.size < 60 && b.moves.size < 60); assertEquals(a.line.size, a.line.toSet().size); assertTrue(a.line.all { a.cells[it] == BLACK })
        }
    }

    @Test fun `the harder levels beat the easy one more often than not`() {
        for (level in listOf(NORMAL, HARD)) {
            var won = 0; var lost = 0
            for (seed in 1..20) {
                val rng = Random(seed)
                val a = play({ think(it, level, rng) }, { think(it, EASY, rng) }); if (a.winner == BLACK) won++ else if (a.winner == WHITE) lost++
                val b = play({ think(it, EASY, rng) }, { think(it, level, rng) }); if (b.winner == WHITE) won++ else if (b.winner == BLACK) lost++
            }
            assertTrue("level $level: $won won, $lost lost", won >= 30)
        }
    }

    @Test fun `games won, lost and drawn are kept for each level, and a wrong save is not read`() {
        val t = Tally(); assertEquals("1;0;0;0;0;0;0;0;0;0", t.log)
        t.note(NORMAL, BLACK); t.note(NORMAL, BLACK); t.note(NORMAL, WHITE); t.note(HARD, 0); t.note(EASY, WHITE); assertEquals("1;0;1;0;2;1;0;0;0;1", t.log)
        assertEquals(t.log, Tally(t.log).log); assertEquals(2, Tally(t.log).won[NORMAL]); assertEquals(1, Tally(t.log).drawn[HARD])
        for (wrong in listOf("", "2;0;1;0;2;1;0;0;0;1", "1;0;1;0;2;1;0;0;0", "1;0;1;0;2;1;0;0;0;1;0", "1;0;x;0;2;1;0;0;0;1", "1;0;-1;0;2;1;0;0;0;1", "1;0;100000;0;2;1;0;0;0;1")) assertEquals(wrong, "1;0;0;0;0;0;0;0;0;0", Tally(wrong).log)
    }

    @Test fun `a full-screen ad comes only after two games, and not again for a while`() {
        val b = Breaks(first = 2, apart = 150)
        assertFalse("not when the game is opened", b.due(0)); b.finished(); assertFalse("not after the first game", b.due(60))
        b.finished(); assertTrue("after the second", b.due(120)); assertTrue("asking does not use it up", b.due(121))
        b.shown(121); assertFalse(b.due(122)); b.finished(); assertFalse("not sooner than two and a half minutes after the last", b.due(270)); assertTrue(b.due(271))
        assertTrue("games count, not asking", Breaks(1, 0).also { it.finished() }.due(0)); assertFalse(Breaks(1, 0).due(999))
    }

    @Test fun `the tally can be wiped`() {
        val t = Tally("1;3;1;0;3;4;1;0;2;0"); assertEquals(4, t.lost[NORMAL]); t.wipe(); assertEquals("1;0;0;0;0;0;0;0;0;0", t.log); t.note(HARD, BLACK); assertEquals("1;0;0;0;0;0;0;1;0;0", t.log)
    }
}
