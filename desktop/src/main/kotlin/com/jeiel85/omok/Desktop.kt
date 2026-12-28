package com.jeiel85.omok

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.jeiel85.omok.core.Bot
import com.jeiel85.omok.core.Phase
import com.jeiel85.omok.core.choose
import com.jeiel85.omok.view.Bare
import com.jeiel85.omok.view.Game
import com.jeiel85.omok.view.Over
import java.util.zip.Deflater
import kotlin.random.Random

private val SIZE = (System.getenv("SIZE") ?: "540x1200").split("x").map { it.toInt() }
private val WIDE = SIZE[0]
private val TALL = SIZE[1]

/**
 * No words: the game in a window. "film <folder> <seed> <from> <until> <every> [duel]": the game plays itself without a window,
 * and what is seen between two moments (in seconds) is saved every so many seconds, 540x1200 each (or as large as SIZE=1080x1920 in the environment says). With a duel (1, 2, ...), the moments count from its beginning.
 * "pages <folder>": every screen once, as after some climbs.
 * "monkey <seed> <minutes>": everything is pressed at random, to see whether something breaks (Monkey.kt).
 */
fun main(args: Array<String>) {
    val config = Lwjgl3ApplicationConfiguration(); config.setTitle("오목")
    if (args.isEmpty()) { config.setWindowedMode(486, 1080); config.setForegroundFPS(60); Lwjgl3Application(Game(Bare("desktop", false)), config); return }
    config.setInitialVisible(false); config.setWindowedMode(270, 600); config.disableAudio(true)
    if (args[0] == "monkey") monkey(args[1].toInt(), args[2].toFloat(), "2;7;12;99999;2,1,0,1,0,1;1,1,1,1,1,1,1,1,0,1,0,0;14,11,8,7,5,3,1,0,0,0,0", WIDE, TALL, config) else if (args[0] == "pages") pages(args[1], config) else film(args[1], args[2].toInt(), args[3].toFloat(), args[4].toFloat(), args[5].toFloat(), args.getOrNull(6)?.toInt() ?: 1, config)
}
/** The hand that plays: it thinks a little, chooses a stone, and puts it where it does most. */
private class Hand(val game: Game, seed: Int) {
    private val rng = Random(seed); private var held = 0f
    fun step(dt: Float) {
        val t = game.table ?: return; val r = t.run
        if (game.over == Over.PICK) { held += dt; if (held > 1.6f) { held = 0f; if (!game.ui.tap("고르기 ${com.jeiel85.omok.view.Words.name(r.pool.random(rng))}")) game.ui.tap("다음 상대") }; return }
        if (game.over != Over.NONE || t.busy || r.phase != Phase.MINE) { held = 0f; return }
        held += dt; if (held > .45f) { held = 0f; val (slot, at) = choose(Bot.SKILLED, r, rng); t.put(slot, at) }
    }
    /** Plays on unseen until a duel begins. */
    fun reach(duel: Int) { val r = game.table!!.run; while (r.stage < duel - 1) { when (r.phase) { Phase.MINE -> { val (s, a) = choose(Bot.SKILLED, r, rng); r.place(s, a) }; Phase.THEIRS -> r.answer(); Phase.WON -> { r.add(r.offers().first()); r.drink(); r.next() }; Phase.LOST -> r.revive() } }; r.events.clear(); game.table!!.meet() }
}
private fun shoot(buffer: FrameBuffer, path: String) { buffer.begin(); val p = Pixmap.createFromFrameBuffer(0, 0, WIDE, TALL); buffer.end(); PixmapIO.writePNG(FileHandle(path), p, Deflater.BEST_SPEED, true); p.dispose() }

private fun film(out: String, seed: Int, from: Float, until: Float, every: Float, duel: Int, config: Lwjgl3ApplicationConfiguration) {
    val game = Game(Bare()).also { it.seed = seed; it.tick = 1f / 60; it.wide = WIDE; it.tall = TALL }
    Lwjgl3Application(object : ApplicationListener by game {
        override fun render() {
            game.start(); game.table!!.taught = duel > 1; val hand = Hand(game, seed); hand.reach(duel); val buffer = FrameBuffer(Pixmap.Format.RGBA8888, WIDE, TALL, false); var n = 0; var next = from; var t = 0f; val run = game.table!!.run
            while (t < until) { hand.step(1f / 60); buffer.begin(); game.render(); buffer.end(); if (t >= next) { next += every; shoot(buffer, "$out/%03d.png".format(n++)) }; t += 1f / 60 }
            println("$n pictures, duel ${run.stage + 1}, life ${run.life}, foe ${run.foeLife} of ${run.foeMost}, ${run.phase}, dealt ${run.dealt}"); buffer.dispose(); Gdx.app.exit()
        }
    }, config)
}

private fun pages(out: String, config: Lwjgl3ApplicationConfiguration) {
    val host = Bare("0.3.0").also { it.write("save", "2;7;12;214;2,1,0,1,0,1;1,1,1,1,1,1,1,1,0,1,0,0;14,11,8,7,5,3,1,0,0,0,0"); it.write("goals", "1;1,1,1,1,1,0,1,0,0" + ",0".repeat(21) + ";5,7,8;1,0,2") }
    val game = Game(host).also { it.tick = 1f / 60; it.wide = WIDE; it.tall = TALL; it.seed = 11 }
    Lwjgl3Application(object : ApplicationListener by game {
        override fun render() {
            val buffer = FrameBuffer(Pixmap.Format.RGBA8888, WIDE, TALL, false); var n = 0; val hand = Hand(game, 3)
            fun wait(s: Float, play: Boolean = false) { var t = 0f; while (t < s) { if (play) hand.step(1f / 60); buffer.begin(); game.render(); buffer.end(); t += 1f / 60 } }
            fun shot(name: String, after: Float = 1f) { wait(after); shoot(buffer, "$out/%02d-$name.png".format(n++)) }
            shot("logo", .7f); wait(2.4f); shot("title"); game.show(Over.SHOP); shot("shop", .3f); game.ui.tap("새 돌"); shot("stones", .3f)
            for (o in listOf(Over.GOALS, Over.BOOK, Over.SETTINGS, Over.HOW, Over.CREDITS, Over.WIPE)) { game.show(o); shot(o.name.lowercase(), .3f) }
            game.show(Over.NONE); wait(.1f); game.ui.tap("게임 시작"); wait(5f, true); game.show(Over.PAUSE); shot("pause", .3f); game.show(Over.NONE)
            val run = game.table!!.run; hand.reach(3); var t = 0f; while (game.over != Over.PICK && !run.lost && t < 120f) { wait(.25f, true); if (game.over != Over.PICK) t += .25f }; shot("pick", .8f)
            if (run.phase == Phase.WON) run.next(); game.table!!.meet(); game.show(Over.NONE); val rng = Random(2); while (!run.lost) { when (run.phase) { Phase.MINE -> { val (s, a) = choose(Bot.MASH, run, rng); run.place(s, a) }; Phase.THEIRS -> run.answer(); Phase.WON -> run.next(); else -> Unit } }
            run.events.clear(); run.events += com.jeiel85.omok.core.Event.Lost(); game.table!!.again(); wait(2.4f); shot("lost", .8f); game.ui.tap("끝내기"); shot("result", 1.6f); println("$n pages"); buffer.dispose(); Gdx.app.exit()
        }
    }, config)
}
