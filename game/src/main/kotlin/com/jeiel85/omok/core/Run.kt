package com.jeiel85.omok.core

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Phase { /** I put a stone down. */ MINE, /** The other is to answer. */ THEIRS, /** The duel is won: something is to be chosen. */ WON, LOST }

sealed class Event {
    class Put(val at: Int, val side: Int, val kind: Stone) : Event()
    /** A stone goes: burst, carried off, swept or covered. */
    class Gone(val at: Int, val side: Int, val kind: Stone, val how: Gone.How) : Event() { enum class How { BURST, CARRIED, SWEPT, COVERED } }
    class Turned(val at: Int, val to: Int) : Event()
    class Moved(val from: Int, val to: Int, val side: Int) : Event()
    /** Rows are complete: how much they do, and why so much. */
    class Struck(val side: Int, val rows: List<Row>, val kinds: Map<Int, Stone>, val base: Int, val times: Int, val total: Int) : Event()
    class Hurt(val side: Int, val by: Int, val left: Int) : Event()
    /** Threes and fours were made at a place: spirit comes, and may be enough for another turn. */
    class Spirit(val at: Int, val by: Int, val now: Int, val full: Boolean) : Event()
    class Healed(val side: Int, val by: Int) : Event()
    class Trick(val foe: Foe, val at: List<Int>) : Event()
    /** The board was full: it is cleared. */
    class Cleared : Event()
    class Beaten(val foe: Foe) : Event(); class Lost : Event()
}

/** One climb: duels, one after another, with a pouch of stones that grows. Nothing here is drawn or heard: what happens is put into `events`. */
class Run(val seed: Int, private val gear: IntArray = IntArray(Gear.entries.size), val pool: List<Stone> = Stone.known) {
    private var rng = Random(seed)
    var board = Board(); private set
    /** All my stones; those still to be drawn; the three to choose from. */
    val pouch = ArrayList<Stone>()
    private val left = ArrayList<Stone>()
    val hand = ArrayList<Stone>()
    var phase = Phase.MINE; private set
    var life = 0; private set
    private fun g(x: Gear) = gear[x.ordinal]
    val most get() = Rules.LIFE + 3 * g(Gear.ROOT)
    var stage = 0; private set
    val foe get() = Foe.entries[stage % Foe.entries.size]
    val lap get() = stage / Foe.entries.size
    /** From the second lap on each has learned the trick of another besides its own: always the same one for the same climb and duel. */
    val aid get() = aid(stage)
    fun aid(at: Int): Foe? { if (at < Foe.entries.size) return null; val own = at % Foe.entries.size; val all = Foe.entries.filter { it != Foe.RABBIT && it.ordinal != own }; return all[Random(seed * 31 + at).nextInt(all.size)] }
    private fun can(f: Foe) = foe == f || aid == f
    var foeLife = 0; private set
    /** How many stones the other puts down in a turn: one more on every lap. */
    val foeMoves get() = foe.moves + lap
    val foeMost get() = foe.life + lap * 50 + lap * stage * 3
    /** Turns of the other in this duel. */
    var turn = 0; private set
    var streak = 0; private set
    var spirit = 0; private set
    /** Stones that I may still put down in this turn. */
    var moves = Rules.MOVES; private set
    var dealt = 0; private set
    var bestHit = 0; private set
    /** Where the dragon's cloud lies (its middle), or nowhere. */
    var cloud = -1; private set
    private var eaten = false
    var last = -1; private set
    val events = ArrayList<Event>()
    val lost get() = phase == Phase.LOST

    init { repeat(Rules.PLAIN) { pouch += Stone.PLAIN }; pouch += Stone.TWICE; pouch += Stone.BOMB; pouch += Stone.FIRE; repeat(g(Gear.PACK)) { pouch += pool.random(rng) }; life = most; meet() }
    private fun meet() { board = Board(); turn = 0; streak = 0; spirit = g(Gear.INCENSE); moves = Rules.MOVES; cloud = -1; eaten = false; last = -1; foeLife = foeMost; left.clear(); hand.clear(); repeat(Rules.HAND) { draw() }; phase = Phase.MINE; if (can(Foe.SAGE)) { put(N * N / 2, FOE, Stone.PLAIN) } }
    /** Straight to a certain duel (for tests and pictures). */
    fun skip(to: Int) { stage = to; meet(); events.clear() }
    private fun draw() { if (left.isEmpty()) { left += pouch; left.shuffle(rng); for (h in hand) left.remove(h) }; if (left.isEmpty()) hand += Stone.PLAIN else hand += left.removeAt(left.size - 1) }
    private val N = Board.N

    // ---- My turn
    fun can(slot: Int, at: Int) = phase == Phase.MINE && slot in hand.indices && at in 0 until N * N && (board.side[at] == NONE || hand[slot] == Stone.SHADOW && board.side[at] == FOE)
    /** Whether the haetae will eat what the next stone can do. */
    val hungry get() = can(Foe.HAETAE) && !eaten
    fun place(slot: Int, at: Int): Boolean {
        if (!can(slot, at)) return false
        val what = hand.removeAt(slot); draw(); moves--
        if (board.side[at] == FOE) gone(at, Event.Gone.How.COVERED)
        val dull = what != Stone.PLAIN && hungry; if (can(Foe.HAETAE) && what != Stone.PLAIN) { eaten = !eaten; if (dull) events += Event.Trick(Foe.HAETAE, listOf(at)) }
        put(at, ME, if (dull) Stone.PLAIN else what)
        if (!dull) when (what) {
            Stone.TWICE -> moves++
            Stone.BOMB -> for (q in Board.beside(at)) if (board.side[q] == FOE || board.side[q] == LEAF) gone(q, Event.Gone.How.BURST)
            Stone.THIEF -> Board.around(at).filter { board.side[it] == FOE }.maxByOrNull { board.worth(it, ME) + board.worth(it, FOE) }?.let { turn(it, ME) }
            Stone.WIND -> for (q in Board.around(at)) if (board.side[q] == FOE) { val dx = q % N - at % N; val dy = q / N - at / N; val x = q % N + dx; val y = q / N + dy; if (!Board.inside(x, y)) gone(q, Event.Gone.How.SWEPT) else if (board.side[y * N + x] == NONE) { board.put(y * N + x, FOE); board.take(q); events += Event.Moved(q, y * N + x, FOE) } }
            Stone.MIRROR -> { val q = N * N - 1 - at; if (board.side[q] == NONE) put(q, ME, Stone.PLAIN) }
            else -> Unit
        }
        if (board.side[at] == ME) { val by = board.reach(at).sumOf { if (it == 4) Rules.FOUR else if (it == 3) Rules.THREE else 0 }; if (by > 0) { spirit += by; val full = spirit >= Rules.SPIRIT; if (full) { spirit -= Rules.SPIRIT; moves++ }; spirit = min(spirit, Rules.SPIRIT); events += Event.Spirit(at, by, spirit, full) } }
        settle(); if (phase == Phase.MINE && moves <= 0) phase = Phase.THEIRS
        return true
    }
    private fun put(at: Int, who: Int, what: Stone) { board.put(at, who, what); last = at; events += Event.Put(at, who, what) }
    private fun gone(at: Int, how: Event.Gone.How) { events += Event.Gone(at, board.side[at], board.kind[at], how); board.take(at) }
    private fun turn(at: Int, to: Int) { board.put(at, to); events += Event.Turned(at, to) }

    /** Rows that are complete burst and hit; then it is seen whether somebody has fallen or the board is full. */
    private fun settle() {
        for (who in intArrayOf(ME, FOE)) {
            val rows = board.rows(who); if (rows.isEmpty()) continue
            val all = rows.flatMap { it.at }.distinct(); val kinds = all.associateWith { board.kind[it] }; var base = rows.sumOf { Rules.strike(it.at.size) }; var times = rows.size
            if (who == ME) { base += kinds.values.count { it == Stone.FIRE } * Rules.FIRE + min(Rules.MOST_STREAK, streak) * Rules.STREAK; repeat(kinds.values.count { it == Stone.GOLD }) { times *= 2 } } else base = foe.hit * rows.size + lap * 2
            var total = base * times; if (who == ME && can(Foe.TURTLE)) total = max(1, total - 3)
            events += Event.Struck(who, rows, kinds, base, times, total); for (q in all) board.take(q)
            if (who == ME) { streak++; dealt += total; bestHit = max(bestHit, total); foeLife = max(0, foeLife - total); events += Event.Hurt(FOE, total, foeLife); val j = kinds.values.count { it == Stone.JADE } * Rules.JADE; if (j > 0) heal(j) }
            else { streak = 0; life = max(0, life - total); events += Event.Hurt(ME, total, life) }
            if (foeLife <= 0) { phase = Phase.WON; events += Event.Beaten(foe); return }
            if (life <= 0) { phase = Phase.LOST; events += Event.Lost(); return }
        }
        if (board.full) { events += Event.Cleared(); board = Board() }
    }
    private fun heal(n: Int) { val by = min(n, most - life); if (by > 0) { life += by; events += Event.Healed(ME, by) } }

    // ---- The other's turn
    fun answer() {
        if (phase != Phase.THEIRS) return
        phase = Phase.MINE; moves = Rules.MOVES; turn++; val now = listOfNotNull(foe, aid).filter { it.every > 0 && turn % it.every == 0 }
        for (f in now) when (f) {
            Foe.TOAD -> board.near().filter { board.worth(it, ME) < Board.FIVE && board.worth(it, FOE) < Board.FIVE }.takeIf { it.isNotEmpty() && board.side.count { s -> s == LEAF } < 6 }?.let { val q = it.random(rng); board.put(q, LEAF); events += Event.Trick(f, listOf(q)) }
            Foe.MAGPIE -> mine().maxByOrNull { board.worth(it, ME) + rng.nextInt(20) }?.let { events += Event.Trick(f, listOf(it)); gone(it, Event.Gone.How.CARRIED) }
            Foe.DEER -> if (foeLife < foeMost) { val by = min(3, foeMost - foeLife); foeLife += by; events += Event.Trick(f, emptyList()); events += Event.Healed(FOE, by) }
            Foe.FOX -> mine().filter { q -> Board.around(q).any { board.side[it] == FOE } }.randomOrNull(rng)?.let { events += Event.Trick(f, listOf(it)); turn(it, FOE) }
            Foe.GOBLIN -> { val y = (0 until N).maxBy { y -> (0 until N).count { board.side[y * N + it] == ME } * 10 + rng.nextInt(9) }; val l = (0 until N).map { y * N + it }; events += Event.Trick(f, l); for (q in l) if (board.side[q] != NONE) gone(q, Event.Gone.How.SWEPT) }
            Foe.DRAGON -> { cloud = (1 + rng.nextInt(N - 2)) * N + 1 + rng.nextInt(N - 2); events += Event.Trick(f, listOf(cloud)) }
            else -> Unit
        }
        settle(); if (phase != Phase.MINE) return
        repeat(foeMoves + if (Foe.TIGER in now) 1 else 0) { k -> if (phase == Phase.MINE) { if (k == foeMoves) events += Event.Trick(Foe.TIGER, emptyList()); board.near().ifEmpty { null }?.let { put(think(it), FOE, Stone.PLAIN); settle() } } }
        if (phase != Phase.MINE) return
        for (q in 0 until N * N) if (board.side[q] == ME && board.kind[q] == Stone.SEED) { board.kind[q] = Stone.PLAIN; Board.around(q).filter { board.side[it] == NONE }.maxByOrNull { board.worth(it, ME) + rng.nextInt(9) }?.let { put(it, ME, Stone.PLAIN) } }
        settle()
    }
    private fun mine() = (0 until N * N).filter { board.side[it] == ME }
    /** Where the other puts its stone: it wants its own row and is in the way of mine, unless it overlooks that. */
    private fun think(places: List<Int>): Int {
        val wit = min(.99f, foe.wit + lap * .05f); val sees = rng.nextFloat() < wit; val sharp = rng.nextFloat() < wit + .35f
        return places.maxBy { q -> val own = board.worth(q, FOE); val mine = board.worth(q, ME); (if (own >= Board.FIVE && !sharp) own / 200 else own) * 1.05f + (if (sees) mine.toFloat() else min(mine, 150) * .5f) + rng.nextInt(12) }
    }

    /** The run as it stands, as one line: what is left of it when the system closes the game. The rules decide everything at once, so it can be written at any time. (The board: whose, then which kind, a letter for each place.) */
    val line: String get() = (listOf(1, seed, stage, phase.ordinal, life, foeLife, turn, streak, spirit, moves, dealt, bestHit, cloud, if (eaten) 1 else 0, last, board.side.joinToString(""), board.kind.joinToString("") { "${'a' + it.ordinal}" }) + listOf(pouch, left, hand, pool).map { l -> l.joinToString("") { "${'a' + it.ordinal}" } } + gear.joinToString(",")).joinToString(";")

    // ---- After a duel
    fun offers(): List<Stone> { val all = pool.shuffled(rng); return all.take(Rules.OFFERS) }
    fun add(s: Stone) { pouch += s }
    val plain get() = pouch.count { it == Stone.PLAIN }
    fun drop(): Boolean = plain > 2 && pouch.remove(Stone.PLAIN)
    val tea get() = Rules.TEA + 2 * g(Gear.GOURD)
    fun drink() = heal(tea)
    fun next() { if (phase != Phase.WON) return; heal(Rules.REST + g(Gear.MAT)); stage++; meet() }
    /** Up again, with half of one's life; the board is empty. */
    fun revive() { if (phase != Phase.LOST) return; life = most / 2; board = Board(); streak = 0; cloud = -1; moves = Rules.MOVES; phase = Phase.MINE }

    fun copy(): Run { val c = Run(seed, gear, pool); c.rng = Random(rng.nextInt()); c.board = board.copy(); c.pouch.clear(); c.pouch += pouch; c.left.clear(); c.left += left; c.hand.clear(); c.hand += hand; c.phase = phase; c.life = life; c.stage = stage; c.foeLife = foeLife; c.turn = turn; c.streak = streak; c.spirit = spirit; c.moves = moves; c.dealt = dealt; c.bestHit = bestHit; c.cloud = cloud; c.eaten = eaten; c.last = last; c.events.clear(); return c }

    companion object {
        /** The run that wrote this line; null where the line makes no sense. */
        fun read(line: String): Run? {
            val p = line.split(";"); if (p.size != 22 || p[0] != "1") return null
            val n = p.subList(0, 15).map { it.toIntOrNull() ?: return null }; val phase = Phase.entries.getOrNull(n[3]) ?: return null; val all = Board.N * Board.N
            if (n[2] !in 0..9999 || n.subList(4, 12).any { it < 0 } || n[8] > Rules.SPIRIT || n[9] > 99 || n[12] !in -1 until all || n[13] !in 0..1 || n[14] !in -1 until all) return null
            fun stones(s: String): List<Stone>? = s.map { Stone.entries.getOrNull(it - 'a') ?: return null }
            val side = p[15].map { it - '0' }; val kind = stones(p[16]) ?: return null; if (side.size != all || kind.size != all || side.any { it !in NONE..LEAF } || side.none { it == NONE }) return null
            val pouch = stones(p[17]) ?: return null; val left = stones(p[18]) ?: return null; val hand = stones(p[19]) ?: return null; val pool = stones(p[20])?.ifEmpty { null } ?: return null; if (hand.size != Rules.HAND || pouch.isEmpty() || pouch.size > 9999) return null
            val gear = p[21].split(",").map { it.toIntOrNull() ?: -1 }; if (gear.size != Gear.entries.size || Gear.entries.any { gear[it.ordinal] !in 0..it.most }) return null
            val r = Run(n[1], gear.toIntArray(), pool); if (n[4] > r.most || (n[4] == 0) != (phase == Phase.LOST) || (n[5] == 0) != (phase == Phase.WON) || phase == Phase.MINE && n[9] == 0) return null
            // (Dice of its own from here on, the same every time this line is read.)
            r.rng = Random(line.hashCode()); r.stage = n[2]; r.phase = phase; r.life = n[4]; r.foeLife = n[5]; r.turn = n[6]; r.streak = n[7]; r.spirit = n[8]; r.moves = n[9]; r.dealt = n[10]; r.bestHit = n[11]; r.cloud = n[12]; r.eaten = n[13] == 1; r.last = n[14]
            r.board = Board(side.toIntArray(), kind.toTypedArray()); r.pouch.clear(); r.pouch += pouch; r.left.clear(); r.left += left; r.hand.clear(); r.hand += hand; r.events.clear(); return r
        }
    }
}
