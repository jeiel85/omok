package com.jeiel85.omok.view

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import com.jeiel85.omok.core.Board
import com.jeiel85.omok.core.Event
import com.jeiel85.omok.core.FOE
import com.jeiel85.omok.core.Foe
import com.jeiel85.omok.core.LEAF
import com.jeiel85.omok.core.ME
import com.jeiel85.omok.core.NONE
import com.jeiel85.omok.core.Phase
import com.jeiel85.omok.core.Rules
import com.jeiel85.omok.core.Run
import com.jeiel85.omok.core.Stone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The duel as it is seen, heard and felt: the other behind the board, the stones, the girl with her three stones below. What happened (`run.events`) is shown one thing after another; only then does the next turn begin. */
class Table(private val kit: Kit, private val ui: Ui, private val feel: Feel, val run: Run) {
    private val bits = Bits(kit); private val dice = Random(4); private val n = Board.N
    var time = 0f; private set
    private var shake = 0f; private var flash = 0f; private var stop = 0f
    // Where the board is: its left and lower edge, its width, and how far two places are apart.
    private var bx = 0f; private var by = 0f; private var bw = 9f; private var s = 1f
    private fun gx(at: Int) = bx + s * (.8f + at % n)
    private fun gy(at: Int) = by + s * (.8f + at / n)

    /** A stone as it is seen now. */
    private class Disc(var kind: Stone, var side: Int, var x: Float, var y: Float) { var age = 0f; var flip = 1f; var glow = 0f; var tx = x; var ty = y }
    private val discs = HashMap<Int, Disc>()
    /** A stone in the air. */
    private class Flight(val disc: Disc, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val long: Float, val bow: Float, val late: Float, val then: () -> Unit) { var age = 0f }
    private val flights = ArrayList<Flight>()
    /** What is still to be shown: each does something and says how long to wait before the next. */
    private val todo = ArrayDeque<() -> Float>(); private var wait = 0f; private var think = 0f
    private var foeLife = run.foeLife.toFloat(); private var life = run.life.toFloat(); private var foeShown = foeLife; private var lifeShown = life; private var spirit = run.spirit; private var spiritPop = 0f
    private var ouch = 0f; private var hurt = 0f; private var hop = 0f; private var fallen = 0f; private var falling = false; private var intro = 0f
    private var sign = ""; private var signFor = 0f; private var cloud = run.cloud; private var shownCloud = 0f
    /** The stone in the hand that is to be put down, and where the finger is. */
    var slot = 0; private set
    var aim = -1; private set
    private var forecast = 0; private var told = false
    /** Places where one more stone makes five: the other's and mine. */
    private var danger = emptyList<Int>(); private var chance = emptyList<Int>()
    /** Seconds since the duel was won or lost and all of it had been shown. */
    var done = 0f; private set
    /** Whether the player has played before: then nothing is explained. */
    var taught = true
    private var turns = 0
    val busy get() = wait > 0f || todo.isNotEmpty() || flights.isNotEmpty()

    init { meet() }
    /** A duel begins. */
    fun meet() { discs.clear(); todo.clear(); flights.clear(); wait = .9f; intro = 0f; fallen = 0f; falling = false; done = 0f; slot = 0; aim = -1; cloud = run.cloud; foeLife = run.foeLife.toFloat(); foeShown = 0f; life = run.life.toFloat(); spirit = run.spirit; sync(); feel.sound("trick", .6f, .9f) }
    /** The board as it is, without a story (at the beginning, and after getting up again). */
    private fun sync() { discs.clear(); for (q in 0 until n * n) if (run.board.side[q] != NONE) discs[q] = Disc(run.board.kind[q], run.board.side[q], gx(q), gy(q)); look() }
    fun again() { life = run.life.toFloat(); done = 0f; wait = .3f; cloud = run.cloud; sync() }
    /** Tea was drunk between two duels. */
    fun sip() { life = run.life.toFloat() }
    private fun look() { danger = emptyList(); chance = emptyList(); if (run.phase != Phase.MINE) return; val near = run.board.near(); danger = near.filter { run.board.worth(it, FOE) >= Board.FIVE }; chance = near.filter { run.board.worth(it, ME) >= Board.FIVE } }

    // ---- The finger
    fun choose(i: Int) { slot = i; feel.sound("button", .5f, 1.2f); feel.knock(6, .2f) }
    private fun near(x: Float, y: Float): Int { val i = Math.round((x - bx) / s - .8f); val j = Math.round((y - by) / s - .8f); return if (i in -1..n && j in -1..n && x > bx - .3f && x < bx + bw + .3f && y > by - .2f && y < by + bw + .4f) j.coerceIn(0, n - 1) * n + i.coerceIn(0, n - 1) else -1 }
    fun point(x: Float, y: Float) {
        val a = if (busy || run.phase != Phase.MINE) -1 else near(x, y); if (a == aim) return
        aim = a; forecast = 0; if (a >= 0) { feel.knock(5, .15f); if (run.can(slot, a)) { val c = run.copy(); c.place(slot, a); forecast = c.events.filterIsInstance<Event.Struck>().filter { it.side == ME }.sumOf { it.total } } }
    }
    fun let() { val a = aim; aim = -1; if (a < 0 || busy) return; if (!run.can(slot, a)) { feel.sound("turn", .4f, .7f); return }; put(slot, a) }
    /** Puts a stone of the hand down. */
    fun put(i: Int, at: Int): Boolean { if (busy || !run.place(i, at)) return false; turns++; slot = 0; danger = emptyList(); chance = emptyList(); tell(); return true }
    fun forget() { aim = -1 }

    // ---- What happened, one thing after another
    /** Whoever else wants to know what happens (the goals). */
    var seen: (Event) -> Unit = {}
    private fun tell() { for (e in run.events) { seen(e); todo += { show(e) } }; run.events.clear() }
    private fun faceX() = ui.w * .33f
    private fun faceY() = by + bw + (ui.high - by - bw) * .42f
    private fun heroX() = 1.45f
    private fun heroY() = by - 3f
    private fun first(vararg what: () -> Float) { for (w in what.reversed()) todo.addFirst(w) }
    private fun note(i: Int): Float { val steps = intArrayOf(0, 2, 5, 7, 9); return Math.pow(2.0, (steps[i % 5] + 12 * (i / 5)) / 12.0).toFloat() * .5f }

    private fun show(e: Event): Float {
        when (e) {
            is Event.Put -> { discs[e.at] = Disc(e.kind, e.side, gx(e.at), gy(e.at)); feel.sound("place", if (e.side == ME) .9f else .75f, (if (e.side == ME) 1f else .86f) + dice.nextFloat() * .06f); feel.knock(if (e.side == ME) 16 else 10, .5f); shake = max(shake, .07f); bits.dust(gx(e.at), gy(e.at), 3, 1.6f, Ink.PAPER, .8f); if (e.side == FOE) hop = 1f; return if (e.side == ME) .14f else .32f }
            is Event.Gone -> {
                val d = discs.remove(e.at) ?: return 0f; val x = gx(e.at); val y = gy(e.at)
                when (e.how) {
                    Event.Gone.How.BURST -> { bits.splinters(x, y, 9, 7f, if (d.side == LEAF) Ink.GREEN else Ink.PAPER, 1.3f); feel.sound("burst", .8f, .9f + dice.nextFloat() * .2f); feel.knock(30, .8f); shake = max(shake, .2f) }
                    Event.Gone.How.CARRIED -> { flights += Flight(d, x, y, faceX(), faceY(), .5f, 1.6f, 0f) {}; feel.sound("fly", .7f, .8f) }
                    Event.Gone.How.SWEPT -> { val left = dice.nextBoolean(); flights += Flight(d, x, y, if (left) -2f else ui.w + 2f, y + dice.nextFloat() * 2f, .45f, .8f, dice.nextFloat() * .1f) {}; feel.sound("fly", .4f, .7f + dice.nextFloat() * .2f) }
                    Event.Gone.How.COVERED -> { bits.dust(x, y, 6, 2f, Ink.PAPER) }
                }
                return .06f
            }
            is Event.Turned -> { discs[e.at]?.let { it.side = e.to; it.kind = Stone.PLAIN; it.flip = -1f }; feel.sound("turn", .8f, if (e.to == ME) 1.2f else .9f); return .32f }
            is Event.Moved -> { discs.remove(e.from)?.let { it.tx = gx(e.to); it.ty = gy(e.to); discs[e.to] = it }; feel.sound("turn", .4f, 1.5f); return .05f }
            is Event.Spirit -> {
                spiritPop = 1f; feel.sound("spirit", .5f, note(e.now)); bits.word("+${e.by}", gx(e.at), gy(e.at) + .7f, .5f, SPIRIT, .7f); spirit = if (e.full) Rules.SPIRIT else e.now
                if (e.full) { first({ feel.sound("more"); feel.knock(60, .8f); bits.word("한 알 더", ui.w / 2, by + bw * .5f, 1.1f, SPIRIT, 1f); spirit = e.now; .35f }); return .18f }
                return .1f
            }
            is Event.Struck -> { strike(e); return .02f }
            is Event.Hurt -> {
                val mine = e.side == ME; val big = !mine && e.by >= 12; val x = if (mine) heroX() + 1f else faceX(); val y = if (mine) heroY() + 1.4f else faceY() + .6f
                if (mine) { life = e.left.toFloat(); hurt = .7f } else { foeLife = e.left.toFloat(); ouch = .75f }
                feel.sound(if (mine) "hurt" else "hit", 1f, if (big) .85f else 1f); feel.knock(if (big) 180 else 90, 1f); shake = max(shake, if (big) .75f else .45f); if (big) { stop = .09f; flash = .5f; bits.strips(ui.w / 2, by + bw * .7f, 26, 3.6f, 13f) }
                bits.word("${e.by}", x + .9f, y + .4f, if (big) 2f else 1.35f, if (mine) Ink.RED else Ink.GOLD, 1f); bits.splinters(x, y, if (big) 22 else 12, 9f, if (mine) Ink.PAPER else Ink.NIGHT, 1.4f)
                return .42f
            }
            is Event.Healed -> { if (e.side == ME) life += e.by else foeLife += e.by; val x = if (e.side == ME) heroX() + 1f else faceX() + 1f; bits.word("+${e.by}", x, (if (e.side == ME) heroY() else faceY()) + 1.2f, .8f, HEAL, .9f); feel.sound("spirit", .6f, 1.3f); return .25f }
            is Event.Trick -> { hop = 1.6f; sign = Words.act(e.foe); signFor = 1.2f; feel.sound("trick", .8f); if (e.foe == Foe.DRAGON) { cloud = e.at[0]; shownCloud = 0f } else if (e.foe == Foe.TOAD) for (q in e.at) discs[q] = Disc(Stone.PLAIN, LEAF, gx(q), gy(q)); return .5f }
            is Event.Cleared -> { for ((_, d) in discs) flights += Flight(d, d.x, d.y, d.x, -2f, .6f, .5f, dice.nextFloat() * .2f) {}; discs.clear(); sign = "판이 가득 차서 비웠어요"; signFor = 1.2f; feel.sound("fly"); return .7f }
            is Event.Beaten -> { falling = true; feel.sound("win"); feel.knock(120, .8f); bits.strips(ui.w / 2, by + bw * .6f, 46, 4f, 15f); return .7f }
            is Event.Lost -> { feel.sound("lost"); return .6f }
        }
    }
    /** The stones of a row light up one by one, then all of them fly at the other. */
    private fun strike(e: Event.Struck) {
        val all = e.rows.flatMap { it.at }.distinct(); val mine = e.side == ME; val steps = ArrayList<() -> Float>()
        for ((i, q) in all.withIndex()) steps += { discs[q]?.glow = 1f; feel.sound("note", .6f, note(min(i, 10))); feel.knock(8, .3f); bits.dust(gx(q), gy(q), 2, 2f, if (mine) Ink.GOLD else Ink.RED, .8f); if (mine) .062f else .05f }
        steps += {
            if (mine && e.times > 1) bits.word("× ${e.times}", ui.w / 2, by + bw * .55f, 1.3f, Ink.RED, .9f)
            val tx = if (mine) faceX() else heroX(); val ty = if (mine) faceY() else heroY() + .6f; feel.sound("fly", .9f)
            for ((i, q) in all.withIndex()) discs.remove(q)?.let { d -> d.glow = 1f; flights += Flight(d, gx(q), gy(q), tx + (dice.nextFloat() - .5f) * 1.2f, ty + (dice.nextFloat() - .5f) * 1.2f, .30f, (dice.nextFloat() - .3f) * 2.4f, i * .022f) { bits.splinters(tx, ty, 2, 7f, if (d.side == ME) Ink.NIGHT else Ink.PAPER) } }
            .30f + all.size * .022f
        }
        first(*steps.toTypedArray())
    }

    private fun lay() {
        // On a short screen the opponent and the hand give up some room, so that the board stays large.
        val tight = ((ui.w + 10.6f - ui.high + ui.low) / 1.9f).coerceIn(0f, 1f); val head = 5.4f - 1.1f * tight; val foot = 5.7f - .8f * tight; bw = min(ui.w - .5f, ui.high - ui.low - head - foot); bx = (ui.w - bw) / 2; val rest = ui.high - ui.low - head - foot - bw; by = ui.low + foot + rest * .35f; s = bw / (n + .6f)
    }
    fun step(dt: Float) {
        lay(); time += dt; intro = min(1f, intro + dt * 2.2f); if (stop > 0f) { stop -= dt; return }
        bits.step(dt); shake = max(0f, shake - dt * (1.2f + shake * 3f)); flash = max(0f, flash - dt * 2.4f); ouch = max(0f, ouch - dt); hurt = max(0f, hurt - dt); hop = max(0f, hop - dt * 4f); signFor = max(0f, signFor - dt); spiritPop = max(0f, spiritPop - dt * 4f); shownCloud = min(1f, shownCloud + dt * 2f); if (falling) fallen = min(1f, fallen + dt * 1.6f)
        foeShown += (foeLife - foeShown) * min(1f, dt * 7f); lifeShown += (life - lifeShown) * min(1f, dt * 7f)
        for ((q, d) in discs) { d.age += dt; d.flip = min(1f, d.flip + dt * 7f); d.tx = gx(q); d.ty = gy(q); d.x += (d.tx - d.x) * min(1f, dt * 14f); d.y += (d.ty - d.y) * min(1f, dt * 14f) }
        flights.removeAll { f -> f.age += dt; (f.age >= f.long + f.late).also { if (it) f.then() } }
        wait -= dt; while (wait <= 0f && todo.isNotEmpty()) wait = todo.removeFirst()()
        if (busy) return
        when (run.phase) {
            Phase.THEIRS -> { think += dt; if (think > .3f) { think = 0f; run.answer(); told = false; tell() } }
            Phase.WON, Phase.LOST -> done += dt
            Phase.MINE -> if (!told) { told = true; look() }
        }
    }

    // ---- What is seen
    fun draw() {
        lay(); val k = shake * shake * .5f; val jx = sin(time * 71f) * k; val jy = sin(time * 93f) * k; bx += jx; by += jy
        land(); face(); board(); hero(); fly(); bits.draw(); bits.words(ui.px); if (signFor > 0f) sign()
        if (flash > 0f) kit.box(0f, 0f, ui.w, ui.h, Ink.PAPER, flash * .3f)
    }
    private fun land() { val p = kit.picture("land${min(3, run.stage % Foe.entries.size / 3)}"); val z = max(ui.w / p.regionWidth, ui.h / p.regionHeight); kit.draw(p, ui.w / 2, ui.h / 2, p.regionWidth * z, p.regionHeight * z); kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .94f); kit.batch.draw(kit.fade, 0f, by + 3.6f, ui.w, -by - 3.6f) }

    private fun face() {
        val f = run.foe; val top = by + bw; val high = min(6.3f, ui.high - top + .7f); val p = kit.picture((if (ouch > 0f || falling) "foeh" else "foe") + f.ordinal); val z = high / p.regionHeight; val up = Interpolation.pow3Out.apply(intro); val bob = sin(time * 1.9f) * .05f
        val hit = if (ouch > 0f) sin(ouch * 38f) * ouch * .35f else 0f; val y = top - .25f + high / 2 * (2 * up - 1) + bob + sin(min(1f, hop) * MathUtils.PI) * .35f - fallen * fallen * 7f
        kit.draw(p, faceX() + hit, y, p.regionWidth * z, high, hit * 9f - fallen * 40f)
        // Its name, its life, its trick.
        val x = ui.w * .585f; val w = ui.w - x - .3f; val ty = top + (ui.high - top) * .46f; kit.draw(kit.picture("slab"), x + w / 2, ty, w + .4f, 3.9f, 0f, Ink.PAPER, up)
        if (up < .6f) return
        val l = x + .15f; ui.title(Words.name(f) + if (run.lap > 0) " ${run.lap + 1}" else "", l, ty + 1.22f, .82f, Ink.DARK, Align.left, within = w - .3f); val a = run.aid; if (a == null) lines(Words.trick(f), l, ty + .42f, .42f, Ink.BROWN, w - .3f) else { ui.words(Words.trick(f), l, ty + .56f, .37f, Ink.BROWN, Align.left, within = w - .3f); lines("${Words.name(a)}처럼 ${Words.trick(a)}", l, ty + .05f, .37f, Ink.RED, w - .3f) }
        bar(l, ty - .74f, w - .3f, foeShown, foeLife, run.foeMost.toFloat(), Ink.RED, forecast); ui.words("${(foeLife + .5f).toInt()}", l, ty - 1.3f, .46f, Ink.DARK, Align.left)
        val every = if (f.every > 0) f.every else run.aid?.every ?: 0; for (i in 0 until every) kit.draw(kit.disc, x + w - .4f - (every - 1 - i) * .36f, ty - 1.3f, .25f, .25f, 0f, if (i < run.turn % every) Ink.RED else Ink.ASH)
    }
    /** Words over two lines, broken at a space, if they do not fit on one. */
    private fun lines(t: String, x: Float, y: Float, size: Float, color: Color, w: Float) { if (t.length * size * .82f < w) { ui.words(t, x, y - .1f, size, color, Align.left); return }; val m = t.indices.filter { t[it] == ' ' }.minByOrNull { abs(it - t.length / 2) } ?: return; ui.words(t.substring(0, m), x, y + .08f, size, color, Align.left, within = w); ui.words(t.substring(m + 1), x, y - .38f, size, color, Align.left, within = w) }
    private fun bar(x: Float, y: Float, w: Float, shown: Float, now: Float, most: Float, color: Color, less: Int = 0) {
        kit.box(x - .05f, y - .19f, w + .1f, .38f, Ink.NIGHT); kit.box(x, y - .14f, w, .28f, Ink.ASH, .4f); kit.box(x, y - .14f, w * (shown / most).coerceIn(0f, 1f), .28f, Ink.PAPER, .8f); kit.box(x, y - .14f, w * (min(shown, now) / most).coerceIn(0f, 1f), .28f, color)
        if (less > 0) { val a = max(0f, now - less) / most; kit.box(x + w * a, y - .14f, w * (now / most - a), .28f, Ink.GOLD, .55f + .45f * sin(time * 9f)) }
    }

    private fun stone(kind: Stone, side: Int, x: Float, y: Float, size: Float, flip: Float = 1f, glow: Float = 0f, alpha: Float = 1f) {
        if (side == LEAF) { kit.draw(kit.picture("leaf"), x, y, size * 1.12f, size * 1.12f, 0f, Color.WHITE, alpha); return }
        kit.draw(kit.soft, x + size * .05f, y - size * .10f, size * 1.25f, size * 1.25f, 0f, Ink.NIGHT, .55f * alpha)
        if (glow > 0f) kit.draw(kit.disc, x, y, size * 1.22f, size * 1.22f, 0f, if (side == ME) Ink.GOLD else Ink.RED, glow * alpha)
        val name = if (side == FOE) "stoneW" else "stone${kind.ordinal}"; kit.draw(kit.picture(name), x, y, size * abs(flip).coerceAtLeast(.08f), size, 0f, Color.WHITE, alpha)
        if (glow > 0f) { kit.draw(kit.soft, x, y, size * 2.1f, size * 2.1f, 0f, if (side == ME) Ink.GOLD else Ink.RED, .55f * glow * alpha) }
    }
    private fun board() {
        val p = kit.picture("board"); val c = bx + bw / 2; val m = by + bw / 2; kit.box(bx + .06f, by - .34f, bw, .5f, Ink.NIGHT, .5f); kit.box(bx, by - .22f, bw, .4f, Ink.BROWN); kit.draw(p, c, m, bw, bw)
        val a = gx(0); val b = gx(n - 1); val lo = gy(0); val hi = gy((n - 1) * n); for (i in 0 until n) { val w = if (i == 0 || i == n - 1) .055f else .032f; kit.box(a, gy(i * n) - w / 2, b - a, w, Ink.DARK, .85f); kit.box(gx(i) - w / 2, lo, w, hi - lo, Ink.DARK, .85f) }
        for (q in intArrayOf(2 * n + 2, 2 * n + 6, 4 * n + 4, 6 * n + 2, 6 * n + 6)) kit.draw(kit.disc, gx(q), gy(q), .15f, .15f, 0f, Ink.DARK)
        val pulse = .55f + .35f * sin(time * 6f); if (!busy && run.phase == Phase.MINE) { for (q in danger) if (!hidden(q)) ring(q, Ink.RED, pulse, .5f); for (q in chance) if (!hidden(q)) ring(q, Ink.GREEN, pulse, .62f) }
        if (aim >= 0) { val w = s * .9f; kit.box(a, gy(aim) - w / 2, b - a, w, Ink.GOLD, .14f); kit.box(gx(aim) - w / 2, lo, w, hi - lo, Ink.GOLD, .14f) }
        for ((q, d) in discs) { val pop = if (d.age < .12f) 1.35f - d.age / .12f * .35f else 1f; stone(d.kind, d.side, d.x, d.y, s * .94f * pop, d.flip, d.glow); if (q == run.last && d.side == FOE && !busy) kit.draw(kit.disc, d.x, d.y, s * .2f, s * .2f, 0f, Ink.RED) }
        if (aim >= 0) { val can = run.can(slot, aim); val kind = run.hand[slot]; stone(kind, ME, gx(aim), gy(aim), s * 1.08f, alpha = if (can) .8f else .3f); for (q in touched(kind, aim)) ring(q, Ink.RED, .8f, .5f); if (forecast > 0) ui.title("$forecast", gx(aim), gy(aim) + s * 1.15f, .8f, Ink.RED, shade = Ink.PAPER) }
        if (cloud >= 0) { val x = gx(cloud); val y = gy(cloud); for (i in 0 until 15) { val r = Random(i * 7 + 3); val u = (r.nextFloat() - .5f) * 2.5f * s; val v = (r.nextFloat() - .5f) * 2.5f * s; val z = (1.3f + r.nextFloat() * .7f) * s; kit.draw(kit.disc, x + u + sin(time * .7f + i) * .06f, y + v, z, z, 0f, if (i % 3 == 0) CLOUD_DARK else Ink.PAPER, .97f * shownCloud) } }
        if (!taught && !busy && run.phase == Phase.MINE && turns < 5 && aim < 0) hint(when (turns) { 0 -> "한 번에 두 알씩, 원하는 자리에 놓아요"; 1 -> "하나 더 놓으면 상대 차례예요"; 2 -> "다섯을 이으면 돌이 날아가 때려요"; 3 -> "셋, 넷을 만들면 기운이 차요"; else -> "붉은 고리는 상대가 이길 자리예요" })
    }
    private fun hidden(q: Int) = cloud >= 0 && abs(q % n - cloud % n) <= 1 && abs(q / n - cloud / n) <= 1
    /** What a stone would do something to, if it were put down there. */
    private fun touched(k: Stone, at: Int): List<Int> = when (k) { Stone.BOMB -> Board.beside(at).filter { run.board.side[it] == FOE || run.board.side[it] == LEAF }; Stone.WIND, Stone.THIEF -> Board.around(at).filter { run.board.side[it] == FOE }; Stone.MIRROR -> listOf(n * n - 1 - at).filter { run.board.side[it] == NONE }; else -> emptyList() }
    private fun ring(q: Int, color: Color, alpha: Float, size: Float) { val x = gx(q); val y = gy(q); val r = s * size * .5f; for (i in 0 until 12) { val a = i * 30f + time * 20f; kit.draw(kit.disc, x + MathUtils.cosDeg(a) * r, y + MathUtils.sinDeg(a) * r, .12f, .12f, 0f, color, alpha) } }
    private fun hint(t: String) { val y = by + bw - 1f; ui.panel(ui.w / 2, y, min(8.6f, bw - .4f), 1.05f, Ink.PAPER); ui.words(t, ui.w / 2, y, .42f, Ink.DARK, within = bw - 1.3f) }

    private fun hero() {
        val p = kit.picture(if (hurt > 0f || run.lost) "heroh" else "hero"); val high = 3.9f; val z = high / p.regionHeight; val j = if (hurt > 0f) sin(hurt * 40f) * hurt * .3f else 0f; kit.draw(p, heroX() + j, by - 1f - high / 2 + sin(time * 2.1f) * .03f, p.regionWidth * z, high)
        // The low table she leans on.
        val edge = by - 4.8f; if (edge > 0) { kit.box(0f, 0f, ui.w, edge, TABLE); kit.box(0f, edge - .16f, ui.w, .16f, RIM) }
        val x = 3.05f; val w = ui.w - x - .25f; val y = by - 1.7f; val gap = w / 3; val on = !busy && run.phase == Phase.MINE
        for (i in run.hand.indices) { val k = run.hand[i]; val cx = x + gap * (i + .5f); val q = ui.spot("돌 ${i + 1}", cx - gap / 2, y - 1.4f, gap, 2.6f) { choose(i) }; val up = if (i == slot) .12f else 0f; if (i == slot) { kit.draw(kit.disc, cx, y + up, 2.2f, 2.2f, 0f, Ink.GOLD, if (on) 1f else .4f) }; stone(k, ME, cx, y + up, 1.94f * (1 - q * .06f), alpha = if (on || i == slot) 1f else .8f); ui.words(Words.name(k), cx, y - 1.28f, .39f, if (i == slot) Ink.GOLD else Ink.CREAM, within = gap - .1f) }
        ui.words(Words.effect(run.hand[slot]), x + .1f, y - 1.95f, .42f, Ink.PAPER, Align.left, within = w - .1f)
        val b = y - 2.65f; bar(x + .1f, b, w * .56f, lifeShown, life, run.most.toFloat(), Ink.GREEN); ui.words("${(life + .5f).toInt()} / ${run.most}", x + .1f + w * .28f, b, .3f, Ink.PAPER)
        for (i in 0 until Rules.SPIRIT) { val t = 1 + if (i == spirit - 1) spiritPop * .5f else 0f; ui.fit("spirit", x + w * .65f + i * w * .066f, b + .02f, .40f * t, .56f * t, if (i < spirit) Color.WHITE else GONE, if (i < spirit) 1f else .55f) }
        // How many stones may still be put down.
        if (on || run.moves != Rules.MOVES) for (i in 0 until run.moves) kit.draw(kit.picture("stone0"), .6f + i * .62f, by - .72f, .54f, .54f)
    }
    private fun fly() { for (f in flights) { val t = ((f.age - f.late) / f.long).coerceIn(0f, 1f); val e = t * t * (3 - 2 * t); val x = MathUtils.lerp(f.x0, f.x1, e); val y = MathUtils.lerp(f.y0, f.y1, e); val dx = f.x1 - f.x0; val dy = f.y1 - f.y0; val l = max(.01f, kotlin.math.hypot(dx, dy)); val o = sin(t * MathUtils.PI) * f.bow; stone(f.disc.kind, f.disc.side, x - dy / l * o, y + dx / l * o, s * .94f * (1 + sin(t * MathUtils.PI) * .25f), glow = f.disc.glow) } }
    private fun sign() { val y = by + bw - .95f; val a = min(1f, signFor * 5f); kit.draw(kit.picture("bar"), ui.w / 2 + .06f, y - .1f, 8f, 1.3f, 0f, Ink.NIGHT, .5f * a); kit.draw(kit.picture("bar"), ui.w / 2, y, 8f, 1.3f, 0f, Ink.RED, a); ui.title(sign, ui.w / 2, y, .54f, Ink.PAPER, alpha = a, within = 7.2f) }

    /** Where the first place of the board is and how far apart they are, in parts of the screen (for tools/play.py). */
    val where get() = "%.4f,%.4f,%.4f,%.4f".format(java.util.Locale.ROOT, gx(0) / ui.w, 1 - gy(0) / ui.h, s / ui.w, s / ui.h)
    private companion object { val SPIRIT: Color = Color.valueOf("5E9CD0"); val HEAL: Color = Color.valueOf("7FBF8E"); val GONE: Color = Color.valueOf("4A4038"); val TABLE: Color = Color.valueOf("2E2019"); val RIM: Color = Color.valueOf("7A4630"); val CLOUD_DARK: Color = Color.valueOf("D8DCD8") }
}
