package com.qy70sim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qy70sim.QyViewModel
import com.qy70sim.model.DRUMS
import com.qy70sim.model.PPQ
import com.qy70sim.model.ROOT_NAMES
import com.qy70sim.model.STEPS_PER_BAR
import com.qy70sim.model.STEP_TICKS
import com.qy70sim.model.TRACKS

private const val ROWS = 8
private fun pitchName(pitch: Int, drum: Boolean): String =
    if (drum) DRUMS.first { it.pitch == pitch }.name
    else "${ROOT_NAMES[pitch % 12]}${pitch / 12 - 1}"

@Composable
fun StepPage(vm: QyViewModel) {
    val track = vm.selectedTrack
    val section = vm.sections[vm.currentSection]
    val drum = TRACKS[track].drum
    var bar by remember(vm.currentSection) { mutableIntStateOf(0) }
    val visibleBar = bar.coerceIn(0, section.bars - 1)
    var pitchPage by remember(track) {
        mutableIntStateOf(if (track == 1) 4 else 7)
    }
    val notes = section.tracks[track]
    val firstTick = visibleBar * PPQ * 4
    val activeCells = remember(notes, visibleBar) {
        notes.asSequence()
            .filter { it.tick in firstTick until firstTick + PPQ * 4 }
            .map { it.pitch to ((it.tick - firstTick) / STEP_TICKS) }
            .toSet()
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            QyButton("<", Modifier.width(30.dp)) {
                vm.selectedTrack = (track - 1 + TRACKS.size) % TRACKS.size
            }
            Text(TRACKS[track].name, color = LcdFg, fontFamily = Mono, fontSize = 11.sp, modifier = Modifier.width(44.dp))
            QyButton(">", Modifier.width(30.dp)) {
                vm.selectedTrack = (track + 1) % TRACKS.size
            }
            QyButton("<", Modifier.width(30.dp)) { bar = (visibleBar - 1).coerceAtLeast(0) }
            Text("${visibleBar + 1}/${section.bars}", color = LcdFg, fontFamily = Mono, fontSize = 11.sp)
            QyButton(">", Modifier.width(30.dp)) { bar = (visibleBar + 1).coerceAtMost(section.bars - 1) }
            if (!drum) {
                QyButton("-", Modifier.width(30.dp)) { pitchPage = (pitchPage - 1).coerceAtLeast(0) }
                QyButton("+", Modifier.width(30.dp)) { pitchPage = (pitchPage + 1).coerceAtMost(15) }
            }
            Text(
                if (drum) "DRUMS" else "NOTES",
                color = LcdDim, fontFamily = Mono, fontSize = 10.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text("1/16", color = LcdDim, fontFamily = Mono, fontSize = 10.sp, modifier = Modifier.width(60.dp))
            repeat(STEPS_PER_BAR) { step ->
                Text(
                    if (step % 4 == 0) "${step / 4 + 1}" else ".",
                    color = LcdDim, fontFamily = Mono, fontSize = 10.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        for (row in ROWS - 1 downTo 0) {
            val pitch = if (drum) DRUMS[ROWS - 1 - row].pitch else pitchPage * ROWS + row
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pitchName(pitch, drum), color = LcdFg, fontFamily = Mono, fontSize = 10.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(60.dp),
                )
                repeat(STEPS_PER_BAR) { step ->
                    val active = pitch to step in activeCells
                    val playingStep = vm.playing && vm.tick / (PPQ * 4) == visibleBar &&
                        (vm.tick % (PPQ * 4)) / STEP_TICKS == step
                    val color = when {
                        active -> LcdFg
                        step % 4 == 0 -> Color(0xFF174A43)
                        else -> Color(0xFF0B3330)
                    }
                    val label = "${pitchName(pitch, drum)}, bar ${visibleBar + 1}, step ${step + 1}, ${if (active) "on" else "off"}"
                    androidx.compose.foundation.layout.Box(
                        Modifier.weight(1f).fillMaxSize().padding(1.dp)
                            .background(color, RoundedCornerShape(2.dp))
                            .border(1.dp, if (playingStep) Amber else Color.Transparent, RoundedCornerShape(2.dp))
                            .semantics { contentDescription = label }
                            .clickable(enabled = vm.ready) { vm.toggleStepNote(visibleBar, step, pitch) }
                    )
                }
            }
        }
    }
}
