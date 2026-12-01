package com.qy70sim.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qy70sim.Page
import com.qy70sim.QyViewModel
import com.qy70sim.model.PPQ
import com.qy70sim.model.TRACKS

@Composable
fun Lcd(vm: QyViewModel, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(LcdBg)
            .border(2.dp, Color(0xFF0F3B37), shape)
            .padding(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Page.entries.forEach { p ->
                Text(
                    p.name,
                    color = if (vm.page == p) LcdBg else LcdFg,
                    fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (vm.page == p) LcdFg else Color.Transparent)
                        .clickable { vm.page = p }
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (vm.status.isNotEmpty()) vm.status else "LAT %.1fms".format(vm.latencyMs),
                color = LcdDim, fontFamily = Mono, fontSize = 11.sp,
            )
            Spacer(Modifier.width(8.dp))
            Meter(vm)
        }
        Spacer(Modifier.padding(top = 4.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (vm.page) {
                Page.PLAY -> PlayPage(vm)
                Page.STEP -> StepPage(vm)
                Page.MIXER -> MixerPage(vm)
                Page.VOICE -> VoicePage(vm)
            }
        }
    }
}

@Composable
private fun Meter(vm: QyViewModel) {
    Canvas(Modifier.width(60.dp).height(10.dp)) {
        drawRect(Color(0xFF0B3330))
        val w = size.width * vm.peak.coerceIn(0f, 1f)
        drawRect(if (vm.peak > 0.95f) Red else LcdFg, Offset.Zero, Size(w, size.height))
    }
}

@Composable
private fun PlayPage(vm: QyViewModel) {
    val s = vm.sections[vm.currentSection]
    Column(Modifier.fillMaxSize()) {
        val bar = vm.tick / (PPQ * 4) + 1
        val beat = (vm.tick % (PPQ * 4)) / PPQ + 1
        Text(
            "${s.name}  ${vm.bpm}bpm  " + (if (vm.countInBeats > 0) "COUNT ${vm.countInBeats}  " else "") +
                "BAR %d/%d.%d".format(bar, s.bars, beat) +
                (vm.queuedSection?.let { "  >> ${vm.sections[it].name}" } ?: ""),
            color = LcdFg, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
        Spacer(Modifier.padding(top = 3.dp))
        TRACKS.indices.forEach { t ->
            val sel = vm.selectedTrack == t
            val st = vm.settings[t]
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 1.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (sel) Color(0xFF0E3B37) else Color.Transparent)
                    .clickable { vm.selectedTrack = t },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "M",
                    color = if (st.mute) Red else LcdDim, fontFamily = Mono, fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.width(20.dp)
                        .semantics { contentDescription = "${TRACKS[t].name} mute ${if (st.mute) "on" else "off"}" }
                        .clickable { vm.toggleMute(t) },
                )
                Text(
                    "S",
                    color = if (vm.soloTrack == t) Amber else LcdDim, fontFamily = Mono, fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.width(20.dp)
                        .semantics { contentDescription = "${TRACKS[t].name} solo ${if (vm.soloTrack == t) "on" else "off"}" }
                        .clickable { vm.toggleSolo(t) },
                )
                Text(TRACKS[t].name, color = LcdFg, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(40.dp))
                Text(
                    vm.voiceName(st.bank, st.program), color = LcdDim, fontFamily = Mono, fontSize = 10.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(96.dp),
                )
                Roll(vm, t, Modifier.weight(1f).fillMaxHeight().padding(end = 4.dp))
            }
        }
    }
}

/** Mini piano roll of one track in the current section with a moving playhead. */
@Composable
private fun Roll(vm: QyViewModel, t: Int, modifier: Modifier) {
    val s = vm.sections[vm.currentSection]
    val notes = s.tracks[t]
    val lo = notes.minOfOrNull { it.pitch } ?: 0
    val hi = notes.maxOfOrNull { it.pitch } ?: 12
    val range = maxOf(hi - lo, 11) + 1
    val dim = vm.isEffectivelyMuted(t)
    Canvas(modifier.background(Color(0xFF082B28))) {
        val len = s.lengthTicks.toFloat()
        val rowH = size.height / range
        for (b in 1 until s.bars * 4) {
            drawRect(Color(0xFF0F3F3A), Offset(size.width * b * PPQ / len, 0f), Size(if (b % 4 == 0) 2f else 1f, size.height))
        }
        for (n in notes) {
            val y = size.height - (n.pitch - lo + 1) * rowH
            drawRect(
                if (dim) LcdDim else LcdFg,
                Offset(size.width * n.tick / len, y),
                Size(maxOf(size.width * n.len / len, 2f), maxOf(rowH - 0.5f, 1.5f)),
            )
        }
        if (vm.loopLen > 0) {
            val x = size.width * (vm.tick.toFloat() / vm.loopLen).coerceIn(0f, 1f)
            drawRect(Amber, Offset(x, 0f), Size(2f, size.height))
        }
    }
}

@Composable
private fun MixerPage(vm: QyViewModel) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TRACKS.indices.forEach { t ->
            val st = vm.settings[t]
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (vm.selectedTrack == t) Color(0xFF0E3B37) else Color(0xFF082B28))
                    .clickable { vm.selectedTrack = t }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(TRACKS[t].name, color = LcdFg, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Fader(st.volume, { vm.setVolume(t, it) }, LcdFg, Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp))
                Slider(
                    value = st.pan, onValueChange = { vm.setPan(t, it) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = LcdFg, activeTrackColor = LcdDim, inactiveTrackColor = LcdDim),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    QyButton("M", active = st.mute, color = Red, modifier = Modifier.weight(1f)) { vm.toggleMute(t) }
                    QyButton("S", active = vm.soloTrack == t, color = Amber, modifier = Modifier.weight(1f)) { vm.toggleSolo(t) }
                }
            }
        }
        Column(Modifier.width(56.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("REV", color = LcdFg, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Fader(vm.reverb, { vm.changeReverb(it) }, Amber, Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun VoicePage(vm: QyViewModel) {
    val t = vm.selectedTrack
    val st = vm.settings[t]
    val drum = TRACKS[t].drum
    val voices = remember(drum, vm.ready) { vm.voiceList(drum) }
    val bank = if (drum) 128 else 0
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            TRACKS.indices.forEach { i ->
                Text(
                    TRACKS[i].name,
                    color = if (i == t) LcdBg else LcdFg, fontFamily = Mono, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i == t) LcdFg else Color(0xFF0B3330))
                        .clickable { vm.selectedTrack = i }
                        .padding(vertical = 3.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.padding(top = 3.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize()) {
            items(voices) { p ->
                val selected = st.bank == bank && st.program == p
                Text(
                    "%03d %s".format(p + 1, vm.voiceName(bank, p)),
                    color = if (selected) LcdBg else LcdFg, fontFamily = Mono, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(1.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (selected) LcdFg else Color.Transparent)
                        .clickable { vm.setVoice(t, bank, p) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
    }
}
