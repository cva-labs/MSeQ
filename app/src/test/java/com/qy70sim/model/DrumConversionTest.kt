package com.qy70sim.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrumConversionTest {
    @Test
    fun combinesRhythmsAndKeepsMelodicTracks() {
        val kick = Note(0, 80, 36, 90)
        val snare = Note(120, 80, 38, 70)
        val bass = Note(0, 120, 36, 100)
        val legacy = listOf(
            listOf(kick, Note(10, 20, 70, 50)),
            listOf(kick.copy(vel = 80), snare),
            listOf(bass),
        ) + List(5) { emptyList() }
        val result = convertLegacyTracks(legacy)
        assertEquals(NUM_TRACKS, result.size)
        assertEquals(listOf(kick, snare), result[0])
        assertEquals(listOf(bass), result[1])
        assertTrue(result.drop(2).all { it.isEmpty() })
    }

    @Test
    fun defaultsContainOnlyTheEightDrums() {
        val pitches = DRUMS.map { it.pitch }.toSet()
        assertEquals(8, pitches.size)
        defaultSections().forEach { section ->
            assertEquals(NUM_TRACKS, section.tracks.size)
            assertTrue(section.tracks[0].all { it.pitch in pitches })
        }
        assertEquals(NUM_TRACKS, defaultSettings().size)
    }
}
