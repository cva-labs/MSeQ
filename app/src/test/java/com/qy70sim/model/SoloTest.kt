package com.qy70sim.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SoloTest {
    @Test
    fun soloPreservesExplicitMuteAndRestoresItWhenCleared() {
        val settings = defaultSettings().toMutableList()
        settings[2] = settings[2].copy(mute = true)
        assertEquals(listOf(false, false, true, false, false, false, false), effectiveMutes(settings, null))
        assertEquals(listOf(true, false, true, true, true, true, true), effectiveMutes(settings, 1))
        assertEquals(listOf(true, true, true, true, true, true, true), effectiveMutes(settings, 2))
        assertEquals(listOf(false, false, true, false, false, false, false), effectiveMutes(settings, null))
    }

    @Test
    fun switchingSoloImmediatelyChangesAudibleTrack() {
        val settings = defaultSettings()
        assertEquals(listOf(false, true, true, true, true, true, true), effectiveMutes(settings, 0))
        assertEquals(listOf(true, true, true, true, false, true, true), effectiveMutes(settings, 4))
    }
}
