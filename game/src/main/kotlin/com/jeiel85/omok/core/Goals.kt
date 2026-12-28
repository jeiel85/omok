package com.jeiel85.omok.core

import kotlin.math.max

/** How a goal is counted: over all runs, anew in every run, or as the most there was at a time. */
enum class Sort { ALL, RUN, ONCE }

/** Things to try, the easy ones first. Later ones ask for what one would not do by oneself. */
enum class Goal(val sort: Sort, val need: Int, val pay: Int) {
    /** Rows of five or more. */ ROWS_3(Sort.ALL, 3, 30), /** Beaten one after another. */ BEAT_2(Sort.RUN, 2, 30), /** With one blow. */ HIT_8(Sort.ONCE, 8, 30),
    /** Spirit was full: one stone more. */ SPIRIT_3(Sort.ALL, 3, 30), /** Stones that can do something. */ KNACK_10(Sort.ALL, 10, 30), /** Rows without being hit in between. */ STREAK_4(Sort.ONCE, 4, 40),
    /** Burst by a bomb. */ BOMB_6(Sort.ALL, 6, 40), BEAT_4(Sort.RUN, 4, 40), /** Beaten without being hit. */ CLEAN_3(Sort.ALL, 3, 50),
    /** Rows with a stone of fire. */ FIRE_10(Sort.ALL, 10, 50), /** Two rows with one stone. */ DOUBLE_1(Sort.ALL, 1, 60), BEAT_6(Sort.RUN, 6, 60),
    /** Rows with a golden stone. */ GOLD_10(Sort.ALL, 10, 60), /** Rows of six or more. */ LONG_2(Sort.ALL, 2, 60), HIT_20(Sort.ONCE, 20, 60),
    /** Pushed away by the wind. */ PUSH_12(Sort.ALL, 12, 60), /** Beaten within three turns. */ QUICK_2(Sort.ALL, 2, 70), BEAT_8(Sort.RUN, 8, 80),
    /** Plain stones thrown out. */ THIN_3(Sort.RUN, 3, 70), /** New stones bought at home. */ STONES_3(Sort.ONCE, 3, 90), HIT_40(Sort.ONCE, 40, 90),
    DOUBLE_10(Sort.ALL, 10, 90), /** All blows together. */ DEALT_300(Sort.RUN, 300, 90), STREAK_9(Sort.ONCE, 9, 100), /** The tiger, without being hit. */ TIGER_1(Sort.ALL, 1, 110),
    BEAT_10(Sort.RUN, 10, 110), HIT_80(Sort.ONCE, 80, 120), /** Three rows with one stone. */ TRIPLE_1(Sort.ALL, 1, 130), /** Everybody up to the mountain spirit. */ BEAT_11(Sort.RUN, 11, 150), DEALT_900(Sort.RUN, 900, 200)
}

/** Three goals at a time. What is done stays in its place until the next run begins (or `turn`). It is written as one line: `1;done (0 or 1),…;the open ones (-1: none left);how far each is (-1: no more in this run)`. */
class Goals(line: String = "") {
    private val done = IntArray(Goal.entries.size)
    private val open = IntArray(OPEN) { it }
    private val count = IntArray(OPEN)
    /** Done since this was last looked at. */
    val fresh = ArrayDeque<Goal>()

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, within: IntRange) = s.split(",").map { it.toIntOrNull() ?: -9 }.takeIf { it.size == n && it.all { v -> v in within } }
        if (p.size == 4 && p[0] == "1") {
            val d = numbers(p[1], done.size, 0..1); val o = numbers(p[2], OPEN, -1 until done.size); val c = numbers(p[3], OPEN, -1..Int.MAX_VALUE)
            // (All or nothing: a line that makes no sense is not half believed.)
            if (d != null && o != null && c != null && o.filter { it >= 0 }.let { it.toSet().size == it.size }) { d.forEachIndexed { i, v -> done[i] = v }; o.forEachIndexed { i, v -> open[i] = v }; c.forEachIndexed { i, v -> count[i] = v }; if (o.any { it < 0 }) turn() }
        }
    }
    val line get() = "1;${done.joinToString(",")};${open.joinToString(",")};${count.joinToString(",")}"
    operator fun get(slot: Int): Goal? = open[slot].takeIf { it >= 0 }?.let { Goal.entries[it] }
    /** How far the one in this place is; -1: no more in this run. */
    fun far(slot: Int) = count[slot]
    fun has(g: Goal) = done[g.ordinal] == 1
    val finished get() = done.sum()
    val all get() = finished == done.size

    private fun set(g: Goal, to: (Int) -> Int) {
        val i = open.indexOf(g.ordinal); if (i < 0 || has(g) || count[i] < 0) return
        count[i] = to(count[i]).coerceAtMost(g.need); if (count[i] >= g.need) { done[g.ordinal] = 1; fresh += g }
    }
    fun add(g: Goal, n: Int = 1) = set(g) { it + n }
    fun top(g: Goal, n: Int) = set(g) { max(it, n) }
    /** It cannot be done in this run any more. */
    fun fail(g: Goal) { val i = open.indexOf(g.ordinal); if (i >= 0 && !has(g)) count[i] = -1 }
    /** A run begins. */
    fun begin() { turn(); for (i in open.indices) if (this[i]?.sort == Sort.RUN) count[i] = 0 }
    /** The next ones take the place of those that are done. Says which places changed. */
    fun turn(): List<Int> = open.indices.filter { i -> open[i] < 0 || done[open[i]] == 1 }.filter { i -> val was = open[i]; open[i] = done.indices.firstOrNull { done[it] == 0 && it !in open } ?: -1; count[i] = 0; open[i] != was }
    /** Lets one be, without its coins. */
    fun skip(slot: Int) { val g = this[slot] ?: return; done[g.ordinal] = 1; turn() }
    fun wipe() { done.fill(0); count.fill(0); for (i in open.indices) open[i] = i; fresh.clear() }
    companion object { const val OPEN = 3 }
}

/** Looks on while a climb goes on, and counts what the goals ask for. */
class Watch(private val goals: Goals, private val run: Run) {
    /** Whether I was hit in this duel (not known of one that was read from its line: then it counts as hit). */
    private var hurt = run.turn > 0
    fun see(e: Event) {
        when (e) {
            is Event.Put -> { if (e.side == ME && e.kind != Stone.PLAIN) goals.add(Goal.KNACK_10); goals.top(Goal.THIN_3, Rules.PLAIN - run.plain) }
            is Event.Gone -> if (e.side == FOE && e.how == Event.Gone.How.BURST) goals.add(Goal.BOMB_6)
            is Event.Moved -> if (e.side == FOE) goals.add(Goal.PUSH_12)
            is Event.Spirit -> if (e.full) goals.add(Goal.SPIRIT_3)
            is Event.Struck -> if (e.side == ME) {
                goals.add(Goal.ROWS_3, e.rows.size); for (g in listOf(Goal.HIT_8, Goal.HIT_20, Goal.HIT_40, Goal.HIT_80)) goals.top(g, e.total); for (g in listOf(Goal.DEALT_300, Goal.DEALT_900)) goals.top(g, run.dealt); for (g in listOf(Goal.STREAK_4, Goal.STREAK_9)) goals.top(g, run.streak)
                if (e.rows.size >= 2) { goals.add(Goal.DOUBLE_1); goals.add(Goal.DOUBLE_10) }; if (e.rows.size >= 3) goals.add(Goal.TRIPLE_1); goals.add(Goal.LONG_2, e.rows.count { it.at.size >= 6 })
                goals.add(Goal.FIRE_10, e.rows.count { r -> r.at.any { e.kinds[it] == Stone.FIRE } }); goals.add(Goal.GOLD_10, e.rows.count { r -> r.at.any { e.kinds[it] == Stone.GOLD } })
            }
            is Event.Hurt -> if (e.side == ME) hurt = true
            is Event.Beaten -> {
                for (g in listOf(Goal.BEAT_2, Goal.BEAT_4, Goal.BEAT_6, Goal.BEAT_8, Goal.BEAT_10, Goal.BEAT_11)) goals.top(g, run.stage + 1)
                if (run.turn < QUICK) goals.add(Goal.QUICK_2); if (!hurt) { goals.add(Goal.CLEAN_3); if (e.foe == Foe.TIGER) goals.add(Goal.TIGER_1) }; hurt = false
            }
            else -> Unit
        }
    }
    companion object { const val QUICK = 3 }
}
