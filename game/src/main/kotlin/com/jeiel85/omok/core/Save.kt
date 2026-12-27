package com.jeiel85.omok.core

/** What is bought with coins, for every climb to come. */
enum class Gear(val most: Int, private val price: Int, private val dearer: Int) {
    /** More life. */ ROOT(5, 50, 50), /** More of it back after a duel. */ MAT(3, 70, 70), /** Some spirit when a duel begins. */ INCENSE(3, 60, 80), /** A stone more in the pouch, one that can do something. */ PACK(3, 80, 90), /** More coins. */ BOOK(5, 60, 60), /** Stronger tea. */ GOURD(3, 40, 40);
    fun cost(level: Int) = price + dearer * level
}

/** What is kept between climbs. It is written as one line: `2;most foes beaten;climbs;coins;gear,…;stones that can be met (0 or 1),…;foes beaten,…`. */
class Save(line: String = "") {
    var best = 0; private set
    var runs = 0; private set
    var coins = 0; private set
    val gear = IntArray(Gear.entries.size)
    private val open = IntArray(Stone.entries.size) { if (it == 0 || Stone.entries[it] in Stone.known) 1 else 0 }
    val foes = IntArray(Foe.entries.size)

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, most: (Int) -> Int) = s.split(",").map { it.toIntOrNull() ?: -1 }.takeIf { it.size == n && it.withIndex().all { (i, v) -> v in 0..most(i) } }
        if (p.size == 7 && p[0] == "2") {
            val whole = p.subList(1, 4).map { it.toIntOrNull() ?: -1 }; val g = numbers(p[4], gear.size) { Gear.entries[it].most }; val o = numbers(p[5], open.size) { 1 }; val f = numbers(p[6], foes.size) { 1_000_000_000 }
            // (All or nothing: a line that makes no sense is not half believed.)
            if (whole.all { it >= 0 } && g != null && o != null && f != null) { best = whole[0]; runs = whole[1]; coins = whole[2]; g.forEachIndexed { i, v -> gear[i] = v }; o.forEachIndexed { i, v -> if (v == 1) open[i] = 1 }; f.forEachIndexed { i, v -> foes[i] = v } }
        }
    }
    operator fun get(g: Gear) = gear[g.ordinal]
    fun has(s: Stone) = open[s.ordinal] == 1
    /** The stones that can be offered on the way. */
    val pool get() = Stone.special.filter(::has)
    val line get() = "2;$best;$runs;$coins;${gear.joinToString(",")};${open.joinToString(",")};${foes.joinToString(",")}"

    fun buy(g: Gear): Boolean { val l = this[g]; if (l >= g.most || coins < g.cost(l)) return false; coins -= g.cost(l); gear[g.ordinal]++; return true }
    fun buy(s: Stone): Boolean { if (has(s) || coins < price(s)) return false; coins -= price(s); open[s.ordinal] = 1; return true }
    /** Says whether it was the first time. */
    fun beat(f: Foe): Boolean { foes[f.ordinal]++; return foes[f.ordinal] == 1 }
    fun earn(n: Int) { coins = (coins + n).coerceAtMost(9_999_999) }
    /** A climb is over. Says whether it went further than any before. */
    fun note(beaten: Int): Boolean { val further = runs > 0 && beaten > best; runs++; best = maxOf(best, beaten); return further }
    fun wipe() { best = 0; runs = 0; coins = 0; gear.fill(0); foes.fill(0); for (s in Stone.special) if (s !in Stone.known) open[s.ordinal] = 0 }
    companion object { fun price(s: Stone) = when (s) { Stone.JADE, Stone.THIEF -> 60; Stone.MIRROR, Stone.SEED -> 100; Stone.RAINBOW, Stone.SHADOW -> 160; else -> 0 } }
}
