// The voice engine's native benchmark: one model, one clip set, run as the app runs it, on a phone or arm64 emulator.
// It links the same transcribe.cpp and ggml build as libvoiceengine (adapter/android/src/main/cpp/CMakeLists.txt), one
// binary per CPU variant, and decodes as voiceengine_jni.cpp's Transcribe.decode does: a CPU session opened with
// hexenglish.cpp's settings, default run parameters and an optional language. Adapted from the idea of Hex's
// android/benchmark/native.cpp (MIT); the code is our own.
//
//   voiceengine-bench-<variant> <model.gguf> <threads> <cpu mask, hex, or 0 for any> <list> [options]
//
// <list> has one clip per line: id, a tab, and the path of a 16 kHz mono 16-bit WAV file.
// Options: --lang <code> (Whisper's language), --warmup <n> (runs of the first clip before timing, default 1),
// --no-mmap (read the weights into memory instead of mapping the file), --env NAME=VALUE (an environment variable,
// such as one of transcribe.cpp's TRANSCRIBE_* tuning variables, set before the model loads), --verbose (transcribe.cpp's log to standard
// error: how the weights were stored, buffer sizes; the text it logs is the clip's), --force (run even if the CPU doesn't report
// the variant's features: an emulator can hide features its host has).
//
// Writes a TSV to standard output: a header, then one line per clip. Lines starting with # describe the run.
// Exit codes: 0 done, 2 bad arguments, 3 the model didn't load, 4 a clip couldn't be read, 5 a decode failed,
// 10 this CPU lacks the features this variant was built for.
#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif
#include <sched.h>
#include <sys/auxv.h>
#include <sys/resource.h>
#include <time.h>

#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <sstream>
#include <string>
#include <utility>
#include <vector>

#include "transcribe.h"

#if defined(_OPENMP)
#include <omp.h>
#endif

#ifndef VOICEENGINE_VARIANT
#error "VOICEENGINE_VARIANT must name the CPU variant"
#endif

namespace {

double now_ms(clockid_t clock) {
    timespec t{};
    clock_gettime(clock, &t);
    return t.tv_sec * 1000.0 + t.tv_nsec / 1e6;
}

// The CPU features each variant needs, as NativeLibrary.kt has them (Linux's arm64 uapi/asm/hwcap.h); i8mm variants
// (bench-only) need SMMLA too.
bool cpu_runs_variant(const std::string & variant) {
    const unsigned long caps = getauxval(AT_HWCAP), caps2 = getauxval(AT_HWCAP2);
    const unsigned long dotprod = (1UL << 7) | (1UL << 8) | (1UL << 9) | (1UL << 10) | (1UL << 12) | (1UL << 20);
    const unsigned long i8mm2 = 1UL << 13;
    if (variant == "dotprod") return (caps & dotprod) == dotprod;
    if (variant.rfind("i8mm", 0) == 0) return (caps & dotprod) == dotprod && (caps2 & i8mm2) == i8mm2;
    return true;
}

// Fields of /proc/self/status and /proc/self/smaps_rollup, in kB; -1 when missing.
long proc_kb(const char * file, const char * field) {
    std::ifstream in(file);
    std::string line;
    const size_t n = std::strlen(field);
    while (std::getline(in, line)) {
        if (line.compare(0, n, field) == 0 && line.size() > n && line[n] == ':') return std::atol(line.c_str() + n + 1);
    }
    return -1;
}

struct Memory {
    long hwm, rss_anon, rss_file, pss;
};

Memory memory() {
    return { proc_kb("/proc/self/status", "VmHWM"), proc_kb("/proc/self/status", "RssAnon"),
             proc_kb("/proc/self/status", "RssFile"), proc_kb("/proc/self/smaps_rollup", "Pss") };
}

bool read_wav(const std::string & path, std::vector<float> & out) {
    std::ifstream f(path, std::ios::binary);
    char riff[12];
    if (!f.read(riff, 12) || std::memcmp(riff, "RIFF", 4) || std::memcmp(riff + 8, "WAVE", 4)) return false;
    bool format_ok = false;
    for (;;) {
        char head[8];
        if (!f.read(head, 8)) return false;
        uint32_t size;
        std::memcpy(&size, head + 4, 4);
        if (!std::memcmp(head, "fmt ", 4)) {
            std::vector<char> fmt(size);
            if (size < 16 || !f.read(fmt.data(), size)) return false;
            uint16_t format, channels, bits;
            uint32_t rate;
            std::memcpy(&format, fmt.data(), 2);
            std::memcpy(&channels, fmt.data() + 2, 2);
            std::memcpy(&rate, fmt.data() + 4, 4);
            std::memcpy(&bits, fmt.data() + 14, 2);
            format_ok = format == 1 && channels == 1 && rate == 16000 && bits == 16;
            if (size & 1) f.ignore(1);
        } else if (!std::memcmp(head, "data", 4)) {
            if (!format_ok || size == 0 || size % 2) return false;
            std::vector<int16_t> pcm(size / 2);
            if (!f.read(reinterpret_cast<char *>(pcm.data()), size)) return false;
            out.resize(pcm.size());
            for (size_t i = 0; i < pcm.size(); ++i) out[i] = pcm[i] / 32768.0f;
            return true;
        } else {
            f.ignore(size + (size & 1));
        }
    }
}

}  // namespace

int main(int argc, char ** argv) {
    if (argc < 5) {
        std::fprintf(stderr, "usage: %s <model.gguf> <threads> <cpu mask> <list> [--lang <code>] [--warmup <n>] [--no-mmap] [--env NAME=VALUE] [--verbose] [--force]\n",
                     argv[0]);
        return 2;
    }
    const std::string model = argv[1];
    const int threads = std::atoi(argv[2]);
    const unsigned long long mask = std::strtoull(argv[3], nullptr, 16);
    const std::string list = argv[4];
    std::string lang;
    int warmup = 1;
    bool no_mmap = false, force = false, verbose = false;
    for (int i = 5; i < argc; ++i) {
        const std::string a = argv[i];
        if (a == "--lang" && i + 1 < argc) lang = argv[++i];
        else if (a == "--warmup" && i + 1 < argc) warmup = std::atoi(argv[++i]);
        else if (a == "--no-mmap") no_mmap = true;
        else if (a == "--force") force = true;
        else if (a == "--verbose") verbose = true;
        else if (a == "--env" && i + 1 < argc) {
            // NAME=VALUE, set before the model loads: transcribe.cpp's tuning variables.
            const std::string kv = argv[++i];
            const size_t eq = kv.find('=');
            if (eq == std::string::npos || setenv(kv.substr(0, eq).c_str(), kv.substr(eq + 1).c_str(), 1) != 0) return 2;
        }
        else return 2;
    }
    if (threads < 1) return 2;
    const bool reported = cpu_runs_variant(VOICEENGINE_VARIANT);
    if (!reported && !force) {
        std::printf("# variant\t%s\tskipped: this CPU lacks its features\n", VOICEENGINE_VARIANT);
        return 10;
    }

    // As the app: the decoding thread pinned to the fast cores before the session starts its workers, which inherit it.
    if (mask != 0) {
        cpu_set_t set;
        CPU_ZERO(&set);
        for (int cpu = 0; cpu < 64; ++cpu) {
            if (mask & (1ULL << cpu)) CPU_SET(cpu, &set);
        }
        if (sched_setaffinity(0, sizeof set, &set) != 0) {
            std::perror("sched_setaffinity");
            return 2;
        }
    }

    std::vector<std::pair<std::string, std::string>> clips;
    {
        std::ifstream in(list);
        std::string line;
        while (std::getline(in, line)) {
            const size_t tab = line.find('\t');
            if (tab != std::string::npos) clips.emplace_back(line.substr(0, tab), line.substr(tab + 1));
        }
    }
    if (clips.empty()) return 2;

    if (verbose) {
        transcribe_log_set([](transcribe_log_level, const char * text, void *) {
            std::fputs(text, stderr);
            if (*text && text[std::strlen(text) - 1] != '\n') std::fputc('\n', stderr);
        }, nullptr);
    } else {
        transcribe_log_set([](transcribe_log_level, const char *, void *) {}, nullptr);
    }
    const Memory before = memory();
    const double load_started = now_ms(CLOCK_MONOTONIC);
    transcribe_model_load_params load;
    transcribe_model_load_params_init(&load);
    load.backend = TRANSCRIBE_BACKEND_CPU;
    load.no_mmap = no_mmap;
    transcribe_session_params options;
    transcribe_session_params_init(&options);
    options.n_threads = threads;
    transcribe_session * session = nullptr;
    if (transcribe_open(model.c_str(), &load, &options, &session) != TRANSCRIBE_OK) return 3;
    const double load_ms = now_ms(CLOCK_MONOTONIC) - load_started;
    const Memory loaded = memory();

    std::printf("# variant\t%s%s\n# threads\t%d\n# cpu mask\t%llx\n# mmap\t%s\n# load ms\t%.1f\n",
                VOICEENGINE_VARIANT, reported ? "" : " (forced: the CPU doesn't report its features)", threads, mask, no_mmap ? "no" : "yes", load_ms);
#if defined(_OPENMP)
    // What the OpenMP runtime runs with: openmp_runtime.c's KMP_BLOCKTIME unless --env set another.
    std::printf("# openmp\tblocktime %d ms\n", kmp_get_blocktime());
#else
    std::printf("# openmp\tnone (ggml's own threads)\n");
#endif
    std::printf("# memory before load kB\thwm=%ld anon=%ld file=%ld pss=%ld\n", before.hwm, before.rss_anon,
                before.rss_file, before.pss);
    std::printf("# memory after load kB\thwm=%ld anon=%ld file=%ld pss=%ld\n", loaded.hwm, loaded.rss_anon,
                loaded.rss_file, loaded.pss);
    std::printf("id\taudio_s\twall_ms\tcpu_ms\tmel_ms\tencode_ms\tdecode_ms\tload_ms\tpeak_rss_kb\trss_anon_kb\t"
                "rss_file_kb\tpss_kb\ttext\n");
    std::fflush(stdout);

    transcribe_run_params params;
    transcribe_run_params_init(&params);
    params.language = lang.empty() ? nullptr : lang.c_str();
    std::vector<float> pcm;
    for (int w = 0; w < warmup; ++w) {
        if (!read_wav(clips[0].second, pcm)) return 4;
        if (transcribe_run(session, pcm.data(), static_cast<int>(pcm.size()), &params) != TRANSCRIBE_OK) return 5;
    }
    for (const auto & [id, path] : clips) {
        if (!read_wav(path, pcm)) return 4;
        transcribe_reset_timings(session);
        const double wall = now_ms(CLOCK_MONOTONIC), cpu = now_ms(CLOCK_PROCESS_CPUTIME_ID);
        if (transcribe_run(session, pcm.data(), static_cast<int>(pcm.size()), &params) != TRANSCRIBE_OK) return 5;
        const double wall_ms = now_ms(CLOCK_MONOTONIC) - wall, cpu_ms = now_ms(CLOCK_PROCESS_CPUTIME_ID) - cpu;
        transcribe_timings timings;
        transcribe_timings_init(&timings);
        transcribe_get_timings(session, &timings);
        std::string text = transcribe_full_text(session) ? transcribe_full_text(session) : "";
        for (char & c : text) {
            if (c == '\t' || c == '\n' || c == '\r') c = ' ';
        }
        const Memory m = memory();
        std::printf("%s\t%.2f\t%.1f\t%.1f\t%.1f\t%.1f\t%.1f\t%.1f\t%ld\t%ld\t%ld\t%ld\t%s\n", id.c_str(),
                    pcm.size() / 16000.0, wall_ms, cpu_ms, timings.mel_ms, timings.encode_ms, timings.decode_ms,
                    load_ms, m.hwm, m.rss_anon, m.rss_file, m.pss, text.c_str());
        std::fflush(stdout);
    }
    transcribe_close(session);
    return 0;
}
