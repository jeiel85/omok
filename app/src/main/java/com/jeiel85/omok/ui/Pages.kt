package com.jeiel85.omok.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.jeiel85.omok.core.BLACK
import com.jeiel85.omok.core.LEVELS
import com.jeiel85.omok.core.WHITE
import com.jeiel85.omok.shop.Offer
import com.jeiel85.omok.shop.Shop
import com.jeiel85.omok.shop.Why

private const val POLICY = "https://jeiel85.github.io/omok/privacy.html"
private val FAINT = Color(0xFF6B5A48)
private val ABOUT = listOf("눈앞의 다섯은 막지만, 다른 것은 자주 못 보고 지나쳐요", "가장 좋아 보이는 자리에 둬요", "둔 뒤에 내가 무엇을 할 수 있는지까지 봐요")

/** A page over the title, on the table's dark green: the way back and the page's name, and under them what the page holds, which can be scrolled. */
@Composable
private fun Page(name: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    // (A touch on the page goes no further: the title's menu is under it.)
    Modifier.fillMaxSize().background(TABLE).pointerInput(Unit) { detectTapGestures { } }.safeDrawingPadding().semantics { paneTitle = name },
) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(close, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "돌아가기", tint = CREAM) }
        Text(name, Modifier.padding(start = 4.dp).semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = CREAM)
    }
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), content = content)
    }
}
/** A pale card of a page. */
@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(PANEL).padding(horizontal = 16.dp, vertical = 6.dp), content = content)
/** A few words over a card, saying what it is about. */
@Composable
private fun Head(text: String) = Text(text, Modifier.padding(start = 4.dp, top = 20.dp, bottom = 7.dp).semantics { heading() }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GOLD)

// ---------------------------------------------------------------- the level

/** The level, chosen before a game: how well the computer plays, and how the player has fared against it. `going` is whether a game was left unfinished (a new one takes its place). */
@Composable
fun Levels(scores: List<Score>, going: Boolean, pick: (Int) -> Unit, close: () -> Unit) = Page("수준 고르기", close) {
    if (going) Text("두던 판은 없어지고 새 판을 시작해요.", Modifier.padding(start = 4.dp, bottom = 10.dp), fontSize = 14.sp, color = CREAM)
    for (i in LEVELS.indices) {
        val s = scores[i]
        Column(Modifier.padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PANEL).clickable(onClickLabel = "이 수준으로 시작", role = Role.Button) { pick(i) }.semantics { contentDescription = "${LEVELS[i]}. ${ABOUT[i]}. ${if (s.games > 0) "$s" else "아직 안 뒀어요"}" }) {
            // A strip of the board with one, two or three of the computer's stones on it.
            Strip(Modifier.height(64.dp), 3) { step, x, y -> for (n in 0..i) stone(Offset(x(n + 1), y(1)), step, WHITE) }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(LEVELS[i], Modifier.weight(1f).clearAndSetSemantics { }, fontSize = 20.sp, fontWeight = FontWeight.Black, color = INK)
                Text(if (s.games > 0) "$s" else "아직 안 뒀어요", Modifier.clearAndSetSemantics { }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = FAINT)
            }
            Text(ABOUT[i], Modifier.clearAndSetSemantics { }.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), fontSize = 14.sp, lineHeight = 20.sp, color = INK)
        }
    }
}

/** A strip cut from the board, `rows` lines high and as many lines wide as fit; `on` draws what lies on it, given how far apart the lines are and where they run. */
@Composable
private fun Strip(modifier: Modifier, rows: Int, on: DrawScope.(step: Float, x: (Int) -> Float, y: (Int) -> Float) -> Unit) = Canvas(modifier.fillMaxWidth().background(WOOD)) {
    val s = size.height / rows; val count = (size.width / s).toInt() + 1; val x = { c: Int -> s * (c + .5f) }; val y = { r: Int -> s * (r + .5f) }
    for (r in 0 until rows) drawLine(LINE, Offset(0f, y(r)), Offset(size.width, y(r)), s * .04f)
    for (c in 0 until count) drawLine(LINE, Offset(x(c), 0f), Offset(x(c), size.height), s * .04f)
    on(s, x, y)
}

// ---------------------------------------------------------------- how to play

/** How to play: each thing under a piece of the board that shows it. */
@Composable
fun How(close: () -> Unit) = Page("놀이 방법", close) {
    Lesson("다섯을 먼저 이으면 이겨요", "나는 검은 돌이고 먼저 둬요. 컴퓨터와 번갈아 두다가 가로·세로·대각선으로 다섯 개(또는 그보다 많이)를 먼저 이으면 이겨요.") { s, x, y ->
        for ((c, r) in listOf(3 to 0, 5 to 0, 6 to 3, 1 to 1)) stone(Offset(x(c), y(r)), s, WHITE)
        for (n in 0..4) { val at = Offset(x(n + 2), y(2)); stone(at, s, BLACK); drawCircle(GOLD, s * .5f, at, style = Stroke(s * .1f)) }
    }
    Lesson("두 번 눌러서 둬요", "둘 자리를 누르면 흐린 돌이 보여요. 같은 자리를 한 번 더 누르거나 '두기'를 누르면 놓여요. 설정에서 한 번만 눌러 두게 바꿀 수 있어요.") { s, x, y ->
        stone(Offset(x(2), y(1)), s, BLACK); stone(Offset(x(3), y(2)), s, WHITE)
        val at = Offset(x(5), y(2)); stone(at, s, BLACK, alpha = .5f); drawCircle(RED, s * .56f, at, style = Stroke(s * .07f))
    }
    Lesson("양쪽이 열린 셋은 막아요", "셋이 이어지고 양 끝이 비어 있으면, 다음 수에 양쪽이 열린 넷이 돼요. 그때는 한쪽을 막아도 반대쪽으로 다섯이 이어져요.") { s, x, y ->
        for (n in 0..2) stone(Offset(x(n + 3), y(2)), s, WHITE)
        for (c in listOf(2, 6)) drawCircle(RED, s * .4f, Offset(x(c), y(2)), style = Stroke(s * .08f))
        stone(Offset(x(4), y(1)), s, BLACK); stone(Offset(x(3), y(3)), s, BLACK)
    }
    Lesson("못 두는 자리는 없어요", "삼삼이나 여섯 이상 잇기(장목) 같은 금수 규칙은 쓰지 않아요. 빈자리면 어디든 둘 수 있어요.") { s, x, y ->
        for ((c, r) in listOf(3 to 2, 5 to 2, 4 to 1, 4 to 3)) stone(Offset(x(c), y(r)), s, BLACK)
        val at = Offset(x(4), y(2)); stone(at, s, BLACK, alpha = .5f); drawCircle(RED, s * .56f, at, style = Stroke(s * .07f))
    }
    Lesson("되돌리기와 이어 두기", "되돌리기는 내 마지막 수와 컴퓨터의 수를 함께 물러요. 끝난 판은 무를 수 없어요. 두던 판은 저장돼서 앱을 닫았다가 열어도 이어서 둘 수 있어요.") { s, x, y ->
        stone(Offset(x(2), y(2)), s, BLACK); stone(Offset(x(3), y(1)), s, WHITE); stone(Offset(x(5), y(2)), s, BLACK, alpha = .35f); stone(Offset(x(6), y(1)), s, WHITE, alpha = .35f)
    }
}
@Composable
private fun Lesson(name: String, text: String, on: DrawScope.(Float, (Int) -> Float, (Int) -> Float) -> Unit) = Column(
    Modifier.padding(bottom = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PANEL).semantics(mergeDescendants = true) {},
) {
    Strip(Modifier.height(132.dp), 4, on)
    Text(name, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), fontSize = 17.sp, fontWeight = FontWeight.Black, color = INK)
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 14.dp), fontSize = 14.sp, lineHeight = 21.sp, color = INK)
}

// ---------------------------------------------------------------- settings

/**
 * The settings: how stones are put, sound and the shakes in the hand, taking the ads away for good (`buy` opens Play's sheet), and what was won and lost at each level, which can be wiped (`wipe`).
 * What is shown about the ads is what the shop knows: a price to buy at only when Play named one.
 */
@Composable
fun Settings(taste: Taste, shop: Shop, scores: List<Score>, version: String, buy: () -> Unit, wipe: () -> Unit, close: () -> Unit) = Page("설정", close) {
    var asking by remember { mutableStateOf(false) }; val any = scores.any { it.games > 0 }
    Card {
        Toggle("한 번 눌러 두기", "누른 자리에 바로 놓여요", taste.once) { taste.once(it) }; HorizontalDivider(color = INK.copy(alpha = .1f))
        Toggle("소리", null, taste.sound) { taste.sound(it) }; HorizontalDivider(color = INK.copy(alpha = .1f)); Toggle("진동", null, taste.feel) { taste.feel(it) }
    }

    Head("전적")
    Card {
        for (i in LEVELS.indices) Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).clearAndSetSemantics { contentDescription = "${LEVELS[i]}: ${scores[i]}" }, verticalAlignment = Alignment.CenterVertically) {
            Text(LEVELS[i], Modifier.width(76.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = INK); Text("${scores[i]}", fontSize = 16.sp, color = INK)
        }
        TextButton({ asking = true }, Modifier.heightIn(min = 48.dp), enabled = any, contentPadding = PaddingValues(0.dp)) { Text("전적 지우기", fontSize = 15.sp, color = if (any) RED else FAINT.copy(alpha = .5f)) }
    }

    Head("광고")
    Card {
        val offer = shop.offer
        Text("광고 영구 제거", Modifier.padding(top = 10.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = INK)
        Text("한 번 사면 이 게임의 광고가 모두 사라져요.", Modifier.padding(top = 3.dp), fontSize = 14.sp, lineHeight = 20.sp, color = FAINT)
        when (offer) {
            Offer.Owned -> Row(Modifier.padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = Color(0xFF3E7D52)); Text("광고를 지웠어요", Modifier.padding(start = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = INK)
            }
            is Offer.Open -> Button(buy, Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = GOLD, contentColor = INK)) { Text("${offer.price}에 사기", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            else -> Text(
                when (offer) {
                    Offer.Waiting -> "결제가 끝나기를 기다리고 있어요."
                    is Offer.Closed -> when (offer.why) { Why.NoPlay -> "이 기기에서는 Play 결제를 쓸 수 없어요."; Why.NotOnSale -> "아직 판매를 시작하지 않았어요."; Why.NoAnswer -> "Play 스토어에 닿지 못했어요." }
                    else -> "Play 스토어에 물어보는 중이에요."
                },
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(INK.copy(alpha = .07f)).padding(horizontal = 12.dp, vertical = 10.dp), fontSize = 14.sp, color = INK,
            )
        }
        // (Asked again, Play also finds a purchase that was made on another device.)
        if (offer != Offer.Owned) TextButton({ shop.ask() }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text("구매 복원", fontSize = 15.sp, color = INK) }
    }
    Policy()
    Text("버전 $version", Modifier.fillMaxWidth(), fontSize = 13.sp, color = CREAM.copy(alpha = .8f), textAlign = TextAlign.Center)

    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, title = { Text("전적을 지울까요?") }, text = { Text("세 수준의 승패가 모두 0이 돼요.") },
        confirmButton = { TextButton({ asking = false; wipe() }) { Text("지우기", color = RED) } }, dismissButton = { TextButton({ asking = false }) { Text("닫기", color = INK) } }, containerColor = PANEL,
    )
}
/** The way to the privacy policy, which is a page on the web. Where nothing can open it, its address is written out to be read. */
@Composable
private fun Policy() {
    val context = LocalContext.current; var bare by remember { mutableStateOf(false) }
    TextButton({ try { context.startActivity(Intent(Intent.ACTION_VIEW, POLICY.toUri())) } catch (_: ActivityNotFoundException) { bare = true } }, Modifier.padding(top = 14.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text("개인정보처리방침", fontSize = 15.sp, color = CREAM) }
    if (bare) Text(POLICY, Modifier.padding(bottom = 10.dp).fillMaxWidth(), fontSize = 14.sp, color = CREAM, textAlign = TextAlign.Center)
}
@Composable
private fun Toggle(name: String, note: String?, on: Boolean, set: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(on, role = Role.Switch, onValueChange = set), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(vertical = 8.dp)) { Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = INK); if (note != null) Text(note, fontSize = 13.sp, color = FAINT) }
    Switch(on, null)
}

// ---------------------------------------------------------------- credits

/** Who made the game, and what it is made with: a list like the one at the end of a film, on the table itself. */
@Composable
fun Credits(version: String, close: () -> Unit) = Page("만든 이들", close) {
    Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(64.dp)) { val s = size.height; stone(Offset(size.width / 2 - s * .5f, s / 2), s, BLACK); stone(Offset(size.width / 2 + s * .5f, s / 2), s, WHITE) }
    Text("오목", Modifier.padding(top = 10.dp).fillMaxWidth(), fontSize = 26.sp, fontWeight = FontWeight.Black, color = CREAM, textAlign = TextAlign.Center)
    Text("버전 $version", Modifier.fillMaxWidth(), fontSize = 13.sp, color = CREAM.copy(alpha = .8f), textAlign = TextAlign.Center)
    for ((what, who) in listOf(
        "기획 · 개발" to "EL Studio", "그림" to "이미지 생성 AI로 그렸어요", "소리" to "게임 안에서 만들어 내는 소리예요",
        "Jetpack Compose · AndroidX · Kotlin" to "Apache License 2.0", "광고" to "Google Mobile Ads SDK", "결제" to "Google Play Billing Library",
    )) Column(Modifier.padding(top = 20.dp).fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(what, fontSize = 13.sp, color = GOLD); Text(who, Modifier.padding(top = 3.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = CREAM, textAlign = TextAlign.Center)
    }
    Text("© 2026 EL Studio", Modifier.padding(top = 32.dp).fillMaxWidth(), fontSize = 13.sp, color = CREAM.copy(alpha = .7f), textAlign = TextAlign.Center)
}
