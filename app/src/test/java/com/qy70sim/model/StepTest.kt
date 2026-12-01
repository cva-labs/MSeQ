package com.qy70sim.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepTest {
    @Test
    fun insertsAtSelectedBarAndStep() {
        val notes = toggleStep(emptyList(), 1, 15, 60)
        assertEquals(listOf(Note(31 * STEP_TICKS, STEP_TICKS, 60, 100)), notes)
        assertTrue(toggleStep(notes, 1, 15, 60).isEmpty())
    }

    @Test
    fun removesUnquantizedOnsetsWithoutChangingOtherNotes() {
        val otherPitch = Note(10, 300, 61, 90)
        val otherStep = Note(STEP_TICKS, 50, 60, 80)
        val notes = listOf(Note(1, 400, 60, 70), Note(119, 90, 60, 60), otherPitch, otherStep)
        assertEquals(listOf(otherPitch, otherStep), toggleStep(notes, 0, 0, 60))
    }

    @Test
    fun stepNotesPlayAtTheirOriginalPitches() {
        val tracks = List(NUM_TRACKS) { emptyList<Note>() }.toMutableList()
        tracks[0] = toggleStep(emptyList(), 0, 0, 36)
        tracks[1] = toggleStep(emptyList(), 0, 1, 60)
        val events = buildEvents(Section("test", 1, tracks)).toList()
        assertEquals(listOf(0, 0, 9, 36, 100), events.take(5))
        assertEquals(listOf(STEP_TICKS, 1, 1, 60, 100), events.drop(10).take(5))
    }
}
