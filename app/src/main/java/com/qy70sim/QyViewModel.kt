package com.qy70sim

import android.app.Application
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qy70sim.audio.NativeEngine
import com.qy70sim.model.DRUMS
import com.qy70sim.model.DRUM_KIT_PROGRAMS
import com.qy70sim.model.Note
import com.qy70sim.model.PPQ
import com.qy70sim.model.Project
import com.qy70sim.model.ProjectStore
import com.qy70sim.model.Section
import com.qy70sim.model.SmfWriter
import com.qy70sim.model.TRACKS
import com.qy70sim.model.TrackSettings
import com.qy70sim.model.buildEvents
import com.qy70sim.model.defaultSettings
import com.qy70sim.model.emptySections
import com.qy70sim.model.effectiveMutes
import com.qy70sim.model.toggleStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Page { PLAY, STEP, MIXER, VOICE }

class QyViewModel(app: Application) : AndroidViewModel(app) {
    var sections by mutableStateOf(emptySections()); private set
    var settings by mutableStateOf(defaultSettings()); private set
    var currentSection by mutableIntStateOf(1); private set
    var queuedSection by mutableStateOf<Int?>(null); private set
    var selectedTrack by mutableIntStateOf(0)
    var soloTrack by mutableStateOf<Int?>(null); private set
    var bpm by mutableIntStateOf(120); private set
    var quantize by mutableIntStateOf(PPQ / 4); private set
    var reverb by mutableFloatStateOf(0.25f); private set
    var octave by mutableIntStateOf(0)
    var page by mutableStateOf(Page.PLAY)

    var playing by mutableStateOf(false); private set
    var recording by mutableStateOf(false); private set
    var metronome by mutableStateOf(false); private set
    var preRoll by mutableStateOf(app.getSharedPreferences("settings", 0).getBoolean("preRoll", true)); private set
    var countInBeats by mutableIntStateOf(0); private set
    var tick by mutableIntStateOf(0); private set
    var loopLen by mutableIntStateOf(PPQ * 4); private set
    var peak by mutableFloatStateOf(0f); private set
    var latencyMs by mutableFloatStateOf(0f); private set
    var ready by mutableStateOf(false); private set
    var status by mutableStateOf("LOADING SOUNDS..."); private set
    var pressed by mutableStateOf<Set<Int>>(emptySet()); private set
    var projectOpen by mutableStateOf(true); private set
    var projectUri: Uri? = null
    private var savedProject by mutableStateOf(snapshot())
    private var requiresSave by mutableStateOf(false)
    val dirty get() = projectOpen && (requiresSave || snapshot() != savedProject)

    private val held = HashMap<Int, Int>()
    private val pendingOn = HashMap<Int, IntArray>()
    private val nameCache = HashMap<Int, String>()
    private var lastGen = 0
    private var genAtQueue = 0
    private var discardingRecorded = false
    private val projectFile = File(app.filesDir, "project.json")
    private val sfFile = File(app.filesDir, SF_NAME)

    init {
        viewModelScope.launch { boot() }
    }

    private suspend fun boot() {
        try {
            withContext(Dispatchers.IO) {
                NativeEngine.create()
                val assets = getApplication<Application>().assets
                val expected = assets.openFd(SF_NAME).use { it.length }
                if (!sfFile.exists() || sfFile.length() != expected) {
                    assets.open(SF_NAME).use { i -> sfFile.outputStream().use { o -> i.copyTo(o) } }
                }
                check(NativeEngine.loadSoundFont(sfFile.path)) { "SoundFont load failed" }
                check(NativeEngine.start()) { "Audio start failed" }
            }
        } catch (e: Exception) {
            Log.e("QyViewModel", "Audio initialization failed", e)
            status = "AUDIO ERROR"
            return
        }
        settings.indices.forEach { applyTrack(it) }
        NativeEngine.tempo(bpm.toFloat())
        NativeEngine.reverb(reverb)
        pushPattern(false, currentSection)
        ready = true
        status = ""
        poll()
    }

    private suspend fun poll() {
        val st = IntArray(9)
        val rec = IntArray(5 * 64)
        while (viewModelScope.isActive) {
            NativeEngine.state(st)
            tick = st[0]; loopLen = st[1]; playing = st[2] == 1
            countInBeats = st[8]
            peak = st[6] / 1000f
            if (st[5] > 0) latencyMs = st[4] * 1000f / st[5]
            if (st[3] != lastGen) {
                lastGen = st[3]
                queuedSection?.let { if (lastGen != genAtQueue) { currentSection = it; queuedSection = null } }
            }
            val n = NativeEngine.drainRecorded(rec)
            if (!discardingRecorded) {
                for (i in 0 until n) handleRecorded(rec[i * 5], rec[i * 5 + 1], rec[i * 5 + 3], rec[i * 5 + 4])
            } else if (!playing && n == 0) {
                discardingRecorded = false
            }
            delay(20)
        }
    }

    private fun pushPattern(atLoopEnd: Boolean, section: Int) {
        val s = sections[section]
        NativeEngine.setPattern(buildEvents(s), s.lengthTicks, 4, atLoopEnd)
    }

    /** Re-sends the pattern after an edit; an edit cancels any queued section change. */
    private fun repush() {
        queuedSection = null
        pushPattern(false, currentSection)
    }

    private fun applyTrack(t: Int) {
        val s = settings[t]
        val ch = TRACKS[t].channel
        NativeEngine.voice(ch, s.bank, s.program)
        NativeEngine.volume(ch, s.volume)
        NativeEngine.pan(ch, s.pan)
        NativeEngine.mute(t, effectiveMutes(settings, soloTrack)[t])
    }

    private fun silenceAll() = TRACKS.forEach { NativeEngine.allOff(it.channel) }

    // ----- transport -----
    fun togglePlay() {
        if (!ready) return
        if (playing || recording) {
            NativeEngine.stopTransport()
            recording = false
            countInBeats = 0
        } else NativeEngine.play()
    }

    fun stop() {
        NativeEngine.stopTransport()
        NativeEngine.rewind()
        recording = false
        countInBeats = 0
    }

    fun toggleRecord() {
        if (!ready) return
        if (!recording) {
            repush()
            recording = true
            countInBeats = if (preRoll) 8 else 0
            NativeEngine.record(true, preRoll)
        } else {
            recording = false
            countInBeats = 0
            NativeEngine.record(false)
        }
    }
    fun togglePreRoll() {
        preRoll = !preRoll
        getApplication<Application>().getSharedPreferences("settings", 0).edit().putBoolean("preRoll", preRoll).apply()
    }
    fun toggleMetronome() { metronome = !metronome; NativeEngine.metronome(metronome) }
    fun changeTempo(v: Int) { bpm = v.coerceIn(30, 300); NativeEngine.tempo(bpm.toFloat()) }

    fun selectSection(i: Int) {
        if (!ready || (i == currentSection && queuedSection == null)) return
        if (recording) {
            Toast.makeText(getApplication(), "Stop recording before changing section", Toast.LENGTH_SHORT).show()
            return
        }
        if (playing) {
            genAtQueue = lastGen
            queuedSection = i
            pushPattern(true, i)
        } else {
            queuedSection = null
            currentSection = i
            NativeEngine.rewind()
            pushPattern(false, i)
        }
    }

    // ----- keyboard -----
    fun keyDown(note: Int, vel: Int) {
        if (!ready || (TRACKS[selectedTrack].drum && DRUMS.none { it.pitch == note })) return
        if (held.containsKey(note)) return
        val t = selectedTrack
        held[note] = t
        NativeEngine.noteOn(TRACKS[t].channel, note, vel, t)
        pressed = held.keys.toSet()
    }

    fun keyUp(note: Int) {
        val t = held.remove(note) ?: return
        NativeEngine.noteOff(TRACKS[t].channel, note, t)
        pressed = held.keys.toSet()
    }

    fun keyboardBase() = (if (TRACKS[selectedTrack].drum) 36 else 48) + octave * 12

    // ----- recording -----
    private fun handleRecorded(tickAt: Int, track: Int, note: Int, vel: Int) {
        val key = track * 128 + note
        if (vel > 0) { pendingOn[key] = intArrayOf(tickAt, vel); return }
        val on = pendingOn.remove(key) ?: return
        val s = sections[currentSection]
        val len = s.lengthTicks
        val q = quantize
        var start = on[0]
        var dur = tickAt - on[0]
        if (dur < 0) dur += len
        if (q > 0) {
            start = ((start + q / 2) / q) * q
            dur = maxOf(q, ((dur + q / 2) / q) * q)
        }
        start %= len
        dur = minOf(maxOf(dur, 30), len - start)
        updateSection(currentSection) { sec ->
            sec.copy(tracks = sec.tracks.toMutableList().also { it[track] = it[track] + Note(start, dur, note, on[1]) })
        }
    }

    private fun updateSection(i: Int, f: (Section) -> Section) {
        sections = sections.toMutableList().also { it[i] = f(it[i]) }
        repush()
    }

    // ----- editing -----
    fun toggleStepNote(bar: Int, step: Int, pitch: Int) {
        if (!ready) return
        val section = sections[currentSection]
        if (bar !in 0 until section.bars || step !in 0 until 16 || pitch !in 0..127) return
        val track = selectedTrack
        if (TRACKS[track].drum && DRUMS.none { it.pitch == pitch }) return
        NativeEngine.allOff(TRACKS[track].channel)
        updateSection(currentSection) { s ->
            s.copy(tracks = s.tracks.toMutableList().also {
                it[track] = toggleStep(it[track], bar, step, pitch)
            })
        }
    }

    fun clearTrack() {
        val t = selectedTrack
        NativeEngine.allOff(TRACKS[t].channel)
        updateSection(currentSection) { s -> s.copy(tracks = s.tracks.toMutableList().also { it[t] = emptyList() }) }
    }

    fun changeBars(delta: Int) {
        updateSection(currentSection) { s ->
            val bars = (s.bars + delta).coerceIn(1, 8)
            val len = bars * 4 * PPQ
            s.copy(bars = bars, tracks = s.tracks.map { notes ->
                notes.filter { it.tick < len }.map { it.copy(len = minOf(it.len, len - it.tick)) }
            })
        }
    }

    fun cycleQuantize() { quantize = when (quantize) { 0 -> PPQ / 2; PPQ / 2 -> PPQ / 4; else -> 0 } }

    // ----- mixer / voices -----
    private fun updateTrack(t: Int, f: (TrackSettings) -> TrackSettings) {
        settings = settings.toMutableList().also { it[t] = f(it[t]) }
    }

    fun setVoice(t: Int, bank: Int, program: Int) {
        updateTrack(t) { it.copy(bank = bank, program = program) }
        NativeEngine.voice(TRACKS[t].channel, bank, program)
    }

    fun setVolume(t: Int, v: Float) {
        updateTrack(t) { it.copy(volume = v) }
        NativeEngine.volume(TRACKS[t].channel, v)
    }

    fun setPan(t: Int, p: Float) {
        updateTrack(t) { it.copy(pan = p) }
        NativeEngine.pan(TRACKS[t].channel, p)
    }

    fun toggleMute(t: Int) {
        val before = effectiveMutes(settings, soloTrack)
        updateTrack(t) { it.copy(mute = !it.mute) }
        applyMuteChanges(before)
    }

    fun toggleSolo(t: Int) {
        val before = effectiveMutes(settings, soloTrack)
        soloTrack = if (soloTrack == t) null else t
        applyMuteChanges(before)
    }

    fun isEffectivelyMuted(t: Int) = effectiveMutes(settings, soloTrack)[t]

    private fun applyMuteChanges(before: List<Boolean>) {
        val after = effectiveMutes(settings, soloTrack)
        for (muted in listOf(true, false)) {
            after.indices.filter { after[it] == muted && before[it] != muted }.forEach { t ->
                NativeEngine.mute(t, muted)
                if (muted) NativeEngine.allOff(TRACKS[t].channel)
            }
        }
    }

    fun changeReverb(v: Float) { reverb = v; NativeEngine.reverb(v) }

    fun voiceName(bank: Int, program: Int): String {
        if (!ready) return "---"
        val key = bank * 128 + program
        return nameCache.getOrPut(key) { NativeEngine.presetName(bank, program) }.ifEmpty { "---" }
    }

    /** Programs available in the SoundFont for a track: drum kits or melodic voices. */
    fun voiceList(drum: Boolean): List<Int> {
        if (!ready) return emptyList()
        val bank = if (drum) 128 else 0
        return (0..127).filter {
            (!drum || it in DRUM_KIT_PROGRAMS) && NativeEngine.presetName(bank, it).isNotEmpty()
        }
    }

    // ----- project -----
    fun snapshot() = Project(sections, settings, bpm, quantize)

    fun exportMidi(): ByteArray =
        SmfWriter.write(sections, bpm, settings)

    fun saved(project: Project) {
        savedProject = project
        requiresSave = false
    }

    fun legacyProject(): Project = ProjectStore.load(projectFile)
    fun hasLegacyProject() = projectFile.exists()

    fun setProject(project: Project?, markSaved: Boolean = true) {
        stop()
        NativeEngine.record(false)
        NativeEngine.metronome(false)
        silenceAll()
        held.clear()
        pressed = emptySet()
        pendingOn.clear()
        discardingRecorded = true
        recording = false
        countInBeats = 0
        metronome = false
        playing = false
        queuedSection = null
        val next = project ?: Project(emptySections(), defaultSettings(), 120, PPQ / 4)
        sections = next.sections
        settings = next.settings
        soloTrack = null
        bpm = next.bpm
        quantize = next.quantize
        currentSection = 1
        selectedTrack = 0
        tick = 0
        projectOpen = project != null
        projectUri = null
        savedProject = next
        requiresSave = !markSaved
        settings.indices.forEach { applyTrack(it) }
        NativeEngine.tempo(bpm.toFloat())
        pushPattern(false, currentSection)
    }

    override fun onCleared() {
        NativeEngine.stop()
        NativeEngine.destroy()
    }

    companion object {
        const val SF_NAME = "GeneralUser-GS.sf2"
    }
}
