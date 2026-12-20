// Settings for the NDK's OpenMP runtime, which ggml threads through (CMakeLists.txt), linked into each library.
#include <stddef.h>
#include <stdlib.h>

// After a parallel step the runtime's threads spin for KMP_BLOCKTIME ms (200 by default) before they sleep, ready for
// the next. 20 ms covers the gaps between one transcription's steps, and spends less of a warm phone's power budget
// (which the working cores need) on spinning: on a Pixel 9 that throttled, 200 ms made Parakeet 110M slower than
// ggml's own pool, and 20 ms faster. Set when the library loads, before the runtime starts; a value already set wins.
__attribute__((constructor)) static void set_openmp_blocktime(void) { setenv("KMP_BLOCKTIME", "20", 0); }

// The libraries load no other code (check-imports.cmake). The runtime's only dlopen call is its tool loader (OMPT, for
// profilers named in OMP_TOOL_LIBRARIES); the link wraps dlopen (-Wl,--wrap=dlopen), so that call lands here and finds
// nothing to load.
__attribute__((visibility("hidden"))) void *__wrap_dlopen(const char *file, int flags) {
    (void) file;
    (void) flags;
    return NULL;
}
