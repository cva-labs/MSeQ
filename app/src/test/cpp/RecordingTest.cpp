#include "engine.h"
#include <algorithm>
#include <cassert>
#include <cmath>
#include <cstdio>

using namespace qy70;

void send(Engine &e, Cmd::Type type, int a = 0, int b = 0, int c = 0, int ch = 1) {
    Cmd cmd{};
    cmd.type = type; cmd.ch = ch; cmd.a = a; cmd.b = b; cmd.c = c;
    e.send(cmd);
}

double render(Engine &e, int n) {
    float buffer[128]{};
    double peak = 0;
    for (int i = 0; i < n; ++i) {
        e.onAudioReady(nullptr, buffer, 64);
        for (float v : buffer) peak = std::max(peak, static_cast<double>(std::abs(v)));
    }
    return peak;
}

int main(int argc, char **argv) {
    assert(argc == 2);
    Engine e;
    assert(e.loadSoundFont(argv[1]));
    assert(e.start());
    send(e, Cmd::Record, 1, 1);
    assert(render(e, 1) > 0);
    assert(!e.playing() && e.countInBeats() == 8);
    send(e, Cmd::NoteOn, 60, 100, 1);
    render(e, 5);
    send(e, Cmd::NoteOff, 60, 0, 1);
    render(e, 1);
    int32_t events[100]{};
    assert(e.drainRecorded(events, 20) == 0);
    render(e, 2992);
    assert(!e.playing() && e.countInBeats() == 1 && e.tick() == 0);
    render(e, 2);
    assert(e.playing() && e.countInBeats() == 0);
    send(e, Cmd::NoteOn, 64, 100, 1);
    render(e, 10);
    send(e, Cmd::Record, 0);
    render(e, 1);
    assert(e.drainRecorded(events, 20) == 2);
    assert(events[1] == 1 && events[3] == 64 && events[4] == 100);
    assert(events[6] == 1 && events[8] == 64 && events[9] == 0);
    assert(e.playing());
    send(e, Cmd::Stop);
    render(e, 1);
    assert(!e.playing());
    send(e, Cmd::Record, 1, 1);
    render(e, 5);
    send(e, Cmd::Record, 0);
    render(e, 1);
    assert(!e.playing() && e.countInBeats() == 0);
    send(e, Cmd::Record, 1, 0);
    render(e, 1);
    assert(e.playing() && e.countInBeats() == 0);
    send(e, Cmd::NoteOn, 67, 100, 1);
    render(e, 1);
    send(e, Cmd::Stop);
    render(e, 1);
    assert(e.drainRecorded(events, 20) == 2);
    assert(events[3] == 67 && events[8] == 67 && events[9] == 0);

    Engine click;
    assert(click.loadSoundFont(argv[1]));
    assert(click.start());
    send(click, Cmd::Record, 1, 0);
    assert(render(click, 1) > 0);

    Engine monitor;
    assert(monitor.loadSoundFont(argv[1]));
    assert(monitor.start());
    send(monitor, Cmd::Voice, 0, 0, 0);
    send(monitor, Cmd::Mute, 1, 1);
    send(monitor, Cmd::NoteOn, 60, 100, 1);
    assert(render(monitor, 8) == 0);
    send(monitor, Cmd::Mute, 1, 0);
    send(monitor, Cmd::NoteOn, 60, 100, 1);
    assert(render(monitor, 8) > 0);

    for (int bpm : {60, 120, 240}) {
        Engine timing;
        Cmd tempo{};
        tempo.type = Cmd::Tempo;
        tempo.f = static_cast<float>(bpm);
        timing.send(tempo);
        send(timing, Cmd::Record, 1, 1);
        const int chunks = 8 * 60 * 48000 / bpm / 64;
        render(timing, chunks - 2);
        assert(!timing.playing() && timing.countInBeats() == 1 && timing.tick() == 0);
        render(timing, 3);
        assert(timing.playing() && timing.countInBeats() == 0);
    }
    std::puts("native recording tests passed");
}
