package com.qy70sim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qy70sim.QyViewModel
import com.qy70sim.model.DRUMS
import com.qy70sim.model.TRACKS

private const val WHITE_KEYS = 21
private val WHITE_STEP = intArrayOf(0, 2, 4, 5, 7, 9, 11)
private val HAS_BLACK = booleanArrayOf(true, true, false, true, true, true, false)

/** Returns the note under (x, y); black keys take priority in the upper 60% of the key area. */
private fun noteAt(x: Float, y: Float, w: Float, h: Float, base: Int): Int {
    val ww = w / WHITE_KEYS
    val bw = ww * 0.62f
    if (y < h * 0.6f) {
        for (i in 0 until WHITE_KEYS) {
            if (!HAS_BLACK[i % 7]) continue
            val cx = (i + 1) * ww
            if (x > cx - bw / 2 && x < cx + bw / 2) return base + (i / 7) * 12 + WHITE_STEP[i % 7] + 1
        }
    }
    val wi = (x / ww).toInt().coerceIn(0, WHITE_KEYS - 1)
    return base + (wi / 7) * 12 + WHITE_STEP[wi % 7]
}

@Composable
fun Keyboard(vm: QyViewModel, modifier: Modifier = Modifier) {
    if (TRACKS[vm.selectedTrack].drum) {
        DrumPads(vm, modifier)
        return
    }
    var kbSize by remember { mutableStateOf(IntSize(1, 1)) }
    val pressed = vm.pressed
    val drum = TRACKS[vm.selectedTrack].drum
    val base = vm.keyboardBase()
    val currentVm by rememberUpdatedState(vm)

    Canvas(
        modifier
            .onSizeChanged { kbSize = it }
            .pointerInput(Unit) {
                val active = HashMap<Long, Int>()
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val v = currentVm
                        for (c in ev.changes) {
                            val id = c.id.value
                            if (c.pressed) {
                                val w = kbSize.width.toFloat()
                                val h = kbSize.height.toFloat()
                                val note = noteAt(c.position.x.coerceIn(0f, w - 1), c.position.y.coerceIn(0f, h - 1), w, h, v.keyboardBase())
                                if (active[id] != note) {
                                    active[id]?.let { v.keyUp(it) }
                                    active[id] = note
                                    val vel = (45 + 82 * (c.position.y / h)).toInt().coerceIn(1, 127)
                                    v.keyDown(note, vel)
                                }
                                c.consume()
                            } else {
                                active.remove(id)?.let { v.keyUp(it) }
                            }
                        }
                    }
                }
            }
    ) {
        val ww = this.size.width / WHITE_KEYS
        val h = this.size.height
        val lit = if (drum) Amber else Color(0xFF3DDCFF)
        for (i in 0 until WHITE_KEYS) {
            val note = base + (i / 7) * 12 + WHITE_STEP[i % 7]
            drawRoundRect(
                if (note in pressed) lit else Color(0xFFEDEFF3),
                Offset(i * ww + 1f, 0f), Size(ww - 2f, h), CornerRadius(5f, 5f),
            )
            if (i % 7 == 0) drawCircle(Color(0xFF9AA3B2), 4f, Offset(i * ww + ww / 2, h - 12f))
        }
        val bw = ww * 0.62f
        for (i in 0 until WHITE_KEYS) {
            if (!HAS_BLACK[i % 7]) continue
            val note = base + (i / 7) * 12 + WHITE_STEP[i % 7] + 1
            drawRoundRect(
                if (note in pressed) lit else Color(0xFF14171C),
                Offset((i + 1) * ww - bw / 2, 0f), Size(bw, h * 0.6f), CornerRadius(4f, 4f),
            )
        }
    }
}

@Composable
private fun DrumPads(vm: QyViewModel, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DRUMS.forEach { drum ->
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (drum.pitch in vm.pressed) Amber else PanelHi, RoundedCornerShape(8.dp))
                    .pointerInput(drum.pitch) {
                        detectTapGestures(onPress = {
                            vm.keyDown(drum.pitch, 100)
                            try {
                                tryAwaitRelease()
                            } finally {
                                vm.keyUp(drum.pitch)
                            }
                        })
                    }
                    .padding(2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(drum.name, color = if (drum.pitch in vm.pressed) Bg else Amber, fontSize = 11.sp, maxLines = 2)
            }
        }
    }
}

/** Vertical fader: value 0..1, bottom to top. */
@Composable
fun Fader(value: Float, onChange: (Float) -> Unit, color: Color, modifier: Modifier = Modifier) {
    val update by rememberUpdatedState(onChange)
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                update((1f - down.position.y / size.height).coerceIn(0f, 1f))
                drag(down.id) { c ->
                    update((1f - c.position.y / size.height).coerceIn(0f, 1f))
                    c.consume()
                }
            }
        }
    ) {
        val trackW = 6f
        val cx = size.width / 2
        drawRoundRect(Color(0xFF0A0C0F), Offset(cx - trackW / 2, 0f), Size(trackW, size.height), CornerRadius(3f, 3f))
        val y = size.height * (1f - value)
        drawRoundRect(color.copy(alpha = 0.7f), Offset(cx - trackW / 2, y), Size(trackW, size.height - y), CornerRadius(3f, 3f))
        drawRoundRect(Color(0xFFE6E9EF), Offset(cx - 16f, y - 7f), Size(32f, 14f), CornerRadius(4f, 4f))
        drawRect(color, Offset(cx - 16f, y - 1f), Size(32f, 2f))
    }
}
