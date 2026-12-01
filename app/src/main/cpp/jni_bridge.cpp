#include <jni.h>
#include <memory>
#include <string>
#include "engine.h"

using namespace qy70;

static Engine *gEngine = nullptr;

extern "C" {

JNIEXPORT void JNICALL Java_com_qy70sim_audio_NativeEngine_nativeCreate(JNIEnv *, jobject) {
    if (!gEngine) gEngine = new Engine();
}

JNIEXPORT void JNICALL Java_com_qy70sim_audio_NativeEngine_nativeDestroy(JNIEnv *, jobject) {
    delete gEngine;
    gEngine = nullptr;
}

JNIEXPORT jboolean JNICALL
Java_com_qy70sim_audio_NativeEngine_nativeLoadSoundFont(JNIEnv *env, jobject, jstring path) {
    if (!gEngine) return JNI_FALSE;
    const char *p = env->GetStringUTFChars(path, nullptr);
    bool ok = gEngine->loadSoundFont(p);
    env->ReleaseStringUTFChars(path, p);
    return ok;
}

JNIEXPORT jboolean JNICALL Java_com_qy70sim_audio_NativeEngine_nativeStart(JNIEnv *, jobject) {
    return gEngine && gEngine->start();
}

JNIEXPORT void JNICALL Java_com_qy70sim_audio_NativeEngine_nativeStop(JNIEnv *, jobject) {
    if (gEngine) gEngine->stop();
}

JNIEXPORT void JNICALL
Java_com_qy70sim_audio_NativeEngine_nativeSend(JNIEnv *, jobject, jint type, jint ch, jint a, jint b,
                                               jint c, jfloat f) {
    if (!gEngine) return;
    Cmd cmd;
    cmd.type = static_cast<Cmd::Type>(type);
    cmd.ch = (uint8_t) ch;
    cmd.a = a;
    cmd.b = b;
    cmd.c = c;
    cmd.f = f;
    gEngine->send(cmd);
}

// events: flat int array, 5 values per event: tick, track, ch, note, vel
JNIEXPORT void JNICALL
Java_com_qy70sim_audio_NativeEngine_nativeSetPattern(JNIEnv *env, jobject, jintArray events, jint length,
                                                     jint beatsPerBar, jboolean atLoopEnd) {
    if (!gEngine) return;
    auto p = std::make_shared<Pattern>();
    p->lengthTicks = length;
    p->beatsPerBar = beatsPerBar;
    jsize n = env->GetArrayLength(events) / 5;
    p->events.reserve(n);
    jint *d = env->GetIntArrayElements(events, nullptr);
    for (jsize i = 0; i < n; i++) {
        p->events.push_back({d[i * 5], (uint8_t) d[i * 5 + 1], (uint8_t) d[i * 5 + 2],
                             (uint8_t) d[i * 5 + 3], (uint8_t) d[i * 5 + 4]});
    }
    env->ReleaseIntArrayElements(events, d, JNI_ABORT);
    gEngine->setPattern(std::move(p), atLoopEnd);
}

// out: [tick, loopLen, playing, patternGen, latencyFrames, sampleRate, peak*1000, soundFontLoaded, countInBeats]
JNIEXPORT void JNICALL
Java_com_qy70sim_audio_NativeEngine_nativeGetState(JNIEnv *env, jobject, jintArray out) {
    if (!gEngine) return;
    jint v[9] = {gEngine->tick(), gEngine->loopLength(), gEngine->playing() ? 1 : 0,
                 gEngine->patternGeneration(), gEngine->latencyFrames(), gEngine->sampleRate(),
                 (jint) (gEngine->peak() * 1000), gEngine->soundFontLoaded() ? 1 : 0,
                 gEngine->countInBeats()};
    env->SetIntArrayRegion(out, 0, 9, v);
}

JNIEXPORT jint JNICALL
Java_com_qy70sim_audio_NativeEngine_nativeDrainRecorded(JNIEnv *env, jobject, jintArray out) {
    if (!gEngine) return 0;
    jsize cap = env->GetArrayLength(out) / 5;
    std::unique_ptr<int32_t[]> tmp(new int32_t[cap * 5]);
    int n = gEngine->drainRecorded(tmp.get(), cap);
    if (n > 0) env->SetIntArrayRegion(out, 0, n * 5, tmp.get());
    return n;
}

JNIEXPORT jstring JNICALL
Java_com_qy70sim_audio_NativeEngine_nativePresetName(JNIEnv *env, jobject, jint bank, jint program) {
    if (!gEngine) return env->NewStringUTF("");
    return env->NewStringUTF(gEngine->presetName(bank, program));
}

}  // extern "C"
