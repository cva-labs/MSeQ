package com.qy70sim.model

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Project(
    val sections: List<Section>,
    val settings: List<TrackSettings>,
    val bpm: Int,
    val quantize: Int,
)

object ProjectStore {
    fun serialize(p: Project): String {
        val root = JSONObject()
        root.put("bpm", p.bpm)
        root.put("quant", p.quantize)
        root.put("sections", JSONArray().apply {
            p.sections.forEach { s ->
                put(JSONObject().put("name", s.name).put("bars", s.bars).put("tracks", JSONArray().apply {
                    s.tracks.forEach { notes ->
                        put(JSONArray().apply {
                            notes.forEach { n -> put(JSONArray(listOf(n.tick, n.len, n.pitch, n.vel))) }
                        })
                    }
                }))
            }
        })
        root.put("settings", JSONArray().apply {
            p.settings.forEach {
                put(JSONObject().put("bank", it.bank).put("program", it.program)
                    .put("vol", it.volume.toDouble()).put("pan", it.pan.toDouble()).put("mute", it.mute))
            }
        })
        return root.toString()
    }

    fun load(file: File): Project = parse(file.readText())

    fun parse(text: String): Project {
        val root = JSONObject(text)
        val sections = root.getJSONArray("sections").let { arr ->
            (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                val tracks = s.getJSONArray("tracks").let { ta ->
                    (0 until ta.length()).map { t ->
                        val na = ta.getJSONArray(t)
                        (0 until na.length()).map { k ->
                            val n = na.getJSONArray(k)
                            Note(n.getInt(0), n.getInt(1), n.getInt(2), n.getInt(3))
                        }
                    }
                }
                Section(s.getString("name"), s.getInt("bars"), tracks)
            }
        }
        val settings = root.getJSONArray("settings").let { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrackSettings(o.getInt("bank"), o.getInt("program"), o.getDouble("vol").toFloat(),
                    o.getDouble("pan").toFloat(), o.getBoolean("mute"))
            }
        }
        val legacy = settings.size == NUM_TRACKS + 1 &&
            sections.all { it.tracks.size == NUM_TRACKS + 1 }
        require(sections.size == SECTION_NAMES.size &&
            (legacy || (settings.size == NUM_TRACKS && sections.all { it.tracks.size == NUM_TRACKS }))) {
            "Invalid project track layout"
        }
        require(sections.all { s ->
            s.bars in 1..8 && s.tracks.flatten().all {
                it.tick in 0 until s.lengthTicks && it.len in 1..s.lengthTicks &&
                    it.pitch in 0..127 && it.vel in 1..127
            }
        }) { "Invalid section or note" }
        require(settings.all { it.program in 0..127 && it.bank in 0..128 &&
            it.volume in 0f..1f && it.pan in 0f..1f }) { "Invalid track settings" }
        require(root.getInt("bpm") in 30..300 &&
            root.getInt("quant") in listOf(0, PPQ / 2, PPQ / 4)) { "Invalid project settings" }
        val result = Project(
            if (legacy) sections.map { it.copy(tracks = convertLegacyTracks(it.tracks)) } else sections,
            if (legacy) {
                val rhythm = settings[0]
                listOf(if (rhythm.bank == 128 && rhythm.program in DRUM_KIT_PROGRAMS) rhythm
                    else rhythm.copy(bank = 128, program = 0)) + settings.drop(2)
            } else settings,
            root.getInt("bpm"), root.getInt("quant")
        )
        return result
    }
}
