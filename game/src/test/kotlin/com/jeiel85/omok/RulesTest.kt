package com.jeiel85.omok

import com.jeiel85.omok.core.*
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val n = Board.N
    private fun at(x: Int, y: Int) = y * n + x
    /** A run with one certain stone in the hand (at place 0) and an empty board. */
    private fun with(s: Stone, seed: Int = 1): Run { val r = Run(seed); r.hand[0] = s; r.events.clear(); return r }

    /** How far each of three players climbs: whoever thinks gets further, and nobody is beaten at once. */
    @Test fun balance() {
        val won = Bot.entries.associateWith { b ->
            val all = (1..if (b == Bot.SKILLED) 9 else 60).map { play(b, it) }.sortedBy { it.stage }; val c = all.size
            println("bal $b duels won ${all[c / 4].stage}/${all[c / 2].stage}/${all[c * 3 / 4].stage} stones ${all.sumOf { it.moves } / c} by duel " + (0 until all.maxOf { it.each.size }).joinToString(" ") { d -> val m = all.mapNotNull { it.each.getOrNull(d) }.sorted(); "${d + 1}:${m[m.size / 2]}" } + " rows ${all.sumOf { it.hits } / c} against ${all.sumOf { it.hurt } / c} best ${all.map { it.best }.sorted()[c / 2]}")
            all[c / 2].stage
        }
        assertTrue("$won", won[Bot.MASH]!! in 1..4 && won[Bot.CASUAL]!! in 4..8 && won[Bot.SKILLED]!! >= 10 && won[Bot.MASH]!! < won[Bot.CASUAL]!!)
    }
    @Test fun `five in a row burst and hit, four do not`() {
        val r = Run(1); for (x in 0..2) r.board.put(at(x, 4), ME); r.hand[0] = Stone.PLAIN; assertTrue(r.place(0, at(3, 4))); assertEquals(8, r.foeLife); r.hand[0] = Stone.PLAIN; assertTrue(r.place(0, at(4, 4)))
        assertEquals(8 - Rules.strike(5), r.foeLife); assertEquals(0, r.board.stones); val e = r.events.filterIsInstance<Event.Struck>().single(); assertEquals(5, e.rows.single().at.size); assertEquals(1, e.times)
    }
    @Test fun `two rows at once do twice as much`() {
        val r = Run(1); for (k in 1..4) { r.board.put(at(4 + k, 4), ME); r.board.put(at(4, 4 + k), ME) }; r.hand[0] = Stone.PLAIN; r.place(0, at(4, 4)); val e = r.events.filterIsInstance<Event.Struck>().single(); assertEquals(2, e.times); assertEquals(2 * 2 * Rules.strike(5), e.total); assertEquals(Phase.WON, r.phase)
    }
    @Test fun `every stone does what it says`() {
        with(Stone.TWICE).let { it.place(0, at(4, 4)); assertEquals(Rules.MOVES, it.moves) }
        with(Stone.BOMB).let { it.board.put(at(5, 4), FOE); it.board.put(at(5, 5), FOE); it.board.put(at(4, 3), LEAF); it.place(0, at(4, 4)); assertEquals(NONE, it.board.side[at(5, 4)]); assertEquals(NONE, it.board.side[at(4, 3)]); assertEquals("not at the corner", FOE, it.board.side[at(5, 5)]) }
        with(Stone.THIEF).let { it.board.put(at(5, 5), FOE); it.place(0, at(4, 4)); assertEquals(ME, it.board.side[at(5, 5)]) }
        with(Stone.WIND).let { it.board.put(at(5, 4), FOE); it.board.put(at(3, 4), FOE); it.board.put(at(2, 4), FOE); it.place(0, at(4, 4)); assertEquals(FOE, it.board.side[at(6, 4)]); assertEquals(NONE, it.board.side[at(5, 4)]); assertEquals("no room behind it", FOE, it.board.side[at(3, 4)]) }
        with(Stone.WIND).let { it.board.put(at(0, 4), FOE); it.place(0, at(1, 4)); assertEquals("over the edge", NONE, it.board.side[at(0, 4)]) }
        with(Stone.MIRROR).let { it.place(0, at(1, 2)); assertEquals(ME, it.board.side[at(7, 6)]) }
        with(Stone.SHADOW).let { it.board.put(at(4, 4), FOE); assertTrue(it.can(0, at(4, 4))); it.hand[1] = Stone.PLAIN; assertFalse(it.can(1, at(4, 4))); it.place(0, at(4, 4)); assertEquals(ME, it.board.side[at(4, 4)]) }
        with(Stone.SEED).let { it.place(0, at(4, 4)); it.hand[0] = Stone.PLAIN; it.place(0, at(0, 0)); it.answer(); assertEquals(3, it.board.side.count { s -> s == ME }) }
        fun row(s: Stone, four: Boolean = false): Run { val r = Run(1); r.board.put(at(4, 4), ME, s); for (x in (if (four) 5..6 else 5..7)) r.board.put(at(x, 4), ME); r.hand[0] = Stone.PLAIN; r.place(0, at(if (four) 7 else 8, 4)); return r }
        assertEquals(2 * Rules.strike(5), row(Stone.GOLD).bestHit); assertEquals(Rules.strike(5) + Rules.FIRE, row(Stone.FIRE).bestHit); assertEquals(Rules.strike(4), row(Stone.RAINBOW, true).bestHit); assertEquals(0, row(Stone.PLAIN, true).bestHit)
    }
    @Test fun `threes and fours bring spirit, and enough of it another stone`() {
        val r = Run(1); r.board.put(at(3, 4), ME); r.board.put(at(4, 4), ME); r.hand[0] = Stone.PLAIN; r.place(0, at(5, 4)); assertEquals(Rules.THREE, r.spirit)
        val s = Run(1); for (k in 1..3) { s.board.put(at(4 + k, 4), ME); s.board.put(at(4, 4 + k), ME); s.board.put(at(4 + k, 4 + k), ME) }; s.hand[0] = Stone.PLAIN; s.place(0, at(4, 4)); assertEquals("three fours at once", Rules.MOVES, s.moves); assertEquals(0, s.spirit)
        val stopped = Run(1); stopped.board.put(at(0, 0), ME); stopped.board.put(at(1, 0), ME); stopped.board.put(at(3, 0), FOE); stopped.hand[0] = Stone.PLAIN; stopped.place(0, at(2, 0)); assertEquals("a three that can never be five", 0, stopped.spirit)
    }
    @Test fun `the other stops a four and makes its own five`() {
        fun late(put: (Board) -> Unit): Run { val r = Run(5); r.skip(Foe.SAGE.ordinal); r.board.side.fill(NONE); put(r.board); repeat(2) { r.hand[0] = Stone.PLAIN; r.place(0, at(8, 8 - 2 * it)) }; return r }
        var stopped = 0; for (k in 1..5) { val r = late { b -> for (x in 2..5) b.put(at(x, 2), ME); b.put(at(1, 2), FOE) }; r.answer(); if (r.board.side[at(6, 2)] == FOE) stopped++ }; assertTrue("$stopped of 5", stopped >= 4)
        val r = late { b -> for (x in 2..5) b.put(at(x, 2), FOE) }; val had = r.life; r.answer(); assertTrue(r.life < had)
    }
    @Test fun `whatever is done, every run ends or goes on, and nothing lies where it cannot`() {
        for (seed in 1..80) { val rng = Random(seed); val r = Run(seed, pool = Stone.special); var t = 0
            while (!r.lost && t++ < 1500) { when (r.phase) { Phase.MINE -> { val s = rng.nextInt(3); val q = (0 until n * n).filter { r.can(s, it) }; assertTrue("seed $seed: nowhere to put a stone", q.isNotEmpty()); assertTrue(r.place(s, q.random(rng))) }; Phase.THEIRS -> r.answer(); Phase.WON -> { r.add(r.offers().random(rng)); if (rng.nextBoolean()) r.drop(); r.next() }; Phase.LOST -> Unit }
                assertEquals(3, r.hand.size); assertTrue(r.life in 0..r.most && r.foeLife in 0..r.foeMost && r.moves >= 0); if (r.phase == Phase.MINE || r.phase == Phase.THEIRS) for (w in 1..2) assertTrue("a row left lying", r.board.rows(w).isEmpty()); r.events.clear() }
            assertTrue("seed $seed goes on for ever at ${r.stage}", r.lost || t >= 1500) }
    }
    @Test fun `after a fall one gets up with half a life`() { val r = Run(2); while (!r.lost) { if (r.phase == Phase.MINE) { r.hand[0] = Stone.PLAIN; r.place(0, (0 until n * n).first { r.can(0, it) }) } else if (r.phase == Phase.WON) r.next() else r.answer() }; val foe = r.foeLife; r.revive(); assertEquals(Phase.MINE, r.phase); assertEquals(r.most / 2, r.life); assertEquals(foe, r.foeLife); assertEquals(0, r.board.stones) }
    @Test fun `the same seed and the same hand give the same run`() {
        fun one() = play(Bot.CASUAL, 9).let { listOf(it.stage, it.moves, it.dealt) }
        assertEquals(one(), one())
    }
}
