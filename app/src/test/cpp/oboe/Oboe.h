#pragma once
#include <cstdint>
#include <memory>
namespace oboe {
enum class Result { OK };
enum class Direction { Output };
enum class PerformanceMode { LowLatency };
enum class SharingMode { Exclusive };
enum class AudioFormat { Float };
enum class Usage { Media };
enum class DataCallbackResult { Continue };
class AudioStream;
class AudioStreamDataCallback {
public:
    virtual ~AudioStreamDataCallback() = default;
    virtual DataCallbackResult onAudioReady(AudioStream *, void *, int32_t) = 0;
};
class AudioStreamErrorCallback {
public:
    virtual ~AudioStreamErrorCallback() = default;
    virtual void onErrorAfterClose(AudioStream *, Result) = 0;
};
class AudioStream {
public:
    void setBufferSizeInFrames(int) {}
    int getFramesPerBurst() { return 192; }
    int getSampleRate() { return 48000; }
    int getBufferSizeInFrames() { return 384; }
    Result requestStart() { return Result::OK; }
    void stop() {}
    void close() {}
};
class AudioStreamBuilder {
public:
    AudioStreamBuilder *setDirection(Direction) { return this; }
    AudioStreamBuilder *setPerformanceMode(PerformanceMode) { return this; }
    AudioStreamBuilder *setSharingMode(SharingMode) { return this; }
    AudioStreamBuilder *setFormat(AudioFormat) { return this; }
    AudioStreamBuilder *setChannelCount(int) { return this; }
    AudioStreamBuilder *setUsage(Usage) { return this; }
    AudioStreamBuilder *setDataCallback(AudioStreamDataCallback *) { return this; }
    AudioStreamBuilder *setErrorCallback(AudioStreamErrorCallback *) { return this; }
    Result openStream(std::shared_ptr<AudioStream> &s) { s = std::make_shared<AudioStream>(); return Result::OK; }
};
inline const char *convertToText(Result) { return "ok"; }
}
