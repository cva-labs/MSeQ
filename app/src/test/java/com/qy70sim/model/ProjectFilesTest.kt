package com.qy70sim.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream

class ProjectFilesTest {
    @Test
    fun blankProjectRoundTrips() {
        val sections = emptySections()
        assertTrue(sections.all { section -> section.tracks.all { it.isEmpty() } })
        val project = Project(sections, defaultSettings(), 120, PPQ / 4)
        assertEquals(project, ProjectStore.parse(ProjectStore.serialize(project)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidTempo() {
        val project = Project(emptySections(), defaultSettings(), 0, PPQ / 4)
        ProjectStore.parse(ProjectStore.serialize(project))
    }

    @Test
    fun midiContainsAllSectionsInOrderWithOffsets() {
        val sections = emptySections().toMutableList()
        fun withNote(s: Section, pitch: Int): Section {
            val tracks = s.tracks.toMutableList()
            tracks[1] = listOf(Note(0, STEP_TICKS, pitch, 100))
            return s.copy(tracks = tracks)
        }
        sections[0] = withNote(sections[0], 60)
        sections[1] = withNote(sections[1], 64).copy(bars = 2)
        val data = SmfWriter.write(sections, 120, defaultSettings())
        val input = DataInputStream(data.inputStream())
        assertEquals(0x4d546864, input.readInt())
        assertEquals(6, input.readInt())
        assertEquals(1, input.readUnsignedShort())
        val trackCount = input.readUnsignedShort()
        assertEquals(PPQ, input.readUnsignedShort())
        val notes = mutableListOf<Pair<Int, Int>>()
        val markers = mutableListOf<Pair<Int, String>>()
        val endTicks = mutableListOf<Int>()
        repeat(trackCount) {
            assertEquals(0x4d54726b, input.readInt())
            val track = DataInputStream(input.readNBytesCompat(input.readInt()).inputStream())
            var tick = 0
            while (track.available() > 0) {
                tick += track.vlq()
                val status = track.readUnsignedByte()
                if (status == 0xff) {
                    val type = track.readUnsignedByte()
                    val bytes = track.readNBytesCompat(track.vlq())
                    if (type == 6) markers += tick to String(bytes, Charsets.UTF_8)
                    if (type == 0x2f) endTicks += tick
                } else {
                    val first = track.readUnsignedByte()
                    val second = if (status and 0xf0 != 0xc0) track.readUnsignedByte() else 0
                    if (status and 0xf0 == 0x90 && second > 0) notes += tick to first
                }

            }
        }

        assertEquals(listOf(0 to 60, PPQ * 4 to 64), notes)
        assertEquals(sections.map { it.name }, markers.map { it.second })
        assertEquals(listOf(0, 1920, 5760, 7680, 9600, 11520), markers.map { it.first })
        assertTrue(endTicks.all { it == sections.sumOf { section -> section.lengthTicks } })
    }

    @Test
    fun oldChordFieldsDoNotTransposeStoredNotes() {
        val sections = emptySections().toMutableList()
        val tracks = sections[0].tracks.toMutableList()
        tracks[1] = listOf(Note(0, 120, 64, 90))
        sections[0] = sections[0].copy(tracks = tracks)
        val project = Project(sections, defaultSettings(), 120, PPQ / 4)
        val oldJson = org.json.JSONObject(ProjectStore.serialize(project))
            .put("root", 2).put("type", "MIN").toString()
        val loaded = ProjectStore.parse(oldJson)
        assertEquals(project, loaded)
        assertEquals(64, buildEvents(loaded.sections[0])[3])
        assertTrue(!org.json.JSONObject(ProjectStore.serialize(loaded)).has("root"))
    }

    private fun DataInputStream.vlq(): Int {
        var result = 0
        do {
            val b = readUnsignedByte()
            result = (result shl 7) or (b and 0x7f)
        } while (b and 0x80 != 0)
        return result
    }

    private fun DataInputStream.readNBytesCompat(length: Int): ByteArray =
        ByteArray(length).also { readFully(it) }
}
