package com.jeiel85.omok.view

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Align
import com.jeiel85.omok.core.Foe
import com.jeiel85.omok.core.Gear
import com.jeiel85.omok.core.Goal
import com.jeiel85.omok.core.Goals
import com.jeiel85.omok.core.Rules
import com.jeiel85.omok.core.Run
import com.jeiel85.omok.core.Save
import com.jeiel85.omok.core.Stone
import com.jeiel85.omok.core.Watch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Place { LOGO, TITLE, PLAY }
/** What lies over the place. */
enum class Over { NONE, PAUSE, PICK, LOST, RESULT, SHOP, GOALS, BOOK, SETTINGS, HOW, CREDITS, WIPE }

/** The whole game: which screen is up, what its buttons do, and what is remembered. The same on a phone and in the window that its pictures are taken from. */
class Game(private val host: Host) : ApplicationAdapter() {
    lateinit var kit: Kit; private set
    lateinit var ui: Ui; private set
    private lateinit var ears: Ears
    private lateinit var save: Save
    private lateinit var goals: Goals
    private lateinit var tasks: Tasks
    var table: Table? = null; private set
    var place = Place.LOGO; private set
    var over = Over.NONE; private set
    private var since = 0f
    private var opened = 0f
    /** Set where time is given by hand (pictures): the length of a frame, and a size of its own. */
    var tick = 0f
    var wide = 0
    var tall = 0
    /** A seed for the next run (0: any). */
    var seed = 0
    private var revived = false
    /** Foes beaten for the first time in this climb. */
    private val news = ArrayList<Foe>()
    // What can be chosen after a duel, and whether it has been.
    private val offers = ArrayList<Stone>(); private var picked = 0; private var turns = 1; private var stocked = -1; private var chosen = ""
    private var page = 0
    private var beat = false
    private var earned = 0
    private var doubled = false
    private var shownCoins = 0f
    private var said = ""
    private var asked = 0
    private var still = 0f
    /** For so long a screen that came up by itself takes no touches: a finger still busy with the game would press what it never saw. */
    private var calm = 0f
    private var placed = ""
    /** Which moment of the run was last written down. */
    private var put = 0
    private var told = ""
    /** Pictures still to be got ready while the studio's mark is up, so that nothing stutters later. */
    internal val waiting = ArrayDeque(listOf("title", "logo", "bar", "slab", "board", "hero", "heroh", "stoneW", "leaf", "spirit", "coin", "tea", "pouch") + List(4) { "land$it" } + List(Foe.entries.size) { "foe$it" } + List(Foe.entries.size) { "foeh$it" } + List(Stone.entries.size) { "stone$it" } + List(Gear.entries.size) { "gear$it" })

    override fun create() {
        kit = Kit(); ears = Ears(host); ui = Ui(kit, ears); save = Save(host.read("save")); goals = Goals(host.read("goals")); tasks = Tasks(ui, goals)
        ears.sounds = host.read("sound") != "off"; ears.music = host.read("music") != "off"; ears.shakes = host.read("feel") != "off"
        fit(); recall(); Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = object : InputAdapter() {
            private val v = Vector3(); private var onBoard = false
            private fun at(x: Int, y: Int): Vector3 { v.set(x.toFloat(), y.toFloat(), 0f); return ui.cam.unproject(v) }
            override fun touchDown(x: Int, y: Int, pointer: Int, button: Int): Boolean {
                host.tell("touch $x,$y"); if (still > 0f || calm > 0f) return true
                if (pointer != 0) return true
                if (place == Place.LOGO) { if (waiting.isEmpty()) go(Place.TITLE); return true }
                val p = at(x, y); onBoard = !ui.down(p.x, p.y) && place == Place.PLAY && over == Over.NONE; if (onBoard) table?.point(p.x, p.y); return true
            }
            override fun touchDragged(x: Int, y: Int, pointer: Int): Boolean { if (pointer == 0 && onBoard) at(x, y).let { table?.point(it.x, it.y) }; return true }
            override fun touchUp(x: Int, y: Int, pointer: Int, button: Int): Boolean { if (pointer == 0) { if (onBoard) { at(x, y).let { table?.point(it.x, it.y) }; table?.let() } else at(x, y).let { ui.up(it.x, it.y) }; onBoard = false }; return true }
            override fun touchCancelled(x: Int, y: Int, pointer: Int, button: Int): Boolean { if (pointer == 0) { table?.forget(); onBoard = false }; return true }
            override fun keyDown(key: Int): Boolean { if (key == Input.Keys.BACK || key == Input.Keys.ESCAPE) { if (still <= 0f) back(); return true }; return false }
        }
    }
    private fun fit() { val w = if (wide > 0) wide else Gdx.graphics.width; val h = if (tall > 0) tall else Gdx.graphics.height; if (w == 0 || h == 0) return; ui.resize(w, h, if (wide > 0) h / 20 else Gdx.graphics.safeInsetTop, if (wide > 0) h / 40 else Gdx.graphics.safeInsetBottom) }
    override fun resize(width: Int, height: Int) = fit()
    override fun pause() { if (place == Place.PLAY && over == Over.NONE) show(Over.PAUSE); keep(); jot() }
    private fun keep() { host.write("save", save.line); host.write("goals", goals.line) }
    private fun watch(t: Table) { val w = Watch(goals, t.run); t.seen = w::see }
    /** Writes down the run as it stands: when the system closes the game, it goes on from there. (Nothing once its result has been shown.) */
    private fun jot() { val r = table?.run; host.write("run", if (r == null || over == Over.RESULT) "" else listOf(r.line, if (revived) 1 else 0, stocked, picked, turns, offers.joinToString(",") { "${it.ordinal}" }, news.joinToString(",") { "${it.ordinal}" }, chosen).joinToString("|")); host.write("goals", goals.line) }
    private fun recall() {
        val p = host.read("run").split("|"); if (p.size != 8) return; val run = Run.read(p[0]) ?: return; val n = p.subList(1, 5).map { it.toIntOrNull()?.takeIf { v -> v >= -1 } ?: return }
        val some = if (p[5].isEmpty()) emptyList() else p[5].split(",").map { it.toIntOrNull()?.let { i -> Stone.entries.getOrNull(i) } ?: return }; val met = if (p[6].isEmpty()) emptyList() else p[6].split(",").map { it.toIntOrNull()?.let { i -> Foe.entries.getOrNull(i) } ?: return }
        table = Table(kit, ui, ears, run).also { it.taught = save.runs > 0; watch(it) }; revived = n[0] == 1; stocked = n[1]; picked = n[2]; turns = n[3]; offers += some; news += met; chosen = p[7]
    }
    private fun go(to: Place) { place = to; since = 0f; show(Over.NONE) }
    fun show(o: Over) { calm = if (place == Place.PLAY && over == Over.NONE && o != Over.NONE && o != Over.PAUSE) .45f else 0f; over = o; opened = 0f; if (o != Over.NONE) table?.forget() }
    /** The back key: closes what is open, stops the game, and from the title leaves. */
    fun back() { when {
        place == Place.LOGO -> go(Place.TITLE)
        over == Over.HOW && place == Place.PLAY -> show(Over.PAUSE)
        over == Over.WIPE -> show(Over.SETTINGS)
        over == Over.PAUSE -> show(Over.NONE)
        over == Over.LOST -> Unit
        over == Over.PICK -> show(Over.PAUSE)
        over == Over.RESULT -> home()
        over != Over.NONE -> show(Over.NONE)
        place == Place.PLAY -> show(Over.PAUSE)
        else -> host.leave()
    } }

    /** A new climb, perhaps with a good stone more in the pouch. */
    fun start(gift: Boolean = false) {
        val run = Run(if (seed != 0) seed else Random.nextInt(1, 1 shl 30), save.gear.copyOf(), save.pool); if (gift) run.add(save.pool.random()); news.clear()
        goals.begin(); goals.top(Goal.STONES_3, save.pool.size - Stone.known.size); tasks.hush(); table = Table(kit, ui, ears, run).also { it.taught = save.runs > 0; watch(it) }; stocked = -1; put = 0; revived = false; doubled = false; beat = false; go(Place.PLAY)
    }
    private fun home() { between { if (over == Over.RESULT) table = null; go(Place.TITLE) } }

    override fun render() {
        val dt = if (tick > 0f) tick else Gdx.graphics.deltaTime.coerceAtMost(1f / 20)
        since += dt; opened += dt; if (still > 0f) still -= dt; if (calm > 0f) calm -= if (tick > 0f) tick else Gdx.graphics.deltaTime; if (place != Place.PLAY) kit.ahead(if (place == Place.LOGO) 20 else 6)
        val b = table
        ears.play(when { place == Place.LOGO -> ""; place == Place.PLAY && over != Over.RESULT -> "climb"; else -> "rest" }, dt, over != Over.NONE && over != Over.PICK && place == Place.PLAY)
        Gdx.gl.glClearColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        ui.begin(dt); kit.batch.begin()
        if (place == Place.PLAY && b != null) {
            if (over == Over.NONE || over == Over.LOST || over == Over.PICK) b.step(dt)
            while (goals.fresh.isNotEmpty()) { val g = goals.fresh.removeFirst(); save.earn(g.pay); tasks.tell(g); ears.sound("spirit"); ears.knock(40, .6f); keep(); host.tell("goal $g") }
            b.draw(); val now = b.run.let { (((it.board.side.contentHashCode() * 31 + it.phase.ordinal) * 31 + it.stage) * 31 + it.moves) * 31 + it.turn + 1 }; if (now != put) { put = now; jot() }
            if (over == Over.NONE && b.done > .8f) { if (!b.run.lost) { if (stocked != b.run.stage) { stocked = b.run.stage; if (save.beat(b.run.foe)) news += b.run.foe; offers.clear(); offers += b.run.offers(); picked = 0; turns = 1; chosen = ""; keep(); jot() }; show(Over.PICK) } else if (revived) finish() else show(Over.LOST) }
        }
        when (place) { Place.LOGO -> logo(); Place.TITLE -> title(); Place.PLAY -> if (over != Over.PICK) controls() }
        when (over) {
            Over.NONE -> Unit; Over.PAUSE -> paused(dt); Over.PICK -> pick(); Over.LOST -> lost(); Over.RESULT -> result(dt); Over.SHOP -> shop(); Over.GOALS -> trying(); Over.BOOK -> book()
            Over.SETTINGS -> settings(); Over.HOW -> how(); Over.CREDITS -> credits(); Over.WIPE -> wipe()
        }
        if (place == Place.PLAY && (over == Over.NONE || over == Over.PICK)) tasks.note(dt, table?.busy == true)
        kit.batch.end()
        val now = "screen $place $over"; if (now != said) { said = now; host.tell(now) }
        if (host.heard) b?.let { q -> val r = q.run; val how = "run ${r.stage} ${r.phase}${if (q.busy) " BUSY" else ""} moves ${r.moves} life ${r.life} foe ${r.foeLife} stones ${r.board.stones} dealt ${r.dealt} pouch ${r.pouch.size} slot ${q.slot} at ${q.where} board ${r.board.side.joinToString("")}"; if (how != told) { told = how; host.tell(how) } }
        if (host.heard) { val spots = ui.places; if (spots != placed) { placed = spots; host.tell("places $spots") } }
    }
    private fun finish() { val r = table!!.run; earned = Rules.coins(r.stage, r.dealt, save[Gear.BOOK]); save.earn(earned); beat = save.note(r.stage); shownCoins = 0f; host.trade.finished(); keep(); show(Over.RESULT); jot(); ears.sound("over") }
    /** What an ad gives; whoever bought the ads off gets it at once. */
    /** An ad was asked for: until the answer comes nothing can be pressed (for some seconds at most), and it counts once, on the screen that asked. */
    private fun answer(then: (Boolean) -> Unit): (Boolean) -> Unit { val mine = ++asked; val from = place to over; still = 6f; return { if (mine == asked) { asked++; still = 0f; if (from == place to over) then(it) } } }
    private fun between(then: () -> Unit) { val done = answer { then() }; host.trade.between { done(true) } }
    private fun reward(give: () -> Unit) { if (host.trade.free) give() else host.trade.watch(answer { if (it) give() }) }
    private fun gift(free: String, ad: String) = if (host.trade.free) free else if (host.trade.ready) ad else "지금은 광고가 없어요"
    private val gifts get() = host.trade.free || host.trade.ready

    private fun controls() {
        ui.round("멈춤", ui.w - .85f, ui.high - .45f, .46f, { show(Over.PAUSE) }) { x, y, r -> for (s in intArrayOf(-1, 1)) kit.box(x + s * r * .3f - r * .13f, y - r * .42f, r * .26f, r * .84f, Ink.PAPER) }
    }

    private fun logo() {
        val a = min(1f, since * 2.4f) * min(1f, max(0f, (1.9f - since) * 3f)); val y = ui.h * .54f
        kit.draw(kit.picture("bar"), ui.w / 2, y, 6.2f, 1.75f, 0f, Ink.RED, a); ui.title("EL STUDIO", ui.w / 2, y, .8f, Ink.PAPER, alpha = a)
        repeat(3) { waiting.removeFirstOrNull()?.let(kit::picture) }
        if (since > 1.95f && waiting.isEmpty()) go(Place.TITLE)
    }
    private fun cover(name: String, alpha: Float) { val p = kit.picture(name); val k = max(ui.w / p.regionWidth, ui.h / p.regionHeight); kit.draw(p, ui.w / 2, ui.h / 2, p.regionWidth * k, p.regionHeight * k, 0f, Color.WHITE, alpha) }

    private fun title() {
        val p = kit.picture("title"); val broad = ui.w > ui.h * .72f; val k = max(ui.w / p.regionWidth, ui.h / p.regionHeight) * 1.02f; val pw = p.regionWidth * k; val ph = p.regionHeight * k
        kit.draw(p, ui.w / 2 + sin(since * .5f) * (pw - ui.w) * .3f, ui.h - ph / 2 + if (broad) (ph - ui.h) * .4f else 0f, pw, ph)
        kit.batch.setColor(Ink.NIGHT.r, Ink.NIGHT.g, Ink.NIGHT.b, .9f); kit.batch.draw(kit.fade, 0f, 7.4f, ui.w, -7.4f)
        val c = if (broad) ui.w * .72f else ui.w / 2; val drop = Interpolation.bounceOut.apply(min(1f, since / .7f)); val y = ui.high - 2.3f
        ui.fit("logo", ui.w / 2, y + (1 - drop) * 6f, 9f, 4.3f)
        if (save.runs > 0) { kit.draw(kit.picture("bar"), ui.w / 2, y - 2.75f, 5.4f, .9f, 0f, Ink.CREAM); ui.words("가장 많이 이긴 상대 ${save.best}", ui.w / 2, y - 2.75f, .42f, Ink.DARK, within = 4.8f) }
        val b = ui.low + .3f; val going = table != null
        if (going) { val q = table!!.run; ui.button("이어 하기", "이어 하기", c, b + 3.75f, 6.4f, 1.55f, small = "${q.stage + 1}번째 상대 ${Words.name(q.foe)}") { go(Place.PLAY) }; ui.button("새로 하기", "새로 하기", c, b + 5.35f, 4.4f, 1.05f, Ink.BLUE) { start() } }
        else ui.button("게임 시작", "게임 시작", c, b + 3.75f, 6.4f, 1.65f) { start() }
        ui.button("돌방", "돌방", c - 2.62f, b + 2.1f, 2.5f, 1.2f, Ink.GREEN, icon = "pouch") { page = 0; show(Over.SHOP) }
        ui.button("과제", "과제", c, b + 2.1f, 2.5f, 1.2f, Ink.GREEN, icon = "gear4") { tasks.turn(); show(Over.GOALS) }
        ui.button("만난 상대", "상대", c + 2.62f, b + 2.1f, 2.5f, 1.2f, Ink.GREEN, icon = "foe5") { show(Over.BOOK) }
        if (Gear.entries.any { save[it] < it.most && save.coins >= it.cost(save[it]) } || Stone.special.any { !save.has(it) && save.coins >= Save.price(it) }) kit.draw(kit.disc, c - 1.5f, b + 2.6f, .34f, .34f, 0f, Ink.GOLD)
        for ((n, o) in listOf("놀이 방법" to Over.HOW, "설정" to Over.SETTINGS, "만든 이들" to Over.CREDITS).withIndex()) ui.link(o.first, o.first, c + (n - 1) * 2.7f, b + .75f, .4f, Ink.PAPER) { show(o.second) }
    }

    private fun paused(dt: Float) {
        ui.cover(); val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8.2f, 12.2f); ui.title("잠깐 멈춤", c, m + 5f, .85f, Ink.DARK)
        ui.button("계속하기", "계속하기", c, m + 3.45f, 5.8f, 1.5f) { show(Over.NONE) }
        tasks.rows(c, m + 1.95f, 6.9f, .84f, dt)
        toggles(c, m - 1.2f)
        ui.button("놀이 방법", "놀이 방법", c, m - 2.95f, 5.8f, 1.15f, Ink.BLUE) { show(Over.HOW) }
        ui.button("처음 화면으로", "처음 화면으로", c, m - 4.4f, 5.8f, 1.15f, Ink.DARK) { go(Place.TITLE) }
    }
    private fun toggles(c: Float, y: Float) {
        fun one(n: Int, label: String, on: Boolean, flip: () -> Unit) = ui.button(label, label, c + (n - 1) * 1.98f, y, 1.85f, 1.15f, if (on) Ink.GREEN else Ink.ASH, Ink.PAPER, small = if (on) "켜짐" else "꺼짐", act = flip)
        one(0, "소리", ears.sounds) { ears.sounds = !ears.sounds; host.write("sound", if (ears.sounds) "on" else "off") }
        one(1, "음악", ears.music) { ears.music = !ears.music; host.write("music", if (ears.music) "on" else "off") }
        one(2, "진동", ears.shakes) { ears.shakes = !ears.shakes; host.write("feel", if (ears.shakes) "on" else "off") }
    }

    // ---- After a duel
    /** One thing for the way on: a stone, one plain stone less, or tea. An ad lets one choose once more. */
    private fun pick() {
        ui.cover(min(.93f, opened * 4f)); val r = table!!.run; val c = ui.w / 2; val w = min(9.4f, ui.w - .5f); val top = ui.high - .4f; val open = picked < turns
        ui.title("${Words.name(r.foe)}${tail(Words.name(r.foe))} 이겼어요", c, top - .6f, .8f, Ink.PAPER, within = w); ui.words(if (open) "주머니에 넣을 것 하나를 골라요" else chosen, c, top - 1.45f, .42f, Ink.GOLD, within = w)
        val high = top - 2.1f; val h = min(2.35f, (high - ui.low - 7.2f) / 3)
        for ((i, k) in offers.withIndex()) {
            val y = high - h * (i + .5f); ui.panel(c, y, w, h - .2f, if (open) Ink.CREAM else Ink.ASH); ui.fit("stone${k.ordinal}", c - w / 2 + 1.3f, y, 1.65f, h - .6f); val x = c - w / 2 + 2.45f; ui.title(Words.name(k), x, y + h * .13f, .54f, Ink.DARK, Align.left); ui.words(Words.effect(k), x, y - h * .19f, .38f, Ink.BROWN, Align.left, within = w - 4.9f)
            val have = r.pouch.count { it == k }; if (have > 0) ui.words("${have}개 있음", c + w / 2 - 2.45f, y + h * .13f, .34f, Ink.BLUE, Align.right)
            if (open) ui.button("고르기 ${Words.name(k)}", "담기", c + w / 2 - 1.25f, y - .08f, 1.9f, 1.15f, Ink.RED) { r.add(k); took("${Words.name(k)}을 담았어요") }
        }
        val y1 = high - h * 3 - .75f; ui.button("차 마시기", "차 마시기", c - w / 4 + .03f, y1, w / 2 - .15f, 1.25f, Ink.GREEN, small = "체력 +${r.tea} (${r.life}/${r.most})", icon = "tea", on = open && r.life < r.most) { r.drink(); table!!.sip(); took("차를 마셨어요") }
        ui.button("돌 버리기", "보통 돌 버리기", c + w / 4 - .03f, y1, w / 2 - .15f, 1.25f, Ink.BLUE, small = "${r.plain}개 가운데 하나", icon = "stone0", on = open && r.plain > 2) { r.drop(); took("보통 돌을 하나 버렸어요") }
        // What is in the pouch now.
        val y2 = y1 - 1.45f; ui.panel(c, y2, w, 1.15f, Ink.CREAM); ui.fit("pouch", c - w / 2 + .85f, y2, .9f, .9f); val all = r.pouch.sortedBy { it.ordinal }; val gap = min(.62f, (w - 2.3f) / all.size); for ((i, k) in all.withIndex()) ui.fit("stone${k.ordinal}", c - w / 2 + 1.8f + i * gap, y2, .6f, .6f)
        val next = Foe.entries[(r.stage + 1) % Foe.entries.size]
        if (!open && turns == 1) ui.button("하나 더", "하나 더 고르기", c, ui.low + 2.95f, 6.6f, 1.2f, Ink.GREEN, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { turns = 2; jot() } }
        ui.button("다음 상대", if (open) "그냥 가기" else "다음 상대", c, ui.low + 1.2f, 7f, 1.6f, if (open) Ink.DARK else Ink.RED, small = "${r.stage + 2}번째 · ${Words.name(next)}: ${Words.trick(next)}" + (r.aid(r.stage + 1)?.let { " · ${Words.name(it)}의 재주도" } ?: "")) { r.next(); show(Over.NONE); table!!.meet() }
    }
    private fun took(what: String) { picked++; chosen = what; ears.sound("spirit", .9f, 1.2f); ears.knock(20, .5f); jot() }
    /** 을 or 를. */
    private fun tail(s: String) = if ((s.last().code - 0xAC00) % 28 != 0) "을" else "를"

    private fun lost() {
        ui.cover(min(.65f, opened * 3f)); val r = table!!.run; val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 7.8f, 9.2f); ui.title("${Words.name(r.foe)}에게 졌어요", c, m + 3.4f, .7f, Ink.DARK, within = 7f)
        ui.fit("heroh", c, m + 1.35f, 4f, 3.2f); val w = 5.6f; kit.box(c - w / 2, m - .62f, w, .26f, Ink.ASH, .5f); kit.box(c - w / 2, m - .62f, w * r.foeLife / r.foeMost, .26f, Ink.RED); ui.words("${Words.name(r.foe)} ${r.foeLife} / ${r.foeMost}", c, m - 1f, .36f, Ink.BROWN)
        ui.button("다시 일어나기", "다시 일어나기", c, m - 2.15f, 6.2f, 1.6f, small = "체력 반 · " + gift("광고 없이", "광고 보기"), on = gifts) { reward { revived = true; r.revive(); table!!.again(); show(Over.NONE); jot(); ears.sound("more") } }
        ui.link("끝내기", "끝내기", c, m - 3.7f, .46f, Ink.DARK) { finish() }
    }

    private fun result(dt: Float) {
        ui.cover(.6f); val r = table!!.run; val c = ui.w / 2; val m = ui.h / 2 + .2f; ui.panel(c, m, 8.4f, 14.7f); if (opened > 1.9f) tasks.turn()
        ui.title("이긴 상대", c, m + 6.3f, .5f, Ink.GREEN); val t = Interpolation.pow3Out.apply(min(1f, opened / .9f)); ui.title("${(r.stage * t + .01f).toInt()}", c, m + 5.2f, 1.45f, Ink.DARK)
        if (beat) { kit.draw(kit.picture("bar"), c, m + 4.15f, 3f, .8f, 0f, Ink.RED); ui.title("새 기록", c, m + 4.15f, .44f) } else ui.words("가장 많이 ${save.best}", c, m + 4.15f, .38f, Ink.BLUE)
        ui.words("때린 힘 ${commas(r.dealt)}  ·  가장 센 한 방 ${commas(r.bestHit)}", c, m + 3.45f, .34f, Ink.BLUE, within = 7f)
        if (news.isNotEmpty()) { val w = 2.1f + min(6, news.size) * .85f; ui.words("처음 이긴 상대", c - w / 2, m + 2.55f, .32f, Ink.RED, Align.left); for ((n, k) in news.take(6).withIndex()) ui.fit("foe${k.ordinal}", c - w / 2 + 2.6f + n * .85f, m + 2.6f, .8f, .9f) } else ui.fit("foe${r.foe.ordinal}", c, m + 2.55f, 1.3f, 1.1f)
        tasks.rows(c, m + 1.6f, 6.9f, .82f, dt)
        val all = earned * (if (doubled) 2 else 1); shownCoins += (all - shownCoins) * min(1f, dt * 6f); ui.fit("coin", c - 1f, m - 1.1f, .75f, .75f); ui.title("+${(shownCoins + .5f).toInt()}", c - .35f, m - 1.1f, .64f, Ink.RED, Align.left)
        if (!doubled) ui.button("두 배로 받기", "두 배로 받기", c, m - 2.25f, 5.6f, 1.15f, Ink.GREEN, small = gift("광고 없이", "광고 보기"), on = gifts) { reward { doubled = true; save.earn(earned); keep(); ears.sound("spirit", 1f, 1.3f) } }
        ui.button("다시 오르기", "다시 오르기", c, m - 3.7f, 6.6f, 1.4f) { between { start() } }
        ui.button("돌 받고 오르기", "돌 하나 받고 오르기", c, m - 5.05f, 6.6f, 1.1f, Ink.GREEN, small = gift("재주 있는 돌을 들고 시작해요", "광고 보고 재주 있는 돌을 받아요"), on = gifts) { reward { start(true) } }
        ui.link("돌방", "돌방", c - 1.7f, m - 6.2f, .42f, Ink.DARK) { between { table = null; page = 0; go(Place.TITLE); show(Over.SHOP) } }
        ui.link("처음으로", "처음으로", c + 1.7f, m - 6.2f, .42f, Ink.DARK) { home() }
    }

    // ---- Pages over the title
    private fun page(name: String): Float { ui.cover(1f); cover("land3", .4f); val y = ui.high - .95f; ui.title(name, ui.w / 2, y, .8f); ui.round("돌아가기", .95f, y, .55f, { back() }) { x, y0, r -> kit.line(x + r * .22f, y0 + r * .42f, x - r * .24f, y0, r * .2f, Ink.PAPER); kit.line(x - r * .24f, y0, x + r * .22f, y0 - r * .42f, r * .2f, Ink.PAPER) }; return y }

    /** Things for the climb on one page, stones that can be met on the way on the other. */
    private fun shop() {
        val top = page("돌방"); ui.fit("coin", ui.w - 2.3f, top, .7f, .7f); ui.title(commas(save.coins), ui.w - 1.85f, top, .5f, Ink.GOLD, Align.left, within = 1.6f); val c = ui.w / 2; val w = min(9.4f, ui.w - .5f)
        for ((n, s) in listOf("채비", "새 돌").withIndex()) ui.button(s, s, c + (n - .5f) * w / 2, top - 1.45f, w / 2 - .15f, 1f, if (page == n) Ink.RED else Ink.DARK) { page = n }
        fun row(y: Float, tall: Float, picture: String, name: String, what: String, level: Int, most: Int, cost: Int, word: String, buy: () -> Boolean) {
            ui.panel(c, y, w, tall - .2f); ui.fit(picture, c - w / 2 + 1.2f, y, 1.5f, tall - .7f); val x = c - w / 2 + 2.2f; ui.title(name, x, y + tall * .19f, .5f, Ink.DARK, Align.left); ui.words(what, x, y - .1f, .37f, Ink.BROWN, Align.left, within = w - 4.8f)
            for (i in 0 until most) kit.draw(kit.disc, x + .1f + i * .3f, y - tall * .26f, .2f, .2f, 0f, if (i < level) Ink.RED else Ink.ASH, if (i < level) 1f else .6f)
            if (level < most) ui.button("사기 $name", "$cost", c + w / 2 - 1.35f, y, 2.05f, 1.1f, if (save.coins >= cost) Ink.RED else Ink.ASH, icon = "coin") { if (buy()) { ears.sound("spirit", 1f, 1.2f); keep() } else ears.sound("turn", .5f, .7f) } else ui.title(word, c + w / 2 - 1.35f, y, .4f, Ink.BLUE)
        }
        val high = top - 2.1f
        if (page == 0) { val tall = min(2.6f, (high - ui.low - .2f) / Gear.entries.size); for ((n, g) in Gear.entries.withIndex()) { val l = save[g]; row(high - tall * (n + .5f), tall, "gear$n", Words.name(g), Words.effect(g, max(1, l)), l, g.most, g.cost(l), "다 갖춤") { save.buy(g) } } }
        else { val some = Stone.special.filter { it !in Stone.known }; val tall = min(2.6f, (high - ui.low - .2f) / some.size); for ((n, k) in some.withIndex()) row(high - tall * (n + .5f), tall, "stone${k.ordinal}", Words.name(k), Words.effect(k), if (save.has(k)) 1 else 0, 1, Save.price(k), "나와요") { save.buy(k) } }
    }
    /** What there is to try, and how much of it is done. */
    private fun trying() {
        val top = page("과제"); ui.fit("coin", ui.w - 2.3f, top, .7f, .7f); ui.title(commas(save.coins), ui.w - 1.85f, top, .5f, Ink.GOLD, Align.left, within = 1.6f); val c = ui.w / 2; val w = min(9.4f, ui.w - .5f); val tall = min(3.2f, (top - ui.low - 4.6f) / Goals.OPEN)
        if (goals.all) { ui.panel(c, top - 3.4f, w, 3.4f); ui.title("과제를 모두 끝냈어요", c, top - 3.4f, .62f, Ink.DARK, within = w - 1f) }
        for (i in 0 until Goals.OPEN) {
            val g = goals[i] ?: continue; val y = top - 1.2f - tall * (i + .5f); val x = c - w / 2 + .75f; val far = max(0, goals.far(i)); val long = w - 4.2f; ui.panel(c, y, w, tall - .22f)
            ui.title(Words.goal(g), x, y + tall * .2f, .45f, Ink.DARK, Align.left, within = long); kit.box(x, y - tall * .06f, long, .16f, Ink.ASH, .45f); if (far > 0) kit.box(x, y - tall * .06f, long * far / g.need, .16f, Ink.GREEN)
            if (g.need > 1) ui.words("${commas(far)} / ${commas(g.need)}", x, y - tall * .22f, .33f, Ink.BLUE, Align.left)
            ui.fit("coin", c + w / 2 - 2.35f, y + tall * .2f, .62f, .62f); ui.title("+${g.pay}", c + w / 2 - 1.95f, y + tall * .2f, .44f, Ink.RED, Align.left)
            ui.button("넘기기 ${i + 1}", "넘기기", c + w / 2 - 1.75f, y - tall * .17f, 2.4f, .95f, Ink.GREEN, small = gift("보상 없이", "광고 보기"), on = gifts) { reward { goals.skip(i); keep(); ears.sound("spirit") } }
        }
        val y = top - 1.2f - tall * Goals.OPEN - .9f; val each = Goal.entries.size; val cols = 10; ui.words("끝낸 과제 ${goals.finished} / $each", c, y, .42f, Ink.PAPER)
        for (i in 0 until each) kit.draw(kit.disc, c + (i % cols - (cols - 1) / 2f) * .74f, y - .95f - (i / cols) * .74f, .5f, .5f, 0f, if (i < goals.finished) Ink.GOLD else Ink.ASH, if (i < goals.finished) 1f else .4f)
    }
    /** Everyone on the way up. */
    private fun book() {
        val top = page("만난 상대"); ui.words("${save.foes.count { it > 0 }} / ${Foe.entries.size}", ui.w - 1.1f, top, .42f, Ink.GOLD); val c = ui.w / 2; val w = min(9.5f, ui.w - .4f); val h = min(4.4f, (top - ui.low - 1.1f) / 4)
        for (f in Foe.entries) { val n = save.foes[f.ordinal]; val met = n > 0; val x = c + (f.ordinal % 3 - 1) * w / 3; val y = top - .9f - h * (f.ordinal / 3 + .5f); ui.panel(x, y, w / 3 - .14f, h - .16f, if (met) Ink.CREAM else Ink.DARK); ui.fit("foe${f.ordinal}", x, y + h * .13f, w / 3 - .5f, h * .56f, if (met) Color.WHITE else SHADE, if (met) 1f else .8f)
            ui.title(if (met) Words.name(f) else "?", x, y - h * .23f, .42f, if (met) Ink.DARK else Ink.ASH, within = w / 3 - .4f); if (met) ui.words("${n}번 이김", x, y - h * .36f, .3f, Ink.BLUE, within = w / 3 - .4f) }
    }
    private fun settings() {
        val top = page("설정"); val c = ui.w / 2; ui.panel(c, top - 6.8f, min(8.8f, ui.w - .5f), 11.6f); toggles(c, top - 2.4f)
        ui.title("광고 영구 제거", c, top - 4.35f, .62f, Ink.DARK); ui.words("판 사이 광고가 사라지고, 다시 일어나기와", c, top - 5.1f, .37f, Ink.BLUE, within = 7.8f); ui.words("하나 더 고르기를 광고 없이 바로 쓸 수 있어요", c, top - 5.6f, .37f, Ink.BLUE, within = 7.8f)
        if (host.trade.free) ui.title("광고가 없는 상태예요", c, top - 6.75f, .5f, Ink.RED) else ui.button("광고 없애기", host.trade.offer, c, top - 6.75f, 6.4f, 1.2f, if (host.trade.open) Ink.RED else Ink.ASH, on = host.trade.open) { host.trade.buy() }
        ui.link("구매 복원", "구매 복원", c, top - 7.8f, .38f, Ink.BLUE) { host.trade.restore() }
        ui.button("개인정보처리방침", "개인정보처리방침", c, top - 9.4f, 6.4f, 1.15f, Ink.BLUE) { host.open("https://jeiel85.github.io/omok/privacy.html") }
        ui.button("기록 지우기", "기록 지우기", c, top - 10.8f, 6.4f, 1.15f, Ink.DARK) { show(Over.WIPE) }
        ui.words("오목 ${host.version}", c, top - 12f, .34f, Ink.ASH)
    }
    private fun wipe() {
        ui.cover(1f); cover("land3", .4f); val c = ui.w / 2; val m = ui.h / 2; ui.panel(c, m, 8f, 6.4f); ui.title("기록을 지울까요?", c, m + 2f, .66f, Ink.DARK); ui.words("기록, 엽전, 과제, 돌방에서 산 것이 모두 처음으로 돌아가요", c, m + 1.15f, .36f, Ink.BLUE, within = 7f)
        ui.button("지우기", "지우기", c, m - .1f, 5.6f, 1.25f) { save.wipe(); goals.wipe(); tasks.hush(); table = null; keep(); jot(); show(Over.SETTINGS) }; ui.button("그만두기", "그만두기", c, m - 1.7f, 5.6f, 1.25f, Ink.BLUE) { show(Over.SETTINGS) }
    }
    private fun how() {
        val top = page("놀이 방법"); val c = ui.w / 2; val rows = listOf(
            Triple("stone0", "한 번에 두 알", listOf("아래에서 돌을 고르고 판을 눌러 놓아요", "두 알을 놓으면 상대 차례예요")),
            Triple("foeh5", "다섯이 이어지면", listOf("돌이 날아가 상대를 때리고 판에서 사라져요", "두 줄을 한꺼번에 이으면 두 배")),
            Triple("spirit", "기운", listOf("셋이나 넷을 만들면 기운이 차요", "여섯이 차면 한 알을 더 둬요")),
            Triple("stone2", "재주 있는 돌", listOf("이길 때마다 하나씩 주머니에 담아요", "보통 돌을 버리면 더 자주 나와요")),
            Triple("foe1", "상대의 재주", listOf("상대마다 버릇이 달라요", "붉은 고리는 상대가 이을 자리예요")))
        val h = min(3.3f, (top - ui.low - 1.3f) / rows.size); val w = min(9.4f, ui.w - .5f)
        for ((n, r) in rows.withIndex()) { val y = top - 1.1f - h * (n + .5f); ui.panel(c, y, w, h - .24f); val x = c - w / 2; ui.fit(r.first, x + 1.45f, y, 1.9f, h - .9f); ui.title(r.second, x + 2.75f, y + h * .2f, .52f, Ink.DARK, Align.left, within = 6.2f); r.third.forEachIndexed { k, s -> ui.words(s, x + 2.75f, y - h * .05f - k * .54f, .36f, Ink.BLUE, Align.left, within = 6.2f) } }
    }
    private fun credits() {
        val top = page("만든 이들"); val c = ui.w / 2; ui.panel(c, top - 6.1f, min(9.2f, ui.w - .5f), 9.8f); var y = top - 2f
        for ((a, b) in listOf("만든 곳" to listOf("EL Studio"), "그림" to listOf("이미지 생성 도구로 그리고 손질함"), "소리와 음악" to listOf("게임을 위해 직접 합성함"), "글꼴" to listOf("Black Han Sans, Pretendard (SIL OFL 1.1)"), "만드는 데 쓴 것" to listOf("libGDX (Apache 2.0)", "Google Mobile Ads, Google Play Billing"))) { ui.title(a, c, y, .46f, Ink.DARK); y -= .62f; for (s in b) { ui.words(s, c, y, .34f, Ink.BLUE, within = 8.2f); y -= .52f }; y -= .5f }
    }
    override fun dispose() { ears.dispose(); kit.dispose() }
    private companion object { val SHADE = Color(.10f, .07f, .09f, 1f) }
}
