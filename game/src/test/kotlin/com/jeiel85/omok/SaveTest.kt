package com.jeiel85.omok

import com.jeiel85.omok.core.*
import com.jeiel85.omok.view.Words
import org.junit.Assert.*
import org.junit.Test

class SaveTest {
    @Test fun `what is written is read again`() {
        val s = Save(); s.earn(500); assertTrue(s.buy(Gear.ROOT)); assertTrue(s.buy(Stone.MIRROR)); assertTrue(s.beat(Foe.RABBIT)); assertFalse(s.beat(Foe.RABBIT)); assertFalse("the first climb is no record", s.note(4)); assertTrue(s.note(6)); assertFalse(s.note(5))
        val r = Save(s.line); assertEquals(s.line, r.line); assertEquals(6, r.best); assertEquals(3, r.runs); assertEquals(1, r[Gear.ROOT]); assertTrue(r.has(Stone.MIRROR)); assertFalse(r.has(Stone.SHADOW)); assertEquals(2, r.foes[0]); assertEquals(500 - 50 - 100, r.coins)
    }
    @Test fun `a line that makes no sense is not believed`() {
        val good = Save().also { it.earn(9); it.note(3) }.line; assertEquals(9, Save(good).coins)
        for (bad in listOf("", "x", "1;2;3", good.replace("2;", "3;"), good.dropLast(1) + "-1", good + ";1", good.replaceFirst("0,0", "99,0"), good.replace(";9;", ";-9;"))) { val s = Save(bad); assertEquals(bad, 0, s.coins); assertEquals(bad, 0, s.best); assertTrue(s.has(Stone.PLAIN)); assertTrue(s.pool.isNotEmpty()) }
    }
    @Test fun `nothing is bought without coins or beyond its limit`() {
        val s = Save(); assertFalse(s.buy(Gear.MAT)); assertFalse(s.buy(Stone.SEED)); s.earn(9_000); var n = 0; while (s.buy(Gear.MAT)) n++; assertEquals(Gear.MAT.most, n); assertTrue(s.buy(Stone.SEED)); val c = s.coins; assertFalse(s.buy(Stone.SEED)); assertEquals(c, s.coins)
    }
    @Test fun `what is bought makes a difference`() {
        val g = IntArray(Gear.entries.size) { 1 }; val r = Run(3, g); val p = Run(3); assertTrue(r.most > p.most); assertEquals(p.pouch.size + 1, r.pouch.size); assertTrue(r.spirit > p.spirit); assertTrue(r.tea > p.tea); assertTrue(Rules.coins(5, 100, 1) > Rules.coins(5, 100, 0))
    }
    @Test fun `wiping leaves the beginning`() { val s = Save(); s.earn(999); s.buy(Gear.ROOT); s.buy(Stone.SEED); s.beat(Foe.TOAD); s.note(7); s.wipe(); assertEquals(Save().line, s.line) }
    @Test fun `everything has words of its own`() {
        for (said in listOf(Stone.entries.map { Words.name(it) }, Stone.entries.map { Words.effect(it) }, Foe.entries.map { Words.name(it) }, Foe.entries.map { Words.trick(it) }, Gear.entries.map { Words.name(it) }, Gear.entries.map { Words.effect(it, 1) })) { assertEquals(said.size, said.toSet().size); assertTrue(said.none { it.isBlank() }) }
        for (f in Foe.entries) assertEquals("$f: says something when it does something", f.every > 0 || f == Foe.HAETAE, Words.act(f).isNotEmpty())
    }
    @Test fun `no ad before the second climb is over nor soon after another`() { val b = Breaks(); assertFalse(b.due(1000)); b.finished(); assertFalse(b.due(1000)); b.finished(); assertTrue(b.due(1000)); b.shown(1000); assertFalse(b.due(1179)); assertTrue(b.due(1180)) }

    @Test fun `a run goes on just as it stood`() {
        var won = 0; var lost = 0; val seen = HashSet<Phase>()
        for (seed in 1..14) {
            val r = Run(seed, IntArray(Gear.entries.size) { minOf(seed % 3, Gear.entries[it].most) }, if (seed % 2 == 0) Stone.known else Stone.special); val dice = kotlin.random.Random(seed); var n = 0
            fun same(): Run {
                val q = Run.read(r.line)!!; assertEquals(r.line, q.line); assertEquals(r.phase, q.phase); assertEquals(r.foe, q.foe); assertEquals(r.hungry, q.hungry); assertEquals(r.pouch, q.pouch); assertEquals(r.hand, q.hand); assertArrayEquals(r.board.side, q.board.side); assertArrayEquals(r.board.kind, q.board.kind); seen += r.phase
                assertEquals("the same dice every time", q.offers(), Run.read(r.line)!!.offers()); return Run.read(r.line)!!
            }
            while (!r.lost && r.stage < 9 && n++ < 700) {
                val q = same()
                when (r.phase) {
                    // What a stone does is the same as well, wherever the run has been in between.
                    Phase.MINE -> { val (s, at) = choose(if (seed % 3 == 0) Bot.MASH else Bot.CASUAL, r, dice); assertTrue(q.place(s, at)); assertTrue(r.place(s, at)); assertEquals(r.foeLife, q.foeLife); assertArrayEquals(r.board.side, q.board.side) }
                    Phase.THEIRS -> { val w = Run.read(r.line)!!; q.answer(); w.answer(); assertArrayEquals(q.board.side, w.board.side); r.answer() }
                    Phase.WON -> { won++; if (dice.nextBoolean()) r.add(r.offers().first()) else r.drop(); same(); r.next() }
                    Phase.LOST -> Unit
                }
                r.events.clear()
            }
            if (r.lost) { lost++; val q = same(); q.revive(); assertEquals(Phase.MINE, q.phase); assertEquals(q.most / 2, q.life) }
        }
        assertEquals(Phase.entries.toSet(), seen); assertTrue("won $won", won > 10); assertTrue("lost $lost", lost > 3)
    }
    @Test fun `a line of a run that makes no sense is not believed`() {
        val good = Run(7).line; assertNotNull(Run.read(good)); val p = good.split(";")
        fun with(i: Int, v: String) = p.toMutableList().also { it[i] = v }.joinToString(";")
        for (bad in listOf("", "x", "$good;1", with(0, "2"), with(2, "-1"), with(3, "9"), with(3, "2"), with(3, "3"), with(4, "0"), with(4, "999"), with(5, "0"), with(8, "99"), with(9, "0"), with(12, "81"), with(13, "2"), with(15, p[15] + "0"), with(15, "7" + p[15].drop(1)), with(15, "1".repeat(81)), with(16, "?" + p[16].drop(1)), with(17, ""), with(19, "a"), with(20, ""), with(21, "0,0"))) assertNull(bad, Run.read(bad))
    }

    @Test fun `goals are counted, paid once, and make room for the next`() {
        val g = Goals(); val all = Goal.entries; assertEquals(all.take(Goals.OPEN), (0 until Goals.OPEN).map { g[it] })
        fun open(s: Sort): Int { while (true) { val i = (0 until Goals.OPEN).firstOrNull { g[it]?.sort == s && g[it]!!.need > 2 }; if (i != null) return i; g.skip((0 until Goals.OPEN).first { g[it] != null }) } }
        val i = open(Sort.ALL); val a = g[i]!!; g.add(a, a.need - 1); assertEquals(a.need - 1, g.far(i)); assertTrue("skipping pays nothing", g.fresh.isEmpty()); g.add(a); assertEquals(listOf(a), g.fresh.toList()); g.add(a, 50); assertEquals("only once", 1, g.fresh.size); assertEquals("stays until the run is over", a, g[i])
        val closed = all.last(); g.top(closed, closed.need); assertFalse("one that is not open does not count", g.has(closed)); g.begin(); assertNotEquals(a, g[i]); assertEquals(0, g.far(i)); assertTrue(g.turn().isEmpty())
        val j = open(Sort.RUN); val b = g[j]!!; g.top(b, 2); g.top(b, 1); assertEquals(2, g.far(j)); g.begin(); assertEquals("anew in every run", 0, g.far(j)); g.fail(b); g.top(b, b.need); assertFalse("given away in this run", g.has(b)); assertEquals(-1, Goals(g.line).far(j)); g.begin(); g.top(b, b.need); assertTrue(g.has(b))
        val k = open(Sort.ONCE); val c = g[k]!!; g.top(c, c.need - 1); g.begin(); assertEquals("the most at a time stays", c.need - 1, g.far(k))
    }
    @Test fun `goals are kept, and a line of them that makes no sense is not believed`() {
        val g = Goals(); val a = g[0]!!; val b = g[1]!!; g.top(a, a.need - 1); g.top(b, b.need); val again = Goals(g.line); assertEquals(g.line, again.line); assertTrue(again.has(b)); assertEquals(a.need - 1, again.far(0)); assertEquals(1, again.finished)
        val none = Goals().line; val p = g.line.split(";"); for (bad in listOf("", "x", "2;" + p.drop(1).joinToString(";"), g.line + ";1", "1;1,1;${p[2]};${p[3]}", "1;${p[1]};0,0,1;${p[3]}", "1;${p[1]};0,1,99;${p[3]}", "1;${p[1]};${p[2]};0,-2,0", "1;${p[1]};${p[2]};0,0")) assertEquals("read: $bad", none, Goals(bad).line)
        while (!g.all) g.skip((0 until Goals.OPEN).first { g[it] != null }); val end = Goals(g.line); assertTrue(end.all); assertNull(end[0]); assertEquals(Goal.entries.size, end.finished); end.begin(); assertNull(end[0]); g.wipe(); assertEquals(none, g.line)
        assertEquals("each has words of its own", Goal.entries.size, Goal.entries.map(Words::goal).toSet().size)
    }

    @Test fun `the first goals come at once, the last ones only to who has learned to play`() {
        val new = (1..3).toList().parallelStream().map { w -> ArrayList<Int>().also { career(Bot.CASUAL, w, 4) { _, g, _ -> it += g.finished } } }.toList(); assertTrue("something in the first run: $new", new.all { it[0] >= 1 }); assertTrue("$new", new.sumOf { it.last() } >= 12); assertTrue("not all at once $new", new.all { it.last() < Goal.entries.size / 2 })
    }

    @Test fun `on the second lap each has learned the trick of another`() {
        val seen = HashSet<Foe>()
        for (seed in 1..40) { val r = Run(seed); assertNull(r.aid); for (n in 0 until Foe.entries.size) { r.skip(Foe.entries.size + n); val a = r.aid!!; seen += a; assertNotEquals(r.foe, a); assertNotEquals("the rabbit has none", Foe.RABBIT, a); assertEquals("the same once more", a, Run.read(r.line)!!.aid); assertEquals(a, r.aid(r.stage)) } }
        assertEquals("all are learned from", Foe.entries.size - 1, seen.size)
        // Its armour holds off what the turtle's would.
        val seed = (1..999).first { s -> Run(s).aid(Foe.entries.size) == Foe.TURTLE }; val r = Run(seed); r.skip(Foe.entries.size); for (x in 0..3) r.board.put(4 * Board.N + x, ME); r.hand[0] = Stone.PLAIN; val had = r.foeLife; r.place(0, 4 * Board.N + 4); assertEquals(had - Rules.strike(5) + 3, r.foeLife)
        // Both tricks are played in their turn.
        val other = (1..999).first { s -> Run(s).aid(Foe.entries.size + Foe.TOAD.ordinal) == Foe.MAGPIE }; val q = Run(other); q.skip(Foe.entries.size + Foe.TOAD.ordinal); val tricks = HashSet<Foe>()
        repeat(2) { while (q.phase == Phase.MINE) { q.hand[0] = Stone.PLAIN; q.place(0, listOf(0, 2, 18, 20, 36, 38, 54, 56).first { q.can(0, it) }) }; q.answer(); q.events.forEach { if (it is Event.Trick) tricks += it.foe }; q.events.clear() }; assertEquals(setOf(Foe.TOAD, Foe.MAGPIE), tricks)
    }
}
