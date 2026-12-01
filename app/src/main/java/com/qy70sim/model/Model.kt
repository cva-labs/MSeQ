package com.qy70sim.model

import kotlin.math.roundToInt

const val PPQ = 480
const val NUM_TRACKS = 7

data class Drum(val name: String, val pitch: Int)
val DRUMS = listOf(
    Drum("BD", 36), Drum("SD", 38), Drum("HH Closed", 42), Drum("HH Open", 46),
    Drum("Tom1", 50), Drum("Tom2", 47), Drum("Ride", 51), Drum("Crash", 49),
)
// The GeneralUser GS SFX kit does not contain kick or snare at the GM pitches.
val DRUM_KIT_PROGRAMS = setOf(0, 1, 2, 8, 16, 24, 25, 26, 32, 40, 48, 127)

class TrackDef(val name: String, val channel: Int, val drum: Boolean)

/** One rhythm track and six melodic tracks. */
val TRACKS = listOf(
    TrackDef("RHY", 9, true),
    TrackDef("BASS", 1, false),
    TrackDef("CHD1", 2, false),
    TrackDef("CHD2", 3, false),
    TrackDef("PAD", 4, false),
    TrackDef("PHR1", 5, false),
    TrackDef("PHR2", 6, false),
)

/** Converts the former two-rhythm-track layout, keeping supported drum onsets. */
fun convertLegacyTracks(tracks: List<List<Note>>): List<List<Note>> {
    require(tracks.size == NUM_TRACKS + 1)
    val pitches = DRUMS.map { it.pitch }.toSet()
    val rhythm = (tracks[0] + tracks[1]).filter { it.pitch in pitches }
        .distinctBy { it.tick to it.pitch }
    return listOf(rhythm) + tracks.drop(2)
}

val SECTION_NAMES = listOf("INTRO", "MAIN A", "MAIN B", "FILL AB", "FILL BA", "ENDING")
val ROOT_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

data class Note(val tick: Int, val len: Int, val pitch: Int, val vel: Int)

const val STEP_TICKS = PPQ / 4
const val STEPS_PER_BAR = 16

/** A cell represents note onsets within a sixteenth, including unquantized recordings. */
fun toggleStep(notes: List<Note>, bar: Int, step: Int, pitch: Int): List<Note> {
    val start = (bar * STEPS_PER_BAR + step) * STEP_TICKS
    val matches = notes.filter { it.pitch == pitch && it.tick in start until start + STEP_TICKS }
    return if (matches.isNotEmpty()) {
        notes.filterNot { it.pitch == pitch && it.tick in start until start + STEP_TICKS }
    } else {
        notes + Note(start, STEP_TICKS, pitch, 100)
    }
}

data class Section(val name: String, val bars: Int, val tracks: List<List<Note>>) {
    val lengthTicks get() = bars * 4 * PPQ
}

fun emptySections(): List<Section> = SECTION_NAMES.map { name ->
    Section(name, 1, List(NUM_TRACKS) { emptyList() })
}

data class TrackSettings(
    val bank: Int,
    val program: Int,
    val volume: Float,
    val pan: Float,
    val mute: Boolean = false,
)

fun effectiveMutes(settings: List<TrackSettings>, soloTrack: Int?): List<Boolean> =
    settings.mapIndexed { index, track -> track.mute || (soloTrack != null && soloTrack != index) }

/** Flattens a section into engine events (5 ints each: tick, track, channel, note, velocity). */
fun buildEvents(s: Section): IntArray {
    val out = ArrayList<Int>()
    val len = s.lengthTicks
    s.tracks.forEachIndexed { t, notes ->
        val def = TRACKS[t]
        for (n in notes) {
            val on = n.tick
            val off = minOf(n.tick + maxOf(n.len, 1), len - 1)
            if (on >= len - 1 || off <= on) continue
            val p = n.pitch
            out += listOf(on, t, def.channel, p, n.vel.coerceIn(1, 127))
            out += listOf(off, t, def.channel, p, 0)
        }
    }
    return out.toIntArray()
}

private fun nt(beat: Double, len: Double, pitch: Int, vel: Int = 100) =
    Note((beat * PPQ).roundToInt(), (len * PPQ).roundToInt(), pitch, vel)

private const val KICK = 36
private const val SNARE = 38
private const val SIDE = 37
private const val CHAT = 42
private const val OHAT = 46
private const val TOM_H = 50
private const val TOM_M = 47
private const val TOM_L = 43
private const val CRASH = 49
private const val TAMB = 54
private const val SHAKER = 70

private val CHORD = listOf(60, 64, 67)
private val PAD_CHORD = listOf(55, 60, 64)

private fun perBar(bars: Int, f: (Double) -> List<Note>) = (0 until bars).flatMap { f(it * 4.0) }

private fun mainA(): List<List<Note>> {
    val bars = 2
    val rhy1 = perBar(bars) { b ->
        listOf(nt(b, .25, KICK, 110), nt(b + 1, .25, SNARE, 105), nt(b + 2, .25, KICK, 105),
            nt(b + 2.5, .25, KICK, 85), nt(b + 3, .25, SNARE, 105)) +
            (0 until 8).map { nt(b + it * .5, .2, CHAT, if (it % 2 == 0) 90 else 65) }
    }
    val rhy2 = perBar(bars) { b -> (0 until 16).map { nt(b + it * .25, .1, SHAKER, if (it % 2 == 0) 50 else 32) } }
    val bass = perBar(bars) { b ->
        listOf(36 to 0.0, 36 to 0.5, 43 to 1.5, 36 to 2.0, 36 to 2.5, 48 to 3.0, 43 to 3.5)
            .map { (p, at) -> nt(b + at, .45, p, 100) }
    }
    val chd1 = perBar(bars) { b ->
        listOf(0.0 to .75, 1.5 to .4, 2.5 to .4).flatMap { (at, l) -> CHORD.map { nt(b + at, l, it, 85) } }
    }
    val chd2 = perBar(bars) { b ->
        listOf(60, 64, 67, 72, 67, 64, 60, 64).mapIndexed { i, p -> nt(b + i * .5, .45, p, 70) }
    }
    val pad = perBar(bars) { b -> PAD_CHORD.map { nt(b, 3.95, it, 60) } }
    return listOf(rhy1, rhy2, bass, chd1, chd2, pad, emptyList(), emptyList())
}

private fun mainB(): List<List<Note>> {
    val bars = 2
    val rhy1 = perBar(bars) { b ->
        listOf(nt(b, .25, CRASH, 100).takeIf { b == 0.0 }, nt(b, .25, KICK, 115), nt(b + .75, .25, KICK, 90),
            nt(b + 1, .25, SNARE, 110), nt(b + 2, .25, KICK, 110), nt(b + 2.75, .25, KICK, 90),
            nt(b + 3, .25, SNARE, 110), nt(b + 3.5, .25, OHAT, 85)).filterNotNull() +
            (0 until 7).map { nt(b + it * .5, .2, CHAT, if (it % 2 == 0) 95 else 70) }
    }
    val rhy2 = perBar(bars) { b -> listOf(1.0, 3.0).map { nt(b + it, .2, TAMB, 80) } }
    val bass = perBar(bars) { b ->
        (0 until 8).map { nt(b + it * .5, .4, if (it % 4 == 3) 48 else 36, if (it % 2 == 0) 105 else 85) }
    }
    val chd1 = perBar(bars) { b -> (0 until 4).flatMap { i -> CHORD.map { nt(b + i + .5, .4, it, 90) } } }
    val chd2 = perBar(bars) { b -> listOf(0.0, 1.5, 2.5, 3.0).flatMap { at -> listOf(48, 55, 60).map { nt(b + at, .45, it, 90) } } }
    val pad = perBar(bars) { b -> PAD_CHORD.map { nt(b, 3.95, it, 70) } }
    return listOf(rhy1, rhy2, bass, chd1, chd2, pad, emptyList(), emptyList())
}

private fun intro(): List<List<Note>> {
    val rhy1 = (0 until 4).map { nt(it.toDouble(), .2, CHAT, 80) } + nt(0.0, .25, KICK, 100) +
        listOf(nt(2.0, .25, SIDE, 90), nt(3.0, .25, SIDE, 90), nt(3.5, .25, SIDE, 100))
    val chd2 = listOf(60, 64, 67, 72, 67, 64, 60, 64).mapIndexed { i, p -> nt(i * .5, .45, p, 55) }
    val pad = PAD_CHORD.map { nt(0.0, 3.95, it, 55) }
    return listOf(rhy1, emptyList(), emptyList(), emptyList(), chd2, pad, emptyList(), emptyList())
}

private fun fillAB(): List<List<Note>> {
    val rhy1 = listOf(nt(0.0, .25, KICK, 110), nt(1.0, .25, SNARE, 105), nt(1.5, .25, SNARE, 90),
        nt(2.0, .25, TOM_H, 105), nt(2.5, .25, TOM_H, 95), nt(3.0, .25, TOM_M, 105),
        nt(3.25, .25, TOM_M, 95), nt(3.5, .25, TOM_L, 110), nt(3.75, .25, TOM_L, 110))
    val bass = listOf(nt(0.0, .9, 36, 100), nt(2.0, .9, 36, 100))
    val chd1 = CHORD.map { nt(0.0, .75, it, 90) }
    val pad = PAD_CHORD.map { nt(0.0, 3.95, it, 65) }
    return listOf(rhy1, emptyList(), bass, chd1, emptyList(), pad, emptyList(), emptyList())
}

private fun fillBA(): List<List<Note>> {
    val rhy1 = listOf(nt(0.0, .25, KICK, 110), nt(1.0, .25, SNARE, 100), nt(2.0, .25, KICK, 105)) +
        (0 until 8).map { nt(2.0 + it * .25, .2, SNARE, 60 + it * 8) } + nt(3.75, .2, CRASH, 100)
    val bass = listOf(nt(0.0, .9, 36, 100), nt(1.0, .9, 36, 90), nt(2.0, 1.9, 43, 100))
    val pad = PAD_CHORD.map { nt(0.0, 3.95, it, 65) }
    return listOf(rhy1, emptyList(), bass, emptyList(), emptyList(), pad, emptyList(), emptyList())
}

private fun ending(): List<List<Note>> {
    val rhy1 = listOf(nt(0.0, .5, CRASH, 110), nt(0.0, .25, KICK, 120), nt(1.0, .25, SNARE, 105),
        nt(1.5, .25, KICK, 100), nt(2.0, .25, SNARE, 110))
    val bass = listOf(nt(0.0, 3.0, 36, 110))
    val chd1 = CHORD.map { nt(0.0, 3.0, it, 100) }
    val chd2 = listOf(48, 55, 60, 64).map { nt(0.0, 3.0, it, 90) }
    val pad = PAD_CHORD.map { nt(0.0, 3.95, it, 70) }
    return listOf(rhy1, emptyList(), bass, chd1, chd2, pad, emptyList(), emptyList())
}

fun defaultSections(): List<Section> = listOf(
    Section("INTRO", 1, intro()),
    Section("MAIN A", 2, mainA()),
    Section("MAIN B", 2, mainB()),
    Section("FILL AB", 1, fillAB()),
    Section("FILL BA", 1, fillBA()),
    Section("ENDING", 1, ending()),
).map { it.copy(tracks = convertLegacyTracks(it.tracks)) }

fun defaultSettings(): List<TrackSettings> = listOf(
    TrackSettings(128, 0, 0.9f, 0.5f),
    TrackSettings(0, 33, 0.9f, 0.5f),
    TrackSettings(0, 4, 0.75f, 0.4f),
    TrackSettings(0, 27, 0.7f, 0.65f),
    TrackSettings(0, 89, 0.6f, 0.5f),
    TrackSettings(0, 81, 0.8f, 0.5f),
    TrackSettings(0, 48, 0.7f, 0.5f),
)
