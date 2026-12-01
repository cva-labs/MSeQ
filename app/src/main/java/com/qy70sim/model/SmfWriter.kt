package com.qy70sim.model

import java.io.ByteArrayOutputStream

/** Standard MIDI File (format 1) writer. Sections play once in their displayed order. */
object SmfWriter {
    private fun ByteArrayOutputStream.u16(v: Int) { write(v shr 8); write(v) }
    private fun ByteArrayOutputStream.u32(v: Int) { u16(v ushr 16); u16(v and 0xFFFF) }

    private fun ByteArrayOutputStream.vlq(value: Int) {
        var v = value
        val bytes = ArrayList<Int>()
        bytes += v and 0x7F
        v = v shr 7
        while (v > 0) { bytes += (v and 0x7F) or 0x80; v = v shr 7 }
        bytes.reversed().forEach { write(it) }
    }

    private fun chunk(out: ByteArrayOutputStream, body: ByteArrayOutputStream) {
        out.write("MTrk".toByteArray())
        out.u32(body.size())
        out.write(body.toByteArray())
    }

    fun write(sections: List<Section>, bpm: Int, settings: List<TrackSettings>): ByteArray {
        var offset = 0
        val events = ArrayList<Int>()
        sections.forEach { section ->
            val sectionEvents = buildEvents(section)
            for (i in sectionEvents.indices step 5) {
                events.add(sectionEvents[i] + offset)
                for (j in 1..4) events.add(sectionEvents[i + j])
            }
            offset += section.lengthTicks
        }
        val totalTicks = offset
        val used = (0 until NUM_TRACKS).filter { t -> sections.any { it.tracks[t].isNotEmpty() } }
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray())
        out.u32(6); out.u16(1); out.u16(1 + used.size); out.u16(PPQ)

        val meta = ByteArrayOutputStream()
        val us = 60_000_000 / bpm
        meta.vlq(0); meta.write(byteArrayOf(0xFF.toByte(), 0x51, 0x03, (us shr 16).toByte(), (us shr 8).toByte(), us.toByte()))
        meta.vlq(0); meta.write(byteArrayOf(0xFF.toByte(), 0x58, 0x04, 4, 2, 24, 8))
        var markerTick = 0
        sections.forEach { section ->
            val name = section.name.toByteArray(Charsets.UTF_8)
            meta.vlq(markerTick); meta.write(0xFF); meta.write(0x06); meta.vlq(name.size); meta.write(name)
            markerTick = section.lengthTicks
        }
        meta.vlq(markerTick); meta.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
        chunk(out, meta)

        for (t in used) {
            val def = TRACKS[t]
            val ch = if (def.drum) 9 else def.channel
            val s = settings[t]
            val body = ByteArrayOutputStream()
            body.vlq(0); body.write(byteArrayOf(0xFF.toByte(), 0x03, def.name.length.toByte())); body.write(def.name.toByteArray())
            if (!def.drum) { body.vlq(0); body.write(byteArrayOf((0xB0 or ch).toByte(), 0, 0)) }
            body.vlq(0); body.write(byteArrayOf((0xC0 or ch).toByte(), s.program.toByte()))
            body.vlq(0); body.write(byteArrayOf((0xB0 or ch).toByte(), 7, (s.volume * 127).toInt().toByte()))
            body.vlq(0); body.write(byteArrayOf((0xB0 or ch).toByte(), 10, (s.pan * 127).toInt().toByte()))

            val ev = (0 until events.size / 5).filter { events[it * 5 + 1] == t }
                .sortedWith(compareBy({ events[it * 5] }, { if (events[it * 5 + 4] == 0) 0 else 1 }))
            var last = 0
            for (i in ev) {
                val tick = events[i * 5]
                val note = events[i * 5 + 3]
                val vel = events[i * 5 + 4]
                body.vlq(tick - last); last = tick
                body.write(byteArrayOf((if (vel > 0) 0x90 or ch else 0x80 or ch).toByte(), note.toByte(), vel.toByte()))
            }
            body.vlq(maxOf(0, totalTicks - last)); body.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
            chunk(out, body)
        }
        return out.toByteArray()
    }
}
