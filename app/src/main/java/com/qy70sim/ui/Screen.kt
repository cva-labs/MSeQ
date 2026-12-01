package com.qy70sim.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qy70sim.QyViewModel
import com.qy70sim.model.PPQ
import com.qy70sim.model.SECTION_NAMES

@Composable
private fun Label(text: String) =
    Text(text, color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))

@Composable
fun ControlPanel(vm: QyViewModel, onExport: () -> Unit, onFiles: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Panel)
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (vm.projectOpen) {
        val btn = Modifier.weight(1f).height(38.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QyButton("REC", btn, active = vm.recording, color = Red) { vm.toggleRecord() }
            QyButton(if (vm.playing || vm.recording) "PAUSE" else "PLAY", btn, active = vm.playing, color = Green) { vm.togglePlay() }
            QyButton("STOP", btn) { vm.stop() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QyButton("CLICK", Modifier.weight(1f).height(32.dp), active = vm.metronome || vm.recording, color = Amber) { vm.toggleMetronome() }
            QyButton("PRE 2B", Modifier.weight(1f).height(32.dp), active = vm.preRoll) { vm.togglePreRoll() }
        }
        }
        QyButton(if (vm.dirty) "PROJECT *" else "PROJECT", Modifier.fillMaxWidth().height(34.dp), onClick = onFiles)
        if (vm.projectOpen) {
        Label("SECTION")
        for (rowStart in 0 until SECTION_NAMES.size step 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in rowStart until rowStart + 3) {
                    QyButton(
                        SECTION_NAMES[i], Modifier.weight(1f).height(34.dp),
                        active = vm.currentSection == i && vm.queuedSection == null || vm.currentSection == i,
                        outlined = vm.queuedSection == i,
                    ) { vm.selectSection(i) }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("TEMPO")
            Spacer(Modifier.width(6.dp))
            Text("${vm.bpm}", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
            Slider(
                value = vm.bpm.toFloat(), onValueChange = { vm.changeTempo(it.toInt()) },
                valueRange = 40f..240f, modifier = Modifier.weight(1f).height(28.dp),
                colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QyButton(
                "Q:" + when (vm.quantize) { 0 -> "OFF"; PPQ / 2 -> "1/8"; else -> "1/16" },
                Modifier.weight(1f).height(32.dp),
            ) { vm.cycleQuantize() }
            QyButton("BAR-", Modifier.weight(1f).height(32.dp)) { vm.changeBars(-1) }
            QyButton("BAR+", Modifier.weight(1f).height(32.dp)) { vm.changeBars(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            QyButton("OCT-", Modifier.weight(1f).height(32.dp)) { vm.octave = (vm.octave - 1).coerceAtLeast(-2) }
            QyButton("OCT+", Modifier.weight(1f).height(32.dp)) { vm.octave = (vm.octave + 1).coerceAtMost(2) }
            QyButton("CLEAR", Modifier.weight(1f).height(32.dp), color = Red) { vm.clearTrack() }
            QyButton("MIDI", Modifier.weight(1f).height(32.dp), onClick = onExport)
        }
        }
    }
}

@Composable
fun QyScreen(vm: QyViewModel, onExport: () -> Unit, onNew: () -> Unit, onOpen: () -> Unit,
             onSave: () -> Unit, onSaveAs: () -> Unit, onClose: () -> Unit, onLegacy: () -> Unit,
             onLicenses: () -> String) {
    var fileMenu by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var licenseText by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Bg).padding(6.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1.87f).fillMaxSize()) {
                Lcd(vm, Modifier.fillMaxSize())
                if (!vm.projectOpen) {
                    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
                        Text("PROJECT CLOSED — OPEN OR NEW", color = LcdFg, fontFamily = Mono)
                    }
                }
            }
            ControlPanel(vm, { if (vm.projectOpen) onExport() }, { fileMenu = true }, Modifier.weight(0.83f).fillMaxSize())
        }
        Spacer(Modifier.height(6.dp))
        if (vm.projectOpen) Keyboard(vm, Modifier.fillMaxWidth().height(72.dp))
    }
    if (fileMenu) {
        AlertDialog(
            onDismissRequest = { fileMenu = false },
            title = { Text("Project") },
            text = {
                Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { fileMenu = false; onNew() }) { Text("New") }
                    TextButton(onClick = { fileMenu = false; onOpen() }) { Text("Open…") }
                    if (vm.projectOpen) {
                        TextButton(onClick = { fileMenu = false; onSave() }) { Text("Save") }
                        TextButton(onClick = { fileMenu = false; onSaveAs() }) { Text("Save as…") }
                        TextButton(onClick = { fileMenu = false; onExport() }) { Text("Export MIDI…") }
                        TextButton(onClick = { fileMenu = false; onClose() }) { Text("Close") }
                    }
                    if (vm.hasLegacyProject()) {
                        TextButton(onClick = { fileMenu = false; onLegacy() }) { Text("Import previous project") }
                    }
                    TextButton(onClick = { fileMenu = false; aboutOpen = true }) { Text("About CVA MSeQ") }
                }
            },
            confirmButton = { TextButton(onClick = { fileMenu = false }) { Text("Cancel") } },
        )
    }
    if (aboutOpen) {
        AlertDialog(
            onDismissRequest = { aboutOpen = false },
            title = { Text("CVA MSeQ") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "CVA Labs Music Sequencer v1.0\nCreated by CVA Labs\n\n" +
                            "Includes GeneralUser GS by Chris Collins, TinySoundFont by Bernhard Schelling " +
                            "(based on SFZero by Steve Folta), Google Oboe, Kotlin, and AndroidX/Compose. Full license texts are " +
                            "included below. The GeneralUser GS author notes that the origins of some samples " +
                            "are uncertain.\n\n" +
                            "CVA MSeQ is an independent application and is not affiliated with or endorsed by Yamaha. " +
                            "Yamaha and QY70 are trademarks of Yamaha Corporation."
                    )
                }
            },
            confirmButton = { TextButton(onClick = { aboutOpen = false }) { Text("CLOSE") } },
            dismissButton = {
                TextButton(onClick = {
                    licenseText = onLicenses()
                    aboutOpen = false
                }) { Text("LICENSES") }
            },
        )
    }
    licenseText?.let { text ->
        AlertDialog(
            onDismissRequest = { licenseText = null },
            title = { Text("Third-party licenses") },
            text = {
                Text(
                    text,
                    Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    fontSize = 12.sp,
                )
            },
            confirmButton = { TextButton(onClick = { licenseText = null }) { Text("CLOSE") } },
        )
    }
}
