package com.jeiel85.omok.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.core.content.edit
import com.jeiel85.omok.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    private lateinit var tally: Tally
    private val kept by lazy { getSharedPreferences("play", Context.MODE_PRIVATE) }
    /** In a build that can be debugged, what happens on the board is also written to the log (tag "omok"), for tools/play.py: the board is a picture, and a screen-reader dump does not say where the stones are. */
    private val tell: ((String) -> Unit)? by lazy { if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) { words: String -> Log.d("omok", words); Unit } else null }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        tally = Tally(kept.getString("tally", "").orEmpty())
        // (The table is dark: the marks of the system's bars are light, whatever the phone's own theme is.)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent {
            var on by remember { mutableStateOf(kept.getBoolean("sound", true)) }
            sound.on = on
            MaterialTheme(lightColorScheme(primary = INK, onPrimary = CREAM, surface = PANEL, onSurface = INK)) {
                Table(tally, sound, on, setSound = { on = !on; kept.edit { putBoolean("sound", on) } }, save = { game -> kept.edit { putString("game", game); putString("tally", tally.log) } }, start = kept.getString("game", "").orEmpty(), tell = tell)
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private const val RULES = "검은 돌과 흰 돌을 번갈아 놓아, 가로·세로·대각선으로 다섯 개(또는 그보다 많이)를 먼저 이으면 이겨요. 놓지 못하는 자리(금수)는 없어요.\n\n" +
    "나는 검은 돌이고 먼저 둬요. 둘 자리를 누르면 흐린 돌이 보이고, 같은 자리를 한 번 더 누르거나 '두기'를 누르면 놓여요.\n\n" +
    "되돌리기는 내가 둔 마지막 수와 컴퓨터의 수를 함께 물러요. 판이 끝난 뒤에는 무를 수 없어요.\n\n" +
    "두던 판은 저장돼서, 나갔다 와도 이어서 둘 수 있어요."
private val ABOUT = listOf("눈앞의 다섯은 막지만, 다른 것은 자주 못 보고 지나쳐요", "가장 좋아 보이는 자리에 둬요", "둔 뒤에 내가 무엇을 할 수 있는지까지 봐요")
private fun record(t: Tally, level: Int) = "${t.won[level]}승 ${t.lost[level]}패" + if (t.drawn[level] > 0) " ${t.drawn[level]}무" else ""

/**
 * The whole table: the level and what was won and lost at it on top, the board, and under it whose turn it is and the button that plays the place pointed at.
 * The player is black and goes first. `start` is a game to go on with ("level|moves"). `open`, `chose`, `ended`, `looking` and `frozen` are for drawing it as a picture:
 * a panel that is open ("level", "rules", "new" or none), a place pointed at, the end panel up, the end panel put away to look at the board, and nothing moving by itself.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "board x0 y0 x1 y1" (where the first and last lines are on the screen),
 * "choose 84", "put 1 84" (the colour and the place: row × 13 + column), "undo 6" (moves left), "new 1" (the level), "over 2 23" (the winner's colour or 0, and the moves).
 */
@Composable
fun Table(tally: Tally, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, start: String = "", open: String = "", chose: Int = -1, ended: Boolean = false, looking: Boolean = false, frozen: Boolean = false, tell: ((String) -> Unit)? = null) {
    var level by remember { mutableIntStateOf(start.substringBefore('|', "").toIntOrNull()?.takeIf { it in LEVELS.indices } ?: NORMAL) }
    var board by remember { mutableStateOf(Board(start.substringAfter('|', ""))) }
    var beat by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableIntStateOf(chose) }
    var sheet by rememberSaveable { mutableStateOf(open) }
    /** Whether the computer is choosing its place. (A game read again with white to play goes on with that.) */
    var thinking by remember { mutableStateOf(!frozen && board.turn == WHITE && !board.over) }
    /** Whether the end panel may come, whether it was put away to look at the board, and whether this game is already written down as won or lost. */
    var shown by remember { mutableStateOf(ended) }
    var looked by remember { mutableStateOf(looking) }
    var counted by remember { mutableStateOf(board.over) }
    val settled = remember { Animatable(1f) }
    val rng = remember { Random(System.nanoTime()) }

    // (The board is not something Compose watches: whatever changes it counts `beat` up, and it is read here, after it.)
    val b = beat.let { board }
    val over = b.over; val stones = b.moves.size
    val mine = !over && !thinking && b.turn == BLACK

    fun keep() = save("$level|${board.log}")
    /** After a stone: the game written down, and if it is over, counted once and told. */
    fun after() {
        if (board.over && !counted) { counted = true; tally.note(level, board.winner); sound.end(board.winner == BLACK, board.winner == WHITE); tell?.invoke("over ${board.winner} ${board.moves.size}") }
        beat++; keep()
    }
    val put by rememberUpdatedState { place: Int ->
        if (mine && sheet == "" && board.put(place)) { chosen = -1; sound.stone(true); tell?.invoke("put $BLACK $place"); if (!board.over) thinking = true; after() }
    }
    val point by rememberUpdatedState { place: Int ->
        if (place >= 0 && mine && sheet == "" && board.cells[place] == EMPTY) { if (place == chosen) put(place) else { chosen = place; tell?.invoke("choose $place") } }
    }
    fun undo() {
        if (thinking || board.over || board.moves.size < 2) return
        do board.back() while (board.turn != BLACK && board.moves.isNotEmpty())
        chosen = -1; sound.back(); tell?.invoke("undo ${board.moves.size}"); beat++; keep()
    }
    fun anew(at: Int) { level = at; board = Board(); chosen = -1; thinking = false; shown = false; looked = false; counted = false; sheet = ""; tell?.invoke("new $at"); beat++; save("$at|") }

    // The computer's stone: after a moment, chosen away from the screen's own thread, on a copy of the board.
    LaunchedEffect(thinking, board) {
        if (!thinking) return@LaunchedEffect
        delay(450); val on = board; val place = withContext(Dispatchers.Default) { think(Board(on.log), level, rng) }
        if (on.put(place)) { sound.stone(false); tell?.invoke("put $WHITE $place") }
        thinking = false; after()
    }
    // A stone comes down on the board rather than appearing; the end panel comes a little after the last one.
    LaunchedEffect(stones, board) { if (!frozen && stones > 0) { settled.snapTo(0f); settled.animateTo(1f, tween(170)) } }
    LaunchedEffect(over, board) { if (over && !shown && !frozen) { delay(900); shown = true } }

    BackHandler(sheet != "") { sheet = "" }

    Column(Modifier.fillMaxSize().background(TABLE).safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 400.dp
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${LEVELS[level]} ▾", Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).clickable(role = Role.Button) { sheet = "level" }.semantics { contentDescription = "수준 고르기. 지금 ${LEVELS[level]}" }.padding(horizontal = 12.dp, vertical = 9.dp),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CREAM, maxLines = 1, softWrap = false)
                Text(if (narrow) "" else record(tally, level), Modifier.weight(1f).padding(start = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CREAM.copy(alpha = .8f), maxLines = 1, softWrap = false)
                Round(Icons.AutoMirrored.Outlined.Undo, "되돌리기", !thinking && !over && stones >= 2) { undo() }
                Round(Icons.Outlined.Refresh, "새 판", stones > 0) { if (board.over || board.moves.size < 4) anew(level) else sheet = "new" }
                Round(Icons.AutoMirrored.Outlined.HelpOutline, "놀이 방법") { sheet = "rules" }
                Round(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", onClick = setSound)
            }
        }
        val black = b.cells.count { it == BLACK }; val white = b.cells.count { it == WHITE }
        Canvas(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp, vertical = 4.dp)
                .then(if (tell == null) Modifier else Modifier.onGloballyPositioned { c -> c.boundsInWindow().let { r -> Lay(r.size).let { tell("board ${(r.left + it.x(0)).toInt()} ${(r.top + it.y(0)).toInt()} ${(r.left + it.x(N - 1)).toInt()} ${(r.top + it.y(N - 1)).toInt()}") } } })
                .semantics { contentDescription = "오목판. 검은 돌 ${black}개, 흰 돌 ${white}개" }
                .pointerInput(Unit) { detectTapGestures { at -> point(Lay(size.toSize()).place(at)) } },
        ) { beat.let { board(board, chosen, settled.value) } }
        Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    over -> when (b.winner) { BLACK -> "검은 돌(나)이 이겼어요"; WHITE -> "흰 돌(컴퓨터)이 이겼어요"; else -> "비겼어요" }
                    thinking -> "컴퓨터가 두는 중"
                    chosen >= 0 -> "한 번 더 누르거나 '두기'를 누르면 놓여요"
                    else -> "둘 자리를 눌러요 (나는 검은 돌)"
                },
                Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = CREAM,
            )
            if (over) Button({ anew(level) }, Modifier.heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = INK)) { Text("한 판 더", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            else Button({ put(chosen) }, Modifier.heightIn(min = 52.dp).widthIn(min = 96.dp), enabled = mine && chosen >= 0, colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = INK, disabledContainerColor = Color(0x33FFFFFF), disabledContentColor = CREAM.copy(alpha = .5f))) { Text("두기", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }

    if (over && shown && !looked && sheet == "") Panel(when (b.winner) { BLACK -> "이겼어요"; WHITE -> "졌어요"; else -> "비겼어요" }, null) {
        Text("${stones}수", fontSize = 16.sp, color = INK)
        Text("${LEVELS[level]}: ${record(tally, level)}", Modifier.padding(top = 6.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK)
        Button({ anew(level) }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("한 판 더", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        TextButton({ looked = true }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("판 보기", fontSize = 15.sp, color = INK) }
    }
    if (sheet == "level") Panel("수준 고르기", { sheet = "" }) {
        for (i in LEVELS.indices) {
            val score = record(tally, i)
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(if (i == level) GOLD.copy(alpha = .4f) else INK.copy(alpha = .06f))
                    .clickable(role = Role.Button) { if (i == level) sheet = "" else anew(i) }.semantics(mergeDescendants = true) { contentDescription = "${LEVELS[i]}. ${ABOUT[i]}. $score" }.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(LEVELS[i], Modifier.weight(1f).clearAndSetSemantics { }, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK)
                    Text(score, Modifier.clearAndSetSemantics { }, fontSize = 13.sp, color = INK.copy(alpha = .75f))
                }
                Text(ABOUT[i], Modifier.padding(top = 2.dp).clearAndSetSemantics { }, fontSize = 14.sp, lineHeight = 19.sp, color = INK.copy(alpha = .85f))
            }
        }
        if (stones > 0 && !over) Text("다른 수준을 고르면 새 판을 시작해요.", Modifier.padding(top = 6.dp), fontSize = 13.sp, color = INK.copy(alpha = .75f), textAlign = TextAlign.Center)
        TextButton({ sheet = "" }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
    }
    if (sheet == "new") Panel("새 판을 시작할까요?", { sheet = "" }) {
        Text("두던 판은 없어져요.", fontSize = 15.sp, color = INK)
        Button({ anew(level) }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 180.dp)) { Text("새 판", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        TextButton({ sheet = "" }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
    }
    if (sheet == "rules") Panel("놀이 방법", { sheet = "" }) {
        Text(RULES, fontSize = 15.sp, lineHeight = 22.sp, color = INK)
        TextButton({ sheet = "" }, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text("닫기", fontSize = 15.sp, color = INK) }
    }
}

@Composable
private fun Round(icon: ImageVector, says: String, enabled: Boolean = true, onClick: () -> Unit) = IconButton(onClick, Modifier.size(48.dp), enabled = enabled) { Icon(icon, says, tint = CREAM.copy(alpha = if (enabled) 1f else .35f)) }

/** A panel over the table. A touch beside it closes it, if it can be closed; one that cannot be closed leaves what shows beside it to be touched. */
@Composable
private fun Panel(title: String, close: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x99101410)).then(if (close != null) Modifier.pointerInput(close) { detectTapGestures { close() } } else Modifier).safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 330.dp).clip(RoundedCornerShape(24.dp)).background(PANEL).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.padding(bottom = 12.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
        content()
    }
}
