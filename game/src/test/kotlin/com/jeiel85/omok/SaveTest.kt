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
}
