package com.jeiel85.omok.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeiel85.omok.R
import com.jeiel85.omok.core.BLACK
import com.jeiel85.omok.core.LEVELS
import com.jeiel85.omok.core.WHITE
import com.jeiel85.omok.shop.Ads
import kotlinx.coroutines.delay

/**
 * The title: a board on a mat, seen from over it, and the game's name on two stones that are put down on the mat one after the other, black first. Under them the menu: planks of the board's wood,
 * and a dark tray with the smaller things. `going` is the level of a game that was left unfinished, or -1: with one, it can be gone on with (`resume`), or a new one begun (`start`, which asks for the level).
 * `show` opens a page ("how", "settings", "credits"). The band of ads, if there are ads, lies at the foot. `frozen` draws everything where it comes to rest, for a picture.
 */
@Composable
fun Title(going: Int, sound: Sounds, ads: Ads, frozen: Boolean = false, start: () -> Unit, resume: () -> Unit, show: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        // (Upright, the board is at the top of the picture and the cushion at its foot. On its side there is room for a strip of it only: the board's lower edge and the mat under it.)
        Image(ImageBitmap.imageResource(R.drawable.title), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = if (wide) BiasAlignment(0f, -.22f) else BiasAlignment(-.25f, 0f))
        val side = if (wide) minOf(maxHeight * .32f, maxWidth * .16f, 150.dp) else minOf(maxWidth * .3f, maxHeight * .17f, 150.dp)
        val menu: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (going >= 0) { Plank("이어 두기", LEVELS[going], 3, resume); Spacer(Modifier.height(10.dp)); Plank("새로 두기", null, 8, start) } else Plank("게임 시작", null, 3, start)
                Row(Modifier.padding(top = 14.dp).width(286.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(14.dp)).background(Color(0xE62A1E14)), verticalAlignment = Alignment.CenterVertically) {
                    Item("놀이 방법", Modifier.weight(1.15f)) { show("how") }; Rule(); Item("설정", Modifier.weight(.8f)) { show("settings") }; Rule(); Item("만든 이들", Modifier.weight(1.15f)) { show("credits") }
                }
            }
        }
        // The band of ads has the foot of the screen to itself: the name and the menu are laid out in what is left over it.
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (wide) Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Name(side, sound, frozen) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { menu() }
            } else Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(1f)); Name(side, sound, frozen); Spacer(Modifier.weight(.22f)); menu(); Spacer(Modifier.weight(.34f))
            }
            ads.Banner(Modifier)
        }
    }
}

/** The game's name: a letter on a black stone, a letter on a white one, put down one after the other with the sound a stone makes. */
@Composable
internal fun Name(side: Dp, sound: Sounds, frozen: Boolean) {
    val letter = with(LocalDensity.current) { (side * .5f).toSp() }
    Row(Modifier.clearAndSetSemantics { contentDescription = "오목"; heading() }, horizontalArrangement = Arrangement.spacedBy(side * .04f)) {
        for ((i, c) in "오목".withIndex()) {
            val down = remember { Animatable(if (frozen) 1f else 0f) }
            if (!frozen) LaunchedEffect(Unit) { delay(260L + 330L * i); down.animateTo(1f, tween(190, easing = FastOutLinearInEasing)); sound.stone(i == 0) }
            Box(
                Modifier.size(side).graphicsLayer { alpha = (down.value * 4f).coerceIn(0f, 1f) }.drawBehind { stone(Offset(size.width / 2, size.height / 2), size.width, if (i == 0) BLACK else WHITE, lift = 1f - down.value) },
                contentAlignment = Alignment.Center,
            ) { Text("$c", Modifier.graphicsLayer { translationY = -(1f - down.value) * side.toPx() * .5f }, fontSize = letter, fontWeight = FontWeight.Black, color = if (i == 0) CREAM else INK) }
        }
    }
}

/** A button of the board's wood, that goes down under the finger; `note` is a word at its end (the level of the game to go on with). */
@Composable
private fun Plank(text: String, note: String?, seed: Int, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState()
    Row(
        Modifier.width(286.dp).heightIn(min = 64.dp).clickable(touch, null, role = Role.Button, onClick = onClick).semantics { contentDescription = if (note != null) "$text. $note" else text }.drawBehind { plank(seed, 12.dp.toPx(), pressed) }.padding(start = 20.dp, end = 20.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(text, Modifier.clearAndSetSemantics { }, fontSize = 23.sp, fontWeight = FontWeight.Black, color = INK, maxLines = 1, softWrap = false)
        if (note != null) Text(note, Modifier.clearAndSetSemantics { }.padding(start = 10.dp).clip(RoundedCornerShape(8.dp)).background(INK).padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CREAM, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Item(text: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 50.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CREAM, maxLines = 1, softWrap = false) }
@Composable
private fun Rule() = Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 12.dp).background(CREAM.copy(alpha = .35f)))
