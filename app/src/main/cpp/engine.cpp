#define TSF_IMPLEMENTATION
#include "tsf.h"
#include "engine.h"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <android/log.h>

#define LOG_TAG "qy70"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace qy70 {

// Small Freeverb-style stereo reverb.
struct Engine::Reverb {
    struct Comb {
        std::vector<float> buf;
        size_t idx = 0;
        float store = 0;
        float process(float in) {
            float out = buf[idx];
            store = out * 0.8f + store * 0.2f;
            buf[idx] = in + store * 0.84f;
            if (++idx >= buf.size()) idx = 0;
            return out;
        }
    };
    struct Allpass {
        std::vector<float> buf;
        size_t idx = 0;
        float process(float in) {
            float b = buf[idx];
            float out = b - in;
            buf[idx] = in + b * 0.5f;
            if (++idx >= buf.size()) idx = 0;
            return out;
        }
    };

    Comb combs[2][4];
    Allpass aps[2][2];

    void init(int sampleRate) {
        static const int cl[2][4] = {{1116, 1188, 1277, 1356}, {1139, 1211, 1300, 1379}};
        static const int al[2][2] = {{556, 441}, {579, 464}};
        double k = sampleRate / 44100.0;
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < 4; i++) combs[c][i].buf.assign((size_t) (cl[c][i] * k), 0.f);
            for (int i = 0; i < 2; i++) aps[c][i].buf.assign((size_t) (al[c][i] * k), 0.f);
        }
    }

    void process(float *buf, int frames, float level) {
        for (int f = 0; f < frames; f++) {
            float in = (buf[2 * f] + buf[2 * f + 1]) * 0.5f * 0.015f;
            for (int c = 0; c < 2; c++) {
                float sum = 0;
                for (auto &cb : combs[c]) sum += cb.process(in);
                for (auto &ap : aps[c]) sum = ap.process(sum);
                buf[2 * f + c] += sum * 3.f * level;
            }
        }
    }
};

Engine::Engine() {
    current_ = std::make_shared<Pattern>();
    retired_.reserve(16);
    reverb_ = std::make_unique<Reverb>();
    reverb_->init(sampleRate_);
}

Engine::~Engine() {
    stop();
    if (sf_) tsf_close(sf_);
}

bool Engine::loadSoundFont(const char *path) {
    tsf *f = tsf_load_filename(path);
    if (!f) {
        LOGE("failed to load soundfont %s", path);
        return false;
    }
    tsf_set_max_voices(f, 96);
    if (sf_) tsf_close(sf_);
    sf_ = f;
    return true;
}

const char *Engine::presetName(int bank, int program) const {
    if (!sf_) return "";
    int idx = tsf_get_presetindex(sf_, bank, program);
    if (idx < 0) return "";
    return tsf_get_presetname(sf_, idx);
}

bool Engine::openStream() {
    oboe::AudioStreamBuilder b;
    b.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setFormat(oboe::AudioFormat::Float)
            ->setChannelCount(2)
            ->setUsage(oboe::Usage::Media)
            ->setDataCallback(this)
            ->setErrorCallback(this);
    oboe::Result r = b.openStream(stream_);
    if (r != oboe::Result::OK) {
        LOGE("openStream failed: %s", oboe::convertToText(r));
        stream_.reset();
        return false;
    }
    // Two bursts is the smallest buffer that is normally glitch free.
    stream_->setBufferSizeInFrames(stream_->getFramesPerBurst() * 2);
    sampleRate_ = stream_->getSampleRate();
    latencyFrames_.store(stream_->getBufferSizeInFrames());
    reverb_->init(sampleRate_);
    if (sf_) tsf_set_output(sf_, TSF_STEREO_INTERLEAVED, sampleRate_, 0.f);
    return true;
}

bool Engine::start() {
    if (stream_) return true;
    if (!openStream()) return false;
    return stream_->requestStart() == oboe::Result::OK;
}

void Engine::stop() {
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

void Engine::onErrorAfterClose(oboe::AudioStream *, oboe::Result) {
    // Typically a route change (headphones, USB audio): reopen on the new device.
    stream_.reset();
    if (openStream()) stream_->requestStart();
}

void Engine::send(const Cmd &c) {
    std::lock_guard<std::mutex> lk(cmdProducerMutex_);
    cmds_.push(c);
}

void Engine::setPattern(std::shared_ptr<Pattern> p, bool atLoopEnd) {
    std::stable_sort(p->events.begin(), p->events.end(), [](const SeqEvent &a, const SeqEvent &b) {
        if (a.tick != b.tick) return a.tick < b.tick;
        return a.vel == 0 && b.vel != 0;  // note-offs first
    });
    std::lock_guard<std::mutex> lk(patMutex_);
    retired_.clear();
    pending_ = std::move(p);
    pendingAtLoopEnd_ = atLoopEnd;
    hasPending_.store(true, std::memory_order_release);
}

int Engine::drainRecorded(int32_t *out, int maxEvents) {
    int n = 0;
    RecEvent e;
    while (n < maxEvents && rec_.pop(e)) {
        out[n * 5 + 0] = e.tick;
        out[n * 5 + 1] = e.track;
        out[n * 5 + 2] = e.ch;
        out[n * 5 + 3] = e.note;
        out[n * 5 + 4] = e.vel;
        n++;
    }
    return n;
}

void Engine::adoptPending() {
    std::unique_lock<std::mutex> lk(patMutex_, std::try_to_lock);
    if (!lk.owns_lock() || !pending_) return;
    if (retired_.size() < retired_.capacity()) retired_.push_back(std::move(current_));
    current_ = std::move(pending_);
    pending_.reset();
    hasPending_.store(false, std::memory_order_release);
    int32_t len = std::max<int32_t>(current_->lengthTicks, 1);
    loopLen_.store(len);
    patGen_.fetch_add(1);
    if (tickPos_ >= len) tickPos_ = 0;
    auto &ev = current_->events;
    evIdx_ = std::lower_bound(ev.begin(), ev.end(), tickPos_, [](const SeqEvent &e, double t) {
        return e.tick < t;
    }) - ev.begin();
}

void Engine::applyCmd(const Cmd &c) {
    switch (c.type) {
        case Cmd::NoteOn:
            if (sf_ && c.b > 0 && !(muteMask_ & (1u << c.c)))
                tsf_channel_note_on(sf_, c.ch, c.a, c.b / 127.f);
            if (recording_ && playing_ && c.b > 0) {
                rec_.push({(int32_t) tickPos_, (uint8_t) c.c, c.ch, (uint8_t) c.a, (uint8_t) c.b});
                recordedNotes_[c.ch][c.a] = static_cast<uint8_t>(c.c + 1);
            }
            break;
        case Cmd::NoteOff:
            if (sf_) tsf_channel_note_off(sf_, c.ch, c.a);
            if (recordedNotes_[c.ch][c.a]) {
                rec_.push({(int32_t) tickPos_, static_cast<uint8_t>(recordedNotes_[c.ch][c.a] - 1), c.ch, (uint8_t) c.a, 0});
                recordedNotes_[c.ch][c.a] = 0;
            }
            break;
        case Cmd::Voice:
            if (sf_) {
                int idx = tsf_get_presetindex(sf_, c.a, c.b);
                if (idx < 0 && c.a == 128) idx = tsf_get_presetindex(sf_, 128, 0);
                if (idx < 0) idx = tsf_get_presetindex(sf_, 0, c.b);
                if (idx >= 0) tsf_channel_set_presetindex(sf_, c.ch, idx);
            }
            break;
        case Cmd::ChVolume:
            if (sf_) tsf_channel_set_volume(sf_, c.ch, c.f);
            break;
        case Cmd::ChPan:
            if (sf_) tsf_channel_set_pan(sf_, c.ch, c.f);
            break;
        case Cmd::Controller:
            if (sf_) tsf_channel_midi_control(sf_, c.ch, c.a, c.b);
            break;
        case Cmd::Bend:
            if (sf_) tsf_channel_set_pitchwheel(sf_, c.ch, c.a);
            break;
        case Cmd::AllOff:
            if (sf_) tsf_channel_note_off_all(sf_, c.ch);
            break;
        case Cmd::Play:
            lastBeat_ = -1;
            playing_.store(true);
            break;
        case Cmd::Stop:
            endRecording();
            countInTicks_ = -1;
            countInBeats_.store(0);
            playing_.store(false);
            if (sf_) tsf_note_off_all(sf_);
            break;
        case Cmd::Rewind:
            tickPos_ = 0;
            evIdx_ = 0;
            lastBeat_ = -1;
            tick_.store(0);
            break;
        case Cmd::Tempo:
            bpm_ = std::clamp<double>(c.f, 30.0, 300.0);
            break;
        case Cmd::Mute:
            if (c.b) muteMask_ |= (1u << c.a); else muteMask_ &= ~(1u << c.a);
            break;
        case Cmd::Record:
            if (c.a) {
                endRecording();
                if (c.b) {
                    if (sf_) tsf_note_off_all(sf_);
                    playing_.store(false);
                    countInTicks_ = 0;
                    countInBeat_ = -1;
                    countInBeats_.store(8);
                } else {
                    countInTicks_ = -1;
                    countInBeats_.store(0);
                    recording_ = true;
                    playing_.store(true);
                    lastBeat_ = -1;
                }
            } else {
                endRecording();
                countInTicks_ = -1;
                countInBeats_.store(0);
            }
            break;
        case Cmd::Metronome:
            metronome_ = c.a != 0;
            break;
        case Cmd::ReverbLevel:
            reverbLevel_ = c.f;
            break;
        case Cmd::MasterGain:
            masterGain_ = c.f;
            break;
    }
}

void Engine::endRecording() {
    for (int ch = 0; ch < NUM_CH; ++ch) {
        for (int note = 0; note < 128; ++note) {
            if (recordedNotes_[ch][note]) {
                rec_.push({(int32_t) tickPos_, static_cast<uint8_t>(recordedNotes_[ch][note] - 1),
                           static_cast<uint8_t>(ch), static_cast<uint8_t>(note), 0});
                recordedNotes_[ch][note] = 0;
            }
        }
    }
    recording_ = false;
}

void Engine::click(int beat) {
    if (!sf_) return;
    const bool accent = beat % std::max<int32_t>(current_->beatsPerBar, 1) == 0;
    const int idx = tsf_get_presetindex(sf_, 128, 0);
    if (idx >= 0) {
        tsf_channel_set_presetindex(sf_, 15, idx);
        tsf_channel_note_on(sf_, 15, accent ? 76 : 77, accent ? 1.0f : 0.6f);
    }
}

void Engine::fire(const SeqEvent &e) {
    if (!sf_) return;
    if (e.vel == 0) {
        tsf_channel_note_off(sf_, e.ch, e.note);
    } else if (!(muteMask_ & (1u << e.track))) {
        tsf_channel_note_on(sf_, e.ch, e.note, e.vel / 127.f);
    }
}

void Engine::advance(double remaining) {
    int guard = 4;
    while (guard-- > 0) {
        const int32_t len = std::max<int32_t>(current_->lengthTicks, 1);
        const double end = tickPos_ + remaining;
        const bool wrap = end >= len;
        const double stopAt = wrap ? len : end;
        auto &ev = current_->events;
        while (evIdx_ < ev.size() && ev[evIdx_].tick < stopAt) fire(ev[evIdx_++]);
        if (!wrap) {
            tickPos_ = end;
            break;
        }
        remaining = end - len;
        tickPos_ = 0;
        evIdx_ = 0;
        lastBeat_ = -1;
        if (hasPending_.load(std::memory_order_acquire)) adoptPending();
    }

    const int beat = (int) (tickPos_ / PPQ);
    if (beat != lastBeat_) {
        lastBeat_ = beat;
        if (metronome_ || recording_) click(beat);
    }
    tick_.store((int32_t) tickPos_, std::memory_order_relaxed);
}

void Engine::renderChunk(float *out, int frames) {
    Cmd c;
    while (cmds_.pop(c)) applyCmd(c);
    if (hasPending_.load(std::memory_order_acquire) && (!pendingAtLoopEnd_ || !playing_.load()))
        adoptPending();
    const double ticks = frames * bpm_ * PPQ / 60.0 / sampleRate_;
    if (countInTicks_ >= 0) {
        const int beat = static_cast<int>(countInTicks_ / PPQ);
        if (beat != countInBeat_) {
            countInBeat_ = beat;
            click(beat);
        }
        countInTicks_ += ticks;
        if (countInTicks_ >= 8 * PPQ) {
            const double remainder = countInTicks_ - 8 * PPQ;
            countInTicks_ = -1;
            countInBeats_.store(0);
            recording_ = true;
            playing_.store(true);
            lastBeat_ = -1;
            advance(remainder);
        } else {
            countInBeats_.store(8 - static_cast<int>(countInTicks_ / PPQ));
        }
    } else if (playing_.load(std::memory_order_relaxed)) {
        advance(ticks);
    }

    if (sf_) tsf_render_float(sf_, out, frames, 0);
    else std::memset(out, 0, sizeof(float) * 2 * frames);

    reverb_->process(out, frames, reverbLevel_);
    float pk = 0;
    for (int i = 0; i < frames * 2; i++) {
        float s = std::tanh(out[i] * masterGain_);
        out[i] = s;
        pk = std::max(pk, std::fabs(s));
    }
    float old = peak_.load(std::memory_order_relaxed);
    peak_.store(std::max(pk, old * 0.995f), std::memory_order_relaxed);
}

oboe::DataCallbackResult Engine::onAudioReady(oboe::AudioStream *, void *audioData, int32_t numFrames) {
    float *out = static_cast<float *>(audioData);
    constexpr int CHUNK = 64;  // sequencer timing resolution (~1.3 ms at 48 kHz)
    for (int done = 0; done < numFrames; done += CHUNK)
        renderChunk(out + done * 2, std::min(CHUNK, numFrames - done));
    return oboe::DataCallbackResult::Continue;
}

}  // namespace qy70
