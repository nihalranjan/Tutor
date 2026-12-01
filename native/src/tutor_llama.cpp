// JNI bridge between app.tutor.core.llm.LlamaNative (Kotlin) and llama.cpp.
// One handle = one loaded model + one context. Generation streams UTF-8 pieces to a Kotlin
// TokenSink and stops when the sink returns false (the student pressed stop or left the screen).

#include <jni.h>
#include "llama.h"

#include <chrono>
#include <cstring>
#include <memory>
#include <string>
#include <vector>

namespace {

struct Session {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    int n_ctx = 0;
    // Tokens currently held in the KV cache (sequence 0), in order. Lets the next call reuse the
    // shared prefix (system prompt, student context, earlier turns) instead of re-reading it.
    std::vector<llama_token> cached;
};

int64_t now_ms() {
    using namespace std::chrono;
    return duration_cast<milliseconds>(steady_clock::now().time_since_epoch()).count();
}

std::string to_string(JNIEnv * env, jstring s) {
    if (!s) return {};
    const char * c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

// Tokens can split a multi-byte UTF-8 character. Returns how many leading bytes of `buf`
// form complete characters, so we only hand valid UTF-8 to Java (important for Devanagari).
size_t complete_utf8_prefix(const std::string & buf) {
    size_t i = buf.size();
    size_t back = 0;
    while (i > 0 && back < 4) {
        unsigned char c = static_cast<unsigned char>(buf[i - 1]);
        if ((c & 0xC0) != 0x80) {
            size_t need = (c & 0x80) == 0 ? 1 : (c & 0xE0) == 0xC0 ? 2 : (c & 0xF0) == 0xE0 ? 3 : (c & 0xF8) == 0xF0 ? 4 : 1;
            return (back + 1 >= need) ? buf.size() : i - 1;
        }
        --i;
        ++back;
    }
    return buf.size();
}

// NewStringUTF expects modified UTF-8, which breaks 4-byte characters; build from UTF-16 bytes instead.
jstring utf8_to_jstring(JNIEnv * env, const std::string & s) {
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(s.size()));
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(s.size()), reinterpret_cast<const jbyte *>(s.data()));
    jclass str_cls = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(str_cls, "<init>", "([BLjava/lang/String;)V");
    jstring charset = env->NewStringUTF("UTF-8");
    auto out = static_cast<jstring>(env->NewObject(str_cls, ctor, bytes, charset));
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(str_cls);
    return out;
}

bool process_tokens(Session * s, llama_batch_ext * batch, const std::vector<llama_token> & tokens, int pos0, int n_batch) {
    for (size_t start = 0; start < tokens.size(); start += n_batch) {
        size_t end = std::min(tokens.size(), start + static_cast<size_t>(n_batch));
        llama_batch_ext_clear(batch);
        for (size_t i = start; i < end; ++i) {
            int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
            if (idx < 0) return false;
            llama_pos pos = pos0 + static_cast<llama_pos>(i);
            llama_batch_ext_set_pos(batch, idx, &pos);
        }
        llama_batch_ext_set_output_logits(batch, static_cast<int32_t>(end - start - 1), end == tokens.size());
        if (llama_process(s->ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) return false;
    }
    return true;
}

}  // namespace

extern "C" {

JNIEXPORT void JNICALL Java_app_tutor_core_llm_LlamaNative_nativeInit(JNIEnv *, jclass) {
    llama_backend_init();
}

JNIEXPORT jlong JNICALL Java_app_tutor_core_llm_LlamaNative_nativeLoad(
        JNIEnv * env, jclass, jstring jpath, jint n_ctx, jint n_threads, jint n_gpu_layers) {
    std::string path = to_string(env, jpath);

    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = n_gpu_layers;
    llama_model * model = llama_model_load_from_file(path.c_str(), mp);
    if (!model) return 0;

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = static_cast<uint32_t>(n_ctx);
    cp.n_batch = 512;
    cp.n_threads = n_threads;
    cp.n_threads_batch = n_threads;
    llama_context * ctx = llama_init_from_model(model, cp);
    if (!ctx) {
        llama_model_free(model);
        return 0;
    }

    auto * s = new Session();
    s->model = model;
    s->ctx = ctx;
    s->vocab = llama_model_get_vocab(model);
    s->n_ctx = static_cast<int>(llama_n_ctx(ctx));
    return reinterpret_cast<jlong>(s);
}

JNIEXPORT jlongArray JNICALL Java_app_tutor_core_llm_LlamaNative_nativeGenerate(
        JNIEnv * env, jclass, jlong handle, jstring jprompt, jint max_tokens, jfloat temperature,
        jfloat top_p, jint top_k, jfloat repeat_penalty, jint seed, jstring jgrammar, jobject sink) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (!s) return nullptr;

    jclass sink_cls = env->GetObjectClass(sink);
    jmethodID on_piece = env->GetMethodID(sink_cls, "onPiece", "(Ljava/lang/String;)Z");

    std::string prompt = to_string(env, jprompt);
    int n_prompt = -llama_tokenize(s->vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), nullptr, 0, true, true);
    std::vector<llama_token> tokens(n_prompt);
    if (llama_tokenize(s->vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), tokens.data(), n_prompt, true, true) < 0) {
        return nullptr;
    }
    // Keep room for the reply: drop the oldest prompt tokens if the window overflows.
    int room = s->n_ctx - max_tokens - 8;
    if (room < 64) room = 64;
    if (static_cast<int>(tokens.size()) > room) {
        tokens.erase(tokens.begin(), tokens.end() - room);
    }

    // Reuse the KV cache for the part of the prompt that matches what was processed last time.
    // Kotlin sends the full conversation each turn, so usually only the newest message is new.
    // Keep at least one token to decode so there are fresh logits to sample from.
    size_t n_keep = 0;
    const size_t limit = tokens.empty() ? 0 : tokens.size() - 1;
    while (n_keep < limit && n_keep < s->cached.size() && s->cached[n_keep] == tokens[n_keep]) ++n_keep;
    llama_memory_t mem = llama_get_memory(s->ctx);
    if (n_keep == 0 || !llama_memory_seq_rm(mem, 0, static_cast<llama_pos>(n_keep), -1)) {
        llama_memory_clear(mem, true);
        n_keep = 0;
    }
    s->cached.assign(tokens.begin(), tokens.begin() + n_keep);
    std::vector<llama_token> fresh(tokens.begin() + n_keep, tokens.end());

    llama_sampler * smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    std::string grammar = to_string(env, jgrammar);
    if (!grammar.empty()) {
        llama_sampler * g = llama_sampler_init_grammar(s->vocab, grammar.c_str(), "root");
        if (g) llama_sampler_chain_add(smpl, g);
    }
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(llama_vocab_n_tokens(s->vocab), 64, repeat_penalty, 0.0f, 0.0f));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(top_k));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(top_p, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(static_cast<uint32_t>(seed)));

    llama_batch_ext * batch = llama_batch_ext_init(s->ctx);

    const int64_t t0 = now_ms();
    if (!process_tokens(s, batch, fresh, static_cast<int>(n_keep), 512)) {
        llama_batch_ext_free(batch);
        llama_sampler_free(smpl);
        llama_memory_clear(mem, true);
        s->cached.clear();
        return nullptr;
    }
    s->cached.insert(s->cached.end(), fresh.begin(), fresh.end());
    const int64_t t1 = now_ms();

    int n_pos = static_cast<int>(tokens.size());
    int generated = 0;
    std::string pending;
    bool keep_going = true;

    while (keep_going && generated < max_tokens && n_pos < s->n_ctx) {
        llama_token tok = llama_sampler_sample(smpl, s->ctx, -1);
        if (llama_vocab_is_eog(s->vocab, tok)) break;

        char buf[256];
        int n = llama_token_to_piece(s->vocab, tok, buf, sizeof(buf), 0, false);
        if (n > 0) pending.append(buf, n);
        size_t ready = complete_utf8_prefix(pending);
        if (ready > 0) {
            jstring piece = utf8_to_jstring(env, pending.substr(0, ready));
            pending.erase(0, ready);
            keep_going = env->CallBooleanMethod(sink, on_piece, piece) == JNI_TRUE;
            env->DeleteLocalRef(piece);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                keep_going = false;
            }
        }
        ++generated;

        std::vector<llama_token> next{tok};
        if (!process_tokens(s, batch, next, n_pos, 1)) break;
        s->cached.push_back(tok);
        ++n_pos;
    }
    const int64_t t2 = now_ms();

    llama_batch_ext_free(batch);
    llama_sampler_free(smpl);

    jlong stats[4] = {static_cast<jlong>(fresh.size()), generated, t1 - t0, t2 - t1};
    jlongArray out = env->NewLongArray(4);
    env->SetLongArrayRegion(out, 0, 4, stats);
    return out;
}

JNIEXPORT void JNICALL Java_app_tutor_core_llm_LlamaNative_nativeFree(JNIEnv *, jclass, jlong handle) {
    auto * s = reinterpret_cast<Session *>(handle);
    if (!s) return;
    llama_free(s->ctx);
    llama_model_free(s->model);
    delete s;
}

JNIEXPORT jstring JNICALL Java_app_tutor_core_llm_LlamaNative_nativeSystemInfo(JNIEnv * env, jclass) {
    return env->NewStringUTF(llama_print_system_info());
}

}  // extern "C"
