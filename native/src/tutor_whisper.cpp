// JNI bridge for offline speech recognition with whisper.cpp.
// Audio comes in as 16 kHz mono float PCM; the transcript goes back as a Java String.
#include <jni.h>
#include <string>
#include <vector>
#include <mutex>
#include "whisper.h"

namespace {

struct WhisperHandle {
    whisper_context * ctx = nullptr;
    int threads = 4;
    std::mutex lock;
};

// JNI's NewStringUTF wants modified UTF-8 and breaks on 4-byte sequences; go through UTF-16.
jstring toJString(JNIEnv * env, const std::string & s) {
    std::u16string out;
    out.reserve(s.size());
    for (size_t i = 0; i < s.size();) {
        unsigned char c = s[i];
        uint32_t cp; int len;
        if (c < 0x80) { cp = c; len = 1; }
        else if ((c >> 5) == 0x6) { cp = c & 0x1F; len = 2; }
        else if ((c >> 4) == 0xE) { cp = c & 0x0F; len = 3; }
        else if ((c >> 3) == 0x1E) { cp = c & 0x07; len = 4; }
        else { i++; continue; }
        if (i + len > s.size()) break;
        for (int k = 1; k < len; k++) cp = (cp << 6) | (s[i + k] & 0x3F);
        i += len;
        if (cp >= 0x10000) {
            cp -= 0x10000;
            out.push_back(char16_t(0xD800 + (cp >> 10)));
            out.push_back(char16_t(0xDC00 + (cp & 0x3FF)));
        } else {
            out.push_back(char16_t(cp));
        }
    }
    return env->NewString(reinterpret_cast<const jchar *>(out.data()), (jsize) out.size());
}

std::string fromJString(JNIEnv * env, jstring s) {
    if (!s) return {};
    const char * c = env->GetStringUTFChars(s, nullptr);
    std::string r(c);
    env->ReleaseStringUTFChars(s, c);
    return r;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_app_tutor_core_voice_WhisperNative_nativeLoad(JNIEnv * env, jclass, jstring jpath, jint threads) {
    std::string path = fromJString(env, jpath);
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    whisper_context * ctx = whisper_init_from_file_with_params(path.c_str(), cp);
    if (!ctx) return 0;
    auto * h = new WhisperHandle();
    h->ctx = ctx;
    h->threads = threads > 0 ? threads : 4;
    return reinterpret_cast<jlong>(h);
}

JNIEXPORT jstring JNICALL Java_app_tutor_core_voice_WhisperNative_nativeTranscribe(
        JNIEnv * env, jclass, jlong handle, jfloatArray jpcm, jstring jlang, jstring jprompt) {
    auto * h = reinterpret_cast<WhisperHandle *>(handle);
    if (!h || !h->ctx) return nullptr;
    std::lock_guard<std::mutex> guard(h->lock);

    const jsize n = env->GetArrayLength(jpcm);
    std::vector<float> pcm(n);
    env->GetFloatArrayRegion(jpcm, 0, n, pcm.data());
    std::string lang = fromJString(env, jlang);
    std::string prompt = fromJString(env, jprompt);

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = h->threads;
    p.translate = false;
    p.no_timestamps = true;
    p.single_segment = false;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_special = false;
    p.print_timestamps = false;
    p.suppress_nst = true;
    p.language = lang.empty() ? "auto" : lang.c_str();
    p.detect_language = false;
    p.initial_prompt = prompt.empty() ? nullptr : prompt.c_str();
    // Latency: one greedy pass, no temperature fallback re-runs, and an encoder window sized to
    // the utterance (50 frames per second plus margin) instead of the full 30 seconds.
    p.greedy.best_of = 1;
    p.temperature_inc = 0.0f;
    {
        int ctx = static_cast<int>(pcm.size() / 320) + 128;
        p.audio_ctx = ctx < 1500 ? ctx : 0;
    }

    if (whisper_full(h->ctx, p, pcm.data(), (int) pcm.size()) != 0) return nullptr;
    std::string text;
    const int segs = whisper_full_n_segments(h->ctx);
    for (int i = 0; i < segs; i++) text += whisper_full_get_segment_text(h->ctx, i);
    return toJString(env, text);
}

JNIEXPORT void JNICALL Java_app_tutor_core_voice_WhisperNative_nativeFree(JNIEnv *, jclass, jlong handle) {
    auto * h = reinterpret_cast<WhisperHandle *>(handle);
    if (!h) return;
    { std::lock_guard<std::mutex> guard(h->lock); if (h->ctx) whisper_free(h->ctx); h->ctx = nullptr; }
    delete h;
}

} // extern "C"
