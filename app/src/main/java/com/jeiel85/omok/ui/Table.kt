package com.jeiel85.omok.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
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
import com.jeiel85.omok.core.*
import com.jeiel85.omok.shop.Ads
import com.jeiel85.omok.shop.NoAds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

private const val RULES = "검은 돌과 흰 돌을 번갈아 놓아, 가로·세로·대각선으로 다섯 개(또는 그보다 많이)를 먼저 이으면 이겨요. 놓지 못하는 자리(금수)는 없어요.\n\n" +
    "나는 검은 돌이고 먼저 둬요. 둘 자리를 누르면 흐린 돌이 보이고, 같은 자리를 한 번 더 누르거나 '두기'를 누르면 놓여요.\n\n" +
    "되돌리기는 내가 둔 마지막 수와 컴퓨터의 수를 함께 물러요. 판이 끝난 뒤에는 무를 수 없어요.\n\n" +
    "두던 판은 저장돼서, 나갔다 와도 이어서 둘 수 있어요."
/**
 * The table: the level and what was won and lost at it on top, the board, and under it whose turn it is and the button that plays the place pointed at.
 * The player is black and goes first. `start` is a game to go on with ("level|moves"); the level is chosen before the table is come to. `once` is whether one touch plays a stone (otherwise a place is
 * pointed at first). `leave`, if given, goes back to the title (the game is written down, and gone on with from there). `open`, `chose`, `ended`, `looking` and `frozen` are for drawing it as a picture:
 * a panel that is open ("pause", "rules", "new" or none), a place pointed at, the end panel up, the end panel put away to look at the board, and nothing moving by itself.
 * `tell`, if given, is told what happens as it happens (see MainActivity.tell): "board x0 y0 x1 y1" (where the first and last lines are on the screen),
 * "choose 84", "put 1 84" (the colour and the place: row × 13 + column), "undo 6" (moves left), "new 1" (the level), "over 2 23" (the winner's colour or 0, and the moves), "leave".
 */
@Composable
fun Table(tally: Tally, sound: Sounds, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, start: String = "", open: String = "", chose: Int = -1, ended: Boolean = false, looking: Boolean = false, frozen: Boolean = false,
          once: Boolean = false, ads: Ads = NoAds, feel: (Shake) -> Unit = {}, leave: (() -> Unit)? = null, tell: ((String) -> Unit)? = null) {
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
        if (board.over && !counted) { counted = true; tally.note(level, board.winner); sound.end(board.winner == BLACK, board.winner == WHITE); feel(if (board.winner == WHITE) Shake.Bad else Shake.Good); ads.finished(); tell?.invoke("over ${board.winner} ${board.moves.size}") }
        beat++; keep()
    }
    val put by rememberUpdatedState { place: Int ->
        if (mine && sheet == "" && board.put(place)) { chosen = -1; sound.stone(true); feel(Shake.Tick); tell?.invoke("put $BLACK $place"); if (!board.over) thinking = true; after() }
    }
    val point by rememberUpdatedState { place: Int ->
        if (place >= 0 && mine && sheet == "" && board.cells[place] == EMPTY) { if (once || place == chosen) put(place) else { chosen = place; tell?.invoke("choose $place") } }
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
        if (on.put(place)) { sound.stone(false); feel(Shake.Tick); tell?.invoke("put $WHITE $place") }
        thinking = false; after()
    }
    // A stone comes down on the board rather than appearing; the end panel comes a little after the last one.
    LaunchedEffect(stones, board) { if (!frozen && stones > 0) { settled.snapTo(0f); settled.animateTo(1f, tween(170)) } }
    LaunchedEffect(over, board) { if (over && !shown && !frozen) { delay(900); shown = true } }

    fun out() { sheet = ""; tell?.invoke("leave"); leave?.invoke() }
    // Back stops the game for a moment; from a finished one it goes to the title.
    BackHandler(sheet != "" || leave != null) { when { sheet != "" -> sheet = ""; over -> ads.between { out() }; else -> sheet = "pause" } }

    Column(Modifier.fillMaxSize().drawBehind { drawRect(Brush.radialGradient(CLOTH, radius = size.maxDimension * .62f)) }.safeDrawingPadding()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 400.dp
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(LEVELS[level], Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).semantics { contentDescription = "수준 ${LEVELS[level]}" }.padding(horizontal = 12.dp, vertical = 9.dp),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CREAM, maxLines = 1, softWrap = false)
                Text(if (narrow) "" else "${tally.scores()[level]}", Modifier.weight(1f).padding(start = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CREAM.copy(alpha = .8f), maxLines = 1, softWrap = false)
                Round(Icons.AutoMirrored.Outlined.Undo, "되돌리기", !thinking && !over && stones >= 2) { undo() }
                Round(Icons.Outlined.Refresh, "새 판", stones > 0) { if (board.over || board.moves.size < 4) anew(level) else sheet = "new" }
                Round(Icons.Outlined.Pause, "잠깐 멈춤") { sheet = "pause" }
            }
        }
        val black = b.cells.count { it == BLACK }; val white = b.cells.count { it == WHITE }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        // The two who play sit over and under the board, or on its two sides, where there is room for them beside it.
        val wide = maxWidth > maxHeight; val room = if (wide) (maxWidth - maxHeight) / 2 else (maxHeight - maxWidth) / 2
        if (room >= (if (wide) 190.dp else 76.dp)) {
            Seat(WHITE, "컴퓨터", if (over) (if (b.winner == WHITE) "이김" else "") else if (thinking) "두는 중" else "", false, Modifier.align(if (wide) Alignment.CenterStart else Alignment.TopStart).then(if (wide) Modifier.width(room) else Modifier.height(room)))
            Seat(BLACK, "나", if (over) (if (b.winner == BLACK) "이김" else "") else if (thinking) "" else "내 차례", true, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomEnd).then(if (wide) Modifier.width(room) else Modifier.height(room)))
        }
        Canvas(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)
                .then(if (tell == null) Modifier else Modifier.onGloballyPositioned { c -> c.boundsInWindow().let { r -> Lay(r.size).let { tell("board ${(r.left + it.x(0)).toInt()} ${(r.top + it.y(0)).toInt()} ${(r.left + it.x(N - 1)).toInt()} ${(r.top + it.y(N - 1)).toInt()}") } } })
                .semantics { contentDescription = "오목판. 검은 돌 ${black}개, 흰 돌 ${white}개" }
                .pointerInput(Unit) { detectTapGestures { at -> point(Lay(size.toSize()).place(at)) } },
        ) { beat.let { board(board, chosen, settled.value) } }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    over -> when (b.winner) { BLACK -> "검은 돌(나)이 이겼어요"; WHITE -> "흰 돌(컴퓨터)이 이겼어요"; else -> "비겼어요" }
                    thinking -> "컴퓨터가 두는 중"
                    chosen >= 0 -> "한 번 더 누르거나 '두기'를 누르면 놓여요"
                    once -> "누르면 바로 놓여요 (나는 검은 돌)"
                    else -> "둘 자리를 눌러요 (나는 검은 돌)"
                },
                Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = CREAM,
            )
            if (over) Button({ ads.between { anew(level) } }, Modifier.heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = INK)) { Text("한 판 더", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            else if (!once) Button({ put(chosen) }, Modifier.heightIn(min = 52.dp).widthIn(min = 96.dp), enabled = mine && chosen >= 0, colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = INK, disabledContainerColor = Color(0x33FFFFFF), disabledContentColor = CREAM.copy(alpha = .5f))) { Text("두기", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }

    if (over && shown && !looked && sheet == "") Panel(when (b.winner) { BLACK -> "이겼어요"; WHITE -> "졌어요"; else -> "비겼어요" }, null) {
        Text("${stones}수", fontSize = 16.sp, color = INK)
        Text("${LEVELS[level]}: ${tally.scores()[level]}", Modifier.padding(top = 6.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK)
        Button({ ads.between { anew(level) } }, Modifier.padding(top = 16.dp).heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("한 판 더", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        // (After a win, the level above is one touch away.)
        if (b.winner == BLACK && level < HARD) OutlinedButton({ ads.between { anew(level + 1) } }, Modifier.padding(top = 8.dp).heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("${LEVELS[level + 1]}으로 한 판", fontSize = 16.sp, color = INK) }
        Row(Modifier.padding(top = 4.dp)) {
            TextButton({ looked = true }, Modifier.heightIn(min = 48.dp)) { Text("판 보기", fontSize = 15.sp, color = INK) }
            if (leave != null) TextButton({ ads.between { out() } }, Modifier.heightIn(min = 48.dp)) { Text("처음 화면으로", fontSize = 15.sp, color = INK) }
        }
    }
    if (sheet == "pause") Panel("잠깐 멈춤", { sheet = "" }) {
        Button({ sheet = "" }, Modifier.heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("계속 두기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        OutlinedButton({ sheet = "rules" }, Modifier.padding(top = 8.dp).heightIn(min = 52.dp).widthIn(min = 200.dp)) { Text("놀이 방법", fontSize = 16.sp, color = INK) }
        Row(
            Modifier.padding(top = 4.dp).width(200.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).toggleable(soundOn, role = Role.Switch) { setSound() }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) { Text("소리", fontSize = 16.sp, color = INK); Switch(soundOn, null) }
        if (leave != null) TextButton({ out() }, Modifier.padding(top = 4.dp).heightIn(min = 48.dp)) { Text("처음 화면으로", fontSize = 15.sp, color = INK) }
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

/** The cloth the board stands on: a little lighter in the middle. */
private val CLOTH = listOf(Color(0xFF43544A), TABLE, Color(0xFF242E28))

/** One of the two who play: a bowl of their stones, their name, and what they are at just now ([now], nothing while the other plays). The words under the board tell a screen reader the same. */
@Composable
private fun Seat(colour: Int, name: String, now: String, mine: Boolean, modifier: Modifier) = Row(modifier.clearAndSetSemantics { }.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp, if (mine) Alignment.End else Alignment.Start), Alignment.CenterVertically) {
    val words: @Composable () -> Unit = {
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = CREAM, maxLines = 1, softWrap = false)
            Text(if (colour == BLACK) "검은 돌" else "흰 돌", fontSize = 13.sp, color = CREAM.copy(alpha = .75f), maxLines = 1, softWrap = false)
        }
    }
    val sign: @Composable () -> Unit = { if (now != "") Text(now, Modifier.clip(RoundedCornerShape(12.dp)).background(GOLD).padding(horizontal = 11.dp, vertical = 5.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = INK, maxLines = 1, softWrap = false) }
    if (mine) { sign(); words() }
    Canvas(Modifier.size(60.dp)) { bowl(colour) }
    if (!mine) { words(); sign() }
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
