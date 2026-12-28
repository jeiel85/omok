package com.jeiel85.omok.core

import kotlin.random.Random

/** Plays by itself, to see how hard the climb is and whether thinking matters. */
enum class Bot { /** Puts stones beside others. */ MASH, /** Builds its own row, sees the other's four mostly. */ CASUAL, /** Looks at what every stone in the hand does everywhere. */ SKILLED }

class Played(val stage: Int, val moves: Int, val dealt: Int, val best: Int, /** Moves for each duel. */ val each: List<Int>, val hits: Int, val hurt: Int)

private fun good(b: Board, at: Int, see: Boolean): Float { val own = b.worth(at, ME); val his = b.worth(at, FOE); return own * 1.1f + if (see) his.toFloat() else minOf(his, 200) * .5f }
fun choose(bot: Bot, run: Run, rng: Random): Pair<Int, Int> {
    val b = run.board; val near = b.near()
    if (bot == Bot.MASH) return rng.nextInt(run.hand.size) to near.random(rng)
    val see = rng.nextFloat() < if (bot == Bot.CASUAL) .75f else .98f
    if (bot == Bot.CASUAL) { val at = near.maxBy { good(b, it, see) + rng.nextInt(60) }; return rng.nextInt(run.hand.size) to at }
    var top = Float.NEGATIVE_INFINITY; var pick = 0 to near.first(); val places = near.sortedByDescending { good(b, it, true) }.take(9)
    for (slot in run.hand.indices) { if (run.hand.indexOf(run.hand[slot]) < slot) continue
        val here = if (run.hand[slot] == Stone.SHADOW) places + (0 until Board.N * Board.N).filter { b.side[it] == FOE } else places
        for (at in here) { val c = run.copy(); if (!c.place(slot, at)) continue
            val done = (run.foeLife - c.foeLife) * 900f; val nb = c.board; val e = nb.near(); val threat = e.maxOfOrNull { nb.worth(it, FOE) } ?: 0; val mine = e.map { nb.worth(it, ME) }.sortedDescending().take(2).sum()
            val worth = done + mine * .5f - (if (threat >= Board.FIVE && c.phase == Phase.THEIRS) 60_000f else threat * .9f) + (if (c.phase == Phase.MINE) 500f else c.spirit * 60f) - (if (run.hand[slot] != Stone.PLAIN && done == 0f) 120f else 0f) + (if (c.phase == Phase.WON) 1e6f else 0f)
            if (worth > top) { top = worth; pick = slot to at } } }
    return pick
}
fun play(bot: Bot, seed: Int, most: Int = 33, pool: List<Stone> = Stone.known, goals: Goals? = null): Played {
    val rng = Random(seed); val run = Run(seed, pool = pool); val watch = goals?.let { it.begin(); Watch(it, run) }; var moves = 0; val each = ArrayList<Int>(); var had = 0; var hits = 0; var hurt = 0
    while (!run.lost && run.stage < most) {
        when (run.phase) {
            Phase.MINE -> { val (s, at) = choose(bot, run, rng); check(run.place(s, at)) { "$bot cannot put ${run.hand} at $at" }; moves++ }
            Phase.THEIRS -> run.answer()
            Phase.WON -> { each += moves - had; had = moves; val o = run.offers(); if (bot == Bot.SKILLED && run.life < run.most / 2) run.drink() else if (bot != Bot.MASH && run.stage % 3 == 2) run.drop() else run.add(o.random(rng)); run.next() }
            Phase.LOST -> Unit
        }
        for (e in run.events) { watch?.see(e); if (e is Event.Struck) { if (e.side == ME) hits++ else hurt++ } }; run.events.clear()
        check(moves < 5000) { "a duel without end: $bot seed $seed stage ${run.stage}" }
    }
    return Played(run.stage, moves, run.dealt, run.bestHit, each, hits, hurt)
}

/** One who plays run after run and tries for the goals. `then` is told after each: the run, the goals and the minutes gone by. */
fun career(bot: Bot, seed: Int, runs: Int, then: (Int, Goals, Double) -> Unit) { val goals = Goals(); val save = Save(); var t = 0.0; repeat(runs) { t += one(bot, seed * 1009 + it, goals, save) / 60; goals.fresh.clear(); then(it, goals, t) } }
/** How many are done after each run, the minutes, and for how many runs each goal stood open. */
fun pace(runs: Int, who: Int = 5, bots: List<Pair<Bot, Int>> = listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4)) {
    for ((bot, many) in bots) {
        val done = Array(many) { IntArray(who) }; val min = DoubleArray(many); val open = IntArray(Goal.entries.size)
        (0 until who).toList().parallelStream().forEach { w -> val seen = IntArray(Goal.entries.size); career(bot, w + 1, many) { n, g, t -> done[n][w] = g.finished; synchronized(min) { min[n] += t / who }; for (i in 0 until Goals.OPEN) g[i]?.let { seen[it.ordinal]++ } }; synchronized(open) { seen.forEachIndexed { i, v -> open[i] += v } } }
        println("$bot, goals done after a run: " + done.indices.filter { it < 5 || it % 5 == 4 }.joinToString("  ") { "${it + 1}: ${done[it].sorted()[who / 2]} (%.0f min)".format(min[it]) }); println("   runs each stood open: " + Goal.entries.joinToString(" ") { "$it %.1f".format(open[it.ordinal].toFloat() / who) })
    }
}
/** One climb of a bot that also tries for the goals; about how many seconds a person takes for it. */
private fun one(bot: Bot, seed: Int, goals: Goals, save: Save): Double { goals.top(Goal.STONES_3, save.runs / 5); val p = play(bot, seed, 22, goals = goals); save.note(p.stage); return p.moves * 3.2 + p.stage * 6 }

/** ./gradlew :game:balance -Pruns=40 */
fun main(args: Array<String>) = pace(args.firstOrNull()?.toInt() ?: 40)
