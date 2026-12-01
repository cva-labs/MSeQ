#pragma once
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>
#include <oboe/Oboe.h>

struct tsf;

namespace qy70 {

constexpr int PPQ = 480;
constexpr int NUM_CH = 16;

// Flat pattern event, sorted by tick. vel == 0 means note-off.
struct SeqEvent {
    int32_t tick;
    uint8_t track;
    uint8_t ch;
    uint8_t note;
    uint8_t vel;
};

struct Pattern {
    std::vector<SeqEvent> events;
    int32_t lengthTicks = PPQ * 4;
    int32_t beatsPerBar = 4;
};

struct RecEvent {
    int32_t tick;
    uint8_t track;
    uint8_t ch;
    uint8_t note;
    uint8_t vel;
};

// Single-producer / single-consumer lock-free ring.
template <typename T, size_t N>
class Spsc {
public:
    bool push(const T &v) {
        size_t h = head_.load(std::memory_order_relaxed);
        size_t n = (h + 1) % N;
        if (n == tail_.load(std::memory_order_acquire)) return false;
        buf_[h] = v;
        head_.store(n, std::memory_order_release);
        return true;
    }
    bool pop(T &v) {
        size_t t = tail_.load(std::memory_order_relaxed);
        if (t == head_.load(std::memory_order_acquire)) return false;
        v = buf_[t];
        tail_.store((t + 1) % N, std::memory_order_release);
        return true;
    }
private:
    T buf_[N];
    std::atomic<size_t> head_{0};
    std::atomic<size_t> tail_{0};
};

struct Cmd {
    enum Type : uint8_t {
        NoteOn, NoteOff, Voice, ChVolume, ChPan, AllOff, Play, Stop, Rewind, Tempo,
        Mute, Record, Metronome, ReverbLevel, MasterGain, Controller, Bend
    } type;
    uint8_t ch = 0;
    int32_t a = 0;
    int32_t b = 0;
    int32_t c = 0;
    float f = 0;
};

class Engine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    Engine();
    ~Engine();

    bool loadSoundFont(const char *path);
    bool start();
    void stop();

    void send(const Cmd &c);
    void setPattern(std::shared_ptr<Pattern> p, bool atLoopEnd);
    int drainRecorded(int32_t *out, int maxEvents);

    int32_t tick() const { return tick_.load(std::memory_order_relaxed); }
    int32_t loopLength() const { return loopLen_.load(std::memory_order_relaxed); }
    bool playing() const { return playing_.load(std::memory_order_relaxed); }
    int32_t patternGeneration() const { return patGen_.load(std::memory_order_relaxed); }
    int32_t latencyFrames() const { return latencyFrames_.load(std::memory_order_relaxed); }
    int32_t sampleRate() const { return sampleRate_; }
    bool soundFontLoaded() const { return sf_ != nullptr; }
    float peak() const { return peak_.load(std::memory_order_relaxed); }
    int32_t countInBeats() const { return countInBeats_.load(std::memory_order_relaxed); }
    // Reads preset names only; the SoundFont is immutable after loading.
    const char *presetName(int bank, int program) const;

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *, void *audioData, int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream *, oboe::Result) override;

private:
    struct Reverb;

    void applyCmd(const Cmd &c);
    void fire(const SeqEvent &e);
    void renderChunk(float *out, int frames);
    void advance(double ticks);
    void click(int beat);
    void endRecording();
    void adoptPending();
    bool openStream();

    std::shared_ptr<oboe::AudioStream> stream_;
    tsf *sf_ = nullptr;
    int32_t sampleRate_ = 48000;

    Spsc<Cmd, 2048> cmds_;
    std::mutex cmdProducerMutex_;
    Spsc<RecEvent, 1024> rec_;

    std::mutex patMutex_;
    std::shared_ptr<Pattern> pending_;
    std::atomic<bool> hasPending_{false};
    bool pendingAtLoopEnd_ = false;
    std::shared_ptr<Pattern> current_;
    // Replaced patterns are parked here so they are freed off the audio thread.
    std::vector<std::shared_ptr<Pattern>> retired_;

    std::atomic<int32_t> tick_{0};
    std::atomic<int32_t> loopLen_{PPQ * 4};
    std::atomic<bool> playing_{false};
    std::atomic<int32_t> patGen_{0};
    std::atomic<int32_t> latencyFrames_{0};
    std::atomic<float> peak_{0};
    std::atomic<int32_t> countInBeats_{0};

    // Audio-thread state
    double tickPos_ = 0;
    size_t evIdx_ = 0;
    double bpm_ = 120;
    bool recording_ = false;
    double countInTicks_ = -1;
    int countInBeat_ = -1;
    uint8_t recordedNotes_[NUM_CH][128]{};
    bool metronome_ = false;
    int lastBeat_ = -1;
    uint32_t muteMask_ = 0;
    float masterGain_ = 0.9f;
    std::unique_ptr<Reverb> reverb_;
    float reverbLevel_ = 0.25f;
};

}  // namespace qy70
