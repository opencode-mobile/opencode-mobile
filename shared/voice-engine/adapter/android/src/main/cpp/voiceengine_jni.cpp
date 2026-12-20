// The voice engine's own JNI entry points next to Hex's hexenglish.cpp: opening a session on any family the library
// keeps (Parakeet or Whisper) and turning a take into text with it (with an optional language for Whisper), and Silero
// VAD fed as a take records.
#include <android/log.h>
#include <jni.h>
#include <sched.h>

#include <algorithm>
#include <atomic>
#include <new>
#include <string>
#include <vector>

#include "transcribe.h"
#include "transcribe/vad.h"

#if defined(_OPENMP)
#include <omp.h>
#endif

namespace {

void quiet_logs() {
    // As in hexenglish.cpp: nothing transcribe.cpp logs reaches logcat, because some of it names words it heard.
    static const bool quiet = [] {
        transcribe_log_set([](transcribe_log_level, const char *, void *) {}, nullptr);
        return true;
    }();
    (void) quiet;
}

struct Vad {
    transcribe_model *model = nullptr;
    transcribe_vad_session *session = nullptr;
};

// Logs how a session runs (no words): its threads, the CPUs the opening thread may use and OpenMP's spin time, which
// openmp_runtime.c sets when the library loads. For checking that an app process gets what the bench measures.
void log_runtime(int threads) {
    cpu_set_t set;
    unsigned long long mask = 0;
    if (sched_getaffinity(0, sizeof set, &set) == 0) {
        for (int cpu = 0; cpu < 64; cpu++) {
            if (CPU_ISSET(cpu, &set)) mask |= 1ULL << cpu;
        }
    }
#if defined(_OPENMP)
    const int blocktime = kmp_get_blocktime();
#else
    const int blocktime = -1;
#endif
    __android_log_print(ANDROID_LOG_INFO, "VoiceEngine", "session: %d threads, cpus %llx, openmp blocktime %d ms", threads,
                        mask, blocktime);
}

// How the last open failed, for Transcribe.openOutOfMemory.
std::atomic<int> open_failure{TRANSCRIBE_OK};

}  // namespace

// As hexenglish.cpp's Parakeet.load, but with up to 8 threads instead of 4: on a phone with 2 big and 6 little cores
// all 8 are faster than the 2 big ones (Cores in VoiceEngine.kt picks them).
extern "C" JNIEXPORT jlong JNICALL
Java_dev_opencode_voiceengine_Transcribe_open(JNIEnv *env, jobject, jstring file, jint threads) {
    try {
        quiet_logs();
        const char *chars = env->GetStringUTFChars(file, nullptr);
        if (!chars) {
            open_failure.store(TRANSCRIBE_ERR_OOM);
            return 0;
        }
        const std::string path(chars);
        env->ReleaseStringUTFChars(file, chars);
        transcribe_model_load_params load;
        transcribe_model_load_params_init(&load);
        load.backend = TRANSCRIBE_BACKEND_CPU;
        transcribe_session_params options;
        transcribe_session_params_init(&options);
        options.n_threads = std::clamp<int>(threads, 1, 8);
        transcribe_session *session = nullptr;
        const transcribe_status status = transcribe_open(path.c_str(), &load, &options, &session);
        open_failure.store(status);
        if (status == TRANSCRIBE_OK) log_runtime(options.n_threads);
        return status == TRANSCRIBE_OK ? reinterpret_cast<jlong>(session) : 0;
    } catch (const std::bad_alloc &) {
        open_failure.store(TRANSCRIBE_ERR_OOM);
        return 0;
    } catch (...) {
        open_failure.store(-1);
        return 0;
    }
}

// Puts the OpenMP runtime's threads that a run with this many threads uses (ggml's workers) on mask's CPUs, or on any
// CPU when mask is 0 or none of its CPUs is allowed now (Android's cpuset for the app's state). The workers start once
// and keep the CPUs they started on, and a cpuset change resets them, so each run pins them again; it costs one
// parallel region. Without OpenMP, ggml starts its workers from the decoding thread, which onCores pins.
extern "C" JNIEXPORT void JNICALL
Java_dev_opencode_voiceengine_Transcribe_pinWorkers(JNIEnv *, jobject, jint threads, jlong mask) {
#if defined(_OPENMP)
    cpu_set_t wanted, any;
    CPU_ZERO(&wanted);
    CPU_ZERO(&any);
    for (int cpu = 0; cpu < 64; cpu++) {
        CPU_SET(cpu, &any);
        if (mask & (1LL << cpu)) CPU_SET(cpu, &wanted);
    }
    const bool pin = mask != 0;
#pragma omp parallel num_threads(std::max(1, static_cast<int>(threads)))
    {
        if (!pin || sched_setaffinity(0, sizeof wanted, &wanted) != 0) sched_setaffinity(0, sizeof any, &any);
    }
#else
    (void) threads;
    (void) mask;
#endif
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_opencode_voiceengine_Transcribe_openOutOfMemory(JNIEnv *, jobject) {
    return open_failure.load() == TRANSCRIBE_ERR_OOM;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_opencode_voiceengine_Transcribe_close(JNIEnv *, jobject, jlong handle) {
    try {
        transcribe_close(reinterpret_cast<transcribe_session *>(handle));
    } catch (...) {
    }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_opencode_voiceengine_Transcribe_decode(JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint count,
                                                jstring language) {
    try {
        auto session = reinterpret_cast<transcribe_session *>(handle);
        if (!session || !samples || count < 1 || count > env->GetArrayLength(samples)) return nullptr;
        std::vector<float> pcm(count);
        env->GetFloatArrayRegion(samples, 0, count, pcm.data());
        if (env->ExceptionCheck()) return nullptr;
        std::string code;
        if (language) {
            const char *chars = env->GetStringUTFChars(language, nullptr);
            if (!chars) return nullptr;
            code = chars;
            env->ReleaseStringUTFChars(language, chars);
        }
        transcribe_run_params params;
        transcribe_run_params_init(&params);
        params.language = code.empty() ? nullptr : code.c_str();
        if (transcribe_run(session, pcm.data(), count, &params) != TRANSCRIBE_OK) return nullptr;
        const char *text = transcribe_full_text(session);
        if (!text) return nullptr;
        std::string bytes(text);
        for (char &ch : bytes) if (ch == '\n') ch = ' ';
        // UTF-8 bytes rather than a jstring: JNI's modified UTF-8 is not standard UTF-8.
        auto result = env->NewByteArray(static_cast<jsize>(bytes.size()));
        if (result) {
            env->SetByteArrayRegion(result, 0, static_cast<jsize>(bytes.size()),
                                    reinterpret_cast<const jbyte *>(bytes.data()));
        }
        return result;
    } catch (...) {
        return nullptr;
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_dev_opencode_voiceengine_Transcribe_vadOpen(JNIEnv *env, jobject, jstring file) {
    try {
        quiet_logs();
        const char *path = env->GetStringUTFChars(file, nullptr);
        if (!path) return 0;
        auto *vad = new Vad();
        transcribe_status status = transcribe_model_load_file(path, nullptr, &vad->model);
        env->ReleaseStringUTFChars(file, path);
        if (status == TRANSCRIBE_OK) {
            transcribe_vad_session_params params;
            transcribe_vad_session_params_init(&params);
            params.n_threads = 1;
            status = transcribe_vad_session_init(vad->model, &params, &vad->session);
        }
        if (status != TRANSCRIBE_OK) {
            transcribe_vad_session_free(vad->session);
            if (vad->model) transcribe_model_free(vad->model);
            delete vad;
            return 0;
        }
        return reinterpret_cast<jlong>(vad);
    } catch (...) {
        return 0;
    }
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_opencode_voiceengine_Transcribe_vadFrame(JNIEnv *, jobject, jlong handle) {
    auto *vad = reinterpret_cast<Vad *>(handle);
    if (!vad) return 0;
    transcribe_vad_info info;
    transcribe_vad_info_init(&info);
    if (transcribe_vad_get_info(vad->model, &info) != TRANSCRIBE_OK) return 0;
    return info.frame_samples;
}

// The speech probability of each frame the samples complete, in order; null when it failed.
extern "C" JNIEXPORT jfloatArray JNICALL
Java_dev_opencode_voiceengine_Transcribe_vadFeed(JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint count) {
    try {
        auto *vad = reinterpret_cast<Vad *>(handle);
        if (!vad || !samples || count < 0 || count > env->GetArrayLength(samples)) return nullptr;
        std::vector<float> pcm(std::max(1, static_cast<int>(count)));
        if (count > 0) env->GetFloatArrayRegion(samples, 0, count, pcm.data());
        if (env->ExceptionCheck()) return nullptr;
        if (transcribe_vad_stream_feed(vad->session, pcm.data(), count) != TRANSCRIBE_OK) return nullptr;
        transcribe_vad_result result;
        transcribe_vad_result_init(&result);
        if (transcribe_vad_get_result(vad->session, &result) != TRANSCRIBE_OK) return nullptr;
        const float *probs = transcribe_vad_probs(vad->session);
        auto out = env->NewFloatArray(result.n_probs);
        if (out && probs && result.n_probs > 0) env->SetFloatArrayRegion(out, 0, result.n_probs, probs);
        return out;
    } catch (...) {
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_dev_opencode_voiceengine_Transcribe_vadFree(JNIEnv *, jobject, jlong handle) {
    auto *vad = reinterpret_cast<Vad *>(handle);
    if (!vad) return;
    try {
        transcribe_vad_session_free(vad->session);
        transcribe_model_free(vad->model);
    } catch (...) {
    }
    delete vad;
}
