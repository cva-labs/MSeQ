package com.qy70sim.audio

/** Thin JNI wrapper. All note/transport calls are lock-free enqueues to the native audio thread. */
object NativeEngine {
    init {
        System.loadLibrary("qy70engine")
    }

    // Must match qy70::Cmd::Type order.
    private const val NOTE_ON = 0
    private const val NOTE_OFF = 1
    private const val VOICE = 2
    private const val CH_VOLUME = 3
    private const val CH_PAN = 4
    private const val ALL_OFF = 5
    private const val PLAY = 6
    private const val STOP = 7
    private const val REWIND = 8
    private const val TEMPO = 9
    private const val MUTE = 10
    private const val RECORD = 11
    private const val METRONOME = 12
    private const val REVERB = 13
    private const val MASTER = 14

    private external fun nativeCreate()
    private external fun nativeDestroy()
    private external fun nativeLoadSoundFont(path: String): Boolean
    private external fun nativeStart(): Boolean
    private external fun nativeStop()
    private external fun nativeSend(type: Int, ch: Int, a: Int, b: Int, c: Int, f: Float)
    private external fun nativeSetPattern(events: IntArray, length: Int, beatsPerBar: Int, atLoopEnd: Boolean)
    private external fun nativeGetState(out: IntArray)
    private external fun nativeDrainRecorded(out: IntArray): Int
    private external fun nativePresetName(bank: Int, program: Int): String

    fun create() = nativeCreate()
    fun destroy() = nativeDestroy()
    fun loadSoundFont(path: String) = nativeLoadSoundFont(path)
    fun start() = nativeStart()
    fun stop() = nativeStop()

    fun noteOn(ch: Int, note: Int, vel: Int, track: Int) = nativeSend(NOTE_ON, ch, note, vel, track, 0f)
    fun noteOff(ch: Int, note: Int, track: Int) = nativeSend(NOTE_OFF, ch, note, 0, track, 0f)
    fun voice(ch: Int, bank: Int, program: Int) = nativeSend(VOICE, ch, bank, program, 0, 0f)
    fun volume(ch: Int, v: Float) = nativeSend(CH_VOLUME, ch, 0, 0, 0, v)
    fun pan(ch: Int, p: Float) = nativeSend(CH_PAN, ch, 0, 0, 0, p)
    fun allOff(ch: Int) = nativeSend(ALL_OFF, ch, 0, 0, 0, 0f)
    fun play() = nativeSend(PLAY, 0, 0, 0, 0, 0f)
    fun stopTransport() = nativeSend(STOP, 0, 0, 0, 0, 0f)
    fun rewind() = nativeSend(REWIND, 0, 0, 0, 0, 0f)
    fun tempo(bpm: Float) = nativeSend(TEMPO, 0, 0, 0, 0, bpm)
    fun mute(track: Int, muted: Boolean) = nativeSend(MUTE, 0, track, if (muted) 1 else 0, 0, 0f)
    fun record(on: Boolean, preRoll: Boolean = false) =
        nativeSend(RECORD, 0, if (on) 1 else 0, if (preRoll) 1 else 0, 0, 0f)
    fun metronome(on: Boolean) = nativeSend(METRONOME, 0, if (on) 1 else 0, 0, 0, 0f)
    fun reverb(level: Float) = nativeSend(REVERB, 0, 0, 0, 0, level)
    fun master(gain: Float) = nativeSend(MASTER, 0, 0, 0, 0, gain)

    /** events: 5 ints each (tick, track, channel, note, velocity; velocity 0 = note-off). */
    fun setPattern(events: IntArray, length: Int, beatsPerBar: Int, atLoopEnd: Boolean) =
        nativeSetPattern(events, length, beatsPerBar, atLoopEnd)

    /** out: tick, loopLen, playing, patternGeneration, latencyFrames, sampleRate, peak*1000, sfLoaded, countInBeats */
    fun state(out: IntArray) = nativeGetState(out)

    /** out: 5 ints per event (tick, track, channel, note, velocity). Returns event count. */
    fun drainRecorded(out: IntArray) = nativeDrainRecorded(out)

    fun presetName(bank: Int, program: Int) = nativePresetName(bank, program)
}
