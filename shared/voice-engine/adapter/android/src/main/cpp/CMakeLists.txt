cmake_minimum_required(VERSION 3.22)
project(voiceengine LANGUAGES C CXX)

# The voice engine's native libraries: transcribe.cpp (ggml) with Parakeet, Whisper and Silero VAD, behind Hex's JNI
# bridge (hexenglish.cpp), our own entry points (voiceengine_jni.cpp) and the fast-core pinning (cpu_affinity_jni.c).
# Adapted from the transcribe.cpp half of Hex's android/app/src/main/cpp/CMakeLists.txt; see ../../../HEX_NOTICE.md for
# what was copied and changed.
#
# transcribe.cpp vendors its own ggml, so it is a separate CMake build. ggml-no-debugger.patch (Hex's) keeps ggml_abort's
# backtrace in process instead of forking gdb or lldb, and transcribe-families.patch (ours) leaves only Parakeet,
# Whisper and Silero VAD in transcribe.cpp's model registry, so the linker drops the other families. Either failing to
# apply fails the build. The source is fetched while the native library builds, pinned to a commit and its SHA-256.
#
# opencode: ggml's CPU kernels are built once per CPU variant below, each into its own complete library, and
# NativeLibrary.kt loads the fastest one the phone's CPU reports (cpu_features_jni.c, in a library of its own built
# for plain ARMv8.0). ggml's own runtime choice (GGML_CPU_ALL_VARIANTS) needs GGML_BACKEND_DL, which loads the kernels
# with dlopen, and check-imports.cmake keeps dlopen out of these libraries.
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
# Decoding needs optimized kernels even in the debuggable APK.
add_compile_options($<$<CONFIG:Debug>:-O2>)
# Only the JNI entry points (JNIEXPORT) are exported; unused code, such as ggml's backend loader, is dropped.
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)
add_compile_options(-fvisibility=hidden -ffunction-sections -fdata-sections)
find_program(PATCH_EXECUTABLE patch REQUIRED)

# Compiling transcribe.cpp takes most of a new checkout's first build. With ccache installed, debug builds reuse what
# another checkout compiled: paths below the module are hashed relative to the build folder, and the folder itself is
# left out, so debug info may name the other checkout. Release builds always compile. ggml's own ccache support is off
# below because it has neither setting.
set(launcher_args "")
if(CMAKE_BUILD_TYPE STREQUAL "Debug")
    find_program(CCACHE_EXECUTABLE ccache HINTS /opt/homebrew/bin /usr/local/bin)
    if(CCACHE_EXECUTABLE)
        get_filename_component(module_dir ${CMAKE_CURRENT_LIST_DIR}/../../.. ABSOLUTE)
        set(launcher ${CMAKE_COMMAND} -E env CCACHE_BASEDIR=${module_dir} CCACHE_NOHASHDIR=1 ${CCACHE_EXECUTABLE})
        set(CMAKE_C_COMPILER_LAUNCHER ${launcher})
        set(CMAKE_CXX_COMPILER_LAUNCHER ${launcher})
        string(REPLACE ";" "|" launcher "${launcher}")
        set(launcher_args "-DCMAKE_C_COMPILER_LAUNCHER=${launcher}" "-DCMAKE_CXX_COMPILER_LAUNCHER=${launcher}")
    endif()
endif()

# The variants the app ships, as name=-march value[=items, comma separated: defines, compiler flags starting with "-",
# or CMake settings for transcribe.cpp's build starting with "+"]. The first is the baseline every arm64 phone runs;
# NativeLibrary.kt has the CPU features each other one needs, under the same names. A library is libvoiceengine.so for
# the baseline and libvoiceengine_<name>.so for the others.
#   armv8:   any arm64 CPU.
#   dotprod: SDOT and half-precision arithmetic (Cortex-A55, A75 and later; most phones from 2018 on). ggml's Q8_0
#            kernels, its own and tinyBLAS's (llamafile_sgemm), use SDOT. With half-precision arithmetic, Parakeet's
#            pointwise conv weights stay F16 and mapped from the file instead of F32 copies in memory
#            (VOICEENGINE_F16_POINTWISE, parakeet-f16-pointwise.patch): about 290 MB less for Parakeet V2. The
#            decoder's LSTM and joint weights stay F16 too (TRANSCRIBE_DECODER_F16, parakeet-decoder-weights.patch), so
#            each token reads half the bytes: 5 to 10% less wait for Parakeet 110M.
# No i8mm (SMMLA) variant: ggml drops tinyBLAS from a build with i8mm for its i8mm vec_dot kernels, which ran slower
# than the dotprod build on an arm64 emulator, and keeping tinyBLAS (VOICEENGINE_KEEP_TINYBLAS,
# ggml-keep-tinyblas.patch) ran as fast as dotprod. lab/bench builds those to measure on phones.
set(VOICEENGINE_VARIANTS armv8=armv8-a
    dotprod=armv8.2-a+dotprod+fp16=VOICEENGINE_F16_POINTWISE,TRANSCRIBE_DECODER_F16)
# More variants of transcribe.cpp and ggml alone (no library), the same way, for lab/bench.
set(VOICEENGINE_EXTRA_VARIANTS "" CACHE STRING "Variants built for lab/bench only, as VOICEENGINE_VARIANTS")

include(ExternalProject)
set(TRANSCRIBE_FLAGS "-fvisibility=hidden -ffunction-sections -fdata-sections")
set(TRANSCRIBE_PATCHES ggml-no-debugger.patch transcribe-families.patch ggml-keep-tinyblas.patch
    parakeet-f16-pointwise.patch parakeet-decoder-weights.patch ggml-sgemm-q0-chunks.patch)
# The source and builds live in a folder named after the patches, so changing one starts from a fresh source instead
# of patching an already patched one.
set(patches_text "")
set(patch_commands PATCH_COMMAND)
foreach(patch IN LISTS TRANSCRIBE_PATCHES)
    file(READ ${CMAKE_CURRENT_LIST_DIR}/${patch} text)
    string(APPEND patches_text "${patch}\n${text}")
    set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS ${CMAKE_CURRENT_LIST_DIR}/${patch})
    list(APPEND patch_commands ${PATCH_EXECUTABLE} -p1 -N -t -F0 -i ${CMAKE_CURRENT_LIST_DIR}/${patch} COMMAND)
endforeach()
list(POP_BACK patch_commands)
string(SHA256 patches_hash "${patches_text}")
string(SUBSTRING "${patches_hash}" 0 12 patches_hash)
set(TRANSCRIBE_PREFIX ${CMAKE_CURRENT_BINARY_DIR}/transcribe-${patches_hash})
# Downloaded and patched once; every variant builds from this source.
ExternalProject_Add(transcribe_src
    PREFIX ${TRANSCRIBE_PREFIX}/src
    URL https://codeload.github.com/anomalyco/transcribe.cpp/tar.gz/60bed89dab84f7c1fddc3a17ad7fa8a27ddfba19
    URL_HASH SHA256=45dbe23f9d061ba9182ff93770c61fa608cd53c8f3b6503c4efca1c9fd1045f6
    TLS_VERIFY ON
    DOWNLOAD_EXTRACT_TIMESTAMP ON
    ${patch_commands}
    CONFIGURE_COMMAND ""
    BUILD_COMMAND ""
    INSTALL_COMMAND "")
ExternalProject_Get_Property(transcribe_src SOURCE_DIR)
set(TRANSCRIBE_SOURCE_DIR ${SOURCE_DIR})

set(VOICEENGINE_LIBRARIES "")
foreach(variant IN LISTS VOICEENGINE_VARIANTS VOICEENGINE_EXTRA_VARIANTS)
    # name=march[=items]; the items may hold "=" themselves (-mtune=...).
    string(REGEX MATCH "^([^=]+)=([^=]+)(=(.*))?$" parsed "${variant}")
    set(name ${CMAKE_MATCH_1})
    set(march ${CMAKE_MATCH_2})
    set(defines "${CMAKE_MATCH_4}")
    set(flags "${TRANSCRIBE_FLAGS}")
    set(cmake_args "")

    # ggml threads through OpenMP (the NDK's runtime, linked in) rather than its own pool, whose barrier waiters give
    # up their core (sched_yield) when a slower core keeps them waiting: about 40% less wait for Parakeet 110M on a
    # Pixel 9 (1 + 3 big cores of different speeds), the same on a Galaxy A15, and less CPU time on both. transcribe.cpp defaults it off for
    # libraries a process may unload and for clashes with another OpenMP runtime; neither applies here (an Android app
    # never unloads it, and the runtime's symbols stay hidden). "+GGML_OPENMP=OFF" in a variant (lab/bench) measures
    # ggml's own pool.
    set(openmp ON)
    if(defines MATCHES "(^|,)\\+GGML_OPENMP=OFF(,|$)")
        set(openmp OFF)
    endif()
    if(defines)
        # Defines, or compiler flags where an item starts with "-", or CMake settings for transcribe.cpp's build where
        # it starts with "+" (+GGML_OPENMP=OFF).
        string(REPLACE "," ";" defines "${defines}")
        foreach(define IN LISTS defines)
            if(define MATCHES "^-")
                string(APPEND flags " ${define}")
            elseif(define MATCHES "^\\+(.*)")
                list(APPEND cmake_args "-D${CMAKE_MATCH_1}")
            else()
                string(APPEND flags " -D${define}")
            endif()
        endforeach()
    endif()
    ExternalProject_Add(transcribe_${name}
        PREFIX ${TRANSCRIBE_PREFIX}/${name}
        DOWNLOAD_COMMAND ""
        SOURCE_DIR ${TRANSCRIBE_SOURCE_DIR}
        DEPENDS transcribe_src
        LIST_SEPARATOR "|"
        CMAKE_ARGS -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE} -DANDROID_ABI=${ANDROID_ABI}
            -DANDROID_PLATFORM=${ANDROID_PLATFORM} -DANDROID_STL=${ANDROID_STL}
            -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=${ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES}
            -DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM} -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON
            "-DCMAKE_C_FLAGS=${flags}" "-DCMAKE_CXX_FLAGS=${flags} -fvisibility-inlines-hidden"
            -DTRANSCRIBE_BUILD_TESTS=OFF -DTRANSCRIBE_BUILD_EXAMPLES=OFF -DTRANSCRIBE_BUILD_TOOLS=OFF
            -DTRANSCRIBE_METAL=OFF -DTRANSCRIBE_VULKAN=OFF -DTRANSCRIBE_USE_SYSTEM_BLAS=OFF
            -DTRANSCRIBE_BUILD_SHARED=OFF -DTRANSCRIBE_GGML_BACKEND_DL=OFF -DTRANSCRIBE_INSTALL=OFF -DGGML_NATIVE=OFF
            -DGGML_OPENMP=${openmp} -DGGML_CPU_ARM_ARCH=${march} -DGGML_CCACHE=OFF
            ${launcher_args} ${cmake_args}
        INSTALL_COMMAND ""
        BUILD_BYPRODUCTS <BINARY_DIR>/src/libtranscribe.a <BINARY_DIR>/ggml/src/libggml.a
            <BINARY_DIR>/ggml/src/libggml-cpu.a <BINARY_DIR>/ggml/src/libggml-base.a)
    ExternalProject_Get_Property(transcribe_${name} BINARY_DIR)

    # transcribe.cpp and ggml of this variant, for the library below and for lab/bench (VOICEENGINE_ENGINES lists them).
    set_property(GLOBAL APPEND PROPERTY VOICEENGINE_ENGINES ${name})
    add_library(transcribe_engine_${name} INTERFACE)
    add_dependencies(transcribe_engine_${name} transcribe_${name})
    target_include_directories(transcribe_engine_${name} INTERFACE ${TRANSCRIBE_SOURCE_DIR}/include)
    target_link_libraries(transcribe_engine_${name} INTERFACE -Wl,--start-group ${BINARY_DIR}/src/libtranscribe.a
        ${BINARY_DIR}/ggml/src/libggml.a ${BINARY_DIR}/ggml/src/libggml-cpu.a ${BINARY_DIR}/ggml/src/libggml-base.a
        -Wl,--end-group)
    if(openmp)
        # openmp_runtime.c sets the runtime up and stubs its one dlopen call.
        target_sources(transcribe_engine_${name} INTERFACE ${CMAKE_CURRENT_LIST_DIR}/openmp_runtime.c)
        target_compile_options(transcribe_engine_${name} INTERFACE -fopenmp)
        target_link_options(transcribe_engine_${name} INTERFACE -fopenmp -static-openmp -Wl,--wrap=dlopen)
    endif()

    if(NOT variant IN_LIST VOICEENGINE_VARIANTS)
        continue()
    elseif(VOICEENGINE_LIBRARIES)
        set(library voiceengine_${name})
    else()
        set(library voiceengine)
    endif()
    list(APPEND VOICEENGINE_LIBRARIES ${library})
    add_library(${library} SHARED hexenglish.cpp voiceengine_jni.cpp cpu_affinity_jni.c)
    target_compile_features(${library} PRIVATE cxx_std_17)
    target_link_libraries(${library} PRIVATE transcribe_engine_${name} android log)
    # Debug info and symbols are stripped here, so the library ships small whether or not the app's build strips
    # native libraries.
    target_link_options(${library} PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--strip-all)
    add_custom_command(TARGET ${library} POST_BUILD VERBATIM
        COMMAND ${CMAKE_COMMAND} -DNM=${CMAKE_NM} -DLIB=$<TARGET_FILE:${library}> -P ${CMAKE_CURRENT_LIST_DIR}/check-imports.cmake)
endforeach()

# Which variant this CPU runs, read before any of them loads. Built for the baseline only.
add_library(voiceengine_cpu SHARED cpu_features_jni.c)
target_link_options(voiceengine_cpu PRIVATE -Wl,--gc-sections -Wl,--strip-all)
add_custom_command(TARGET voiceengine_cpu POST_BUILD VERBATIM
    COMMAND ${CMAKE_COMMAND} -DNM=${CMAKE_NM} -DLIB=$<TARGET_FILE:voiceengine_cpu> -P ${CMAKE_CURRENT_LIST_DIR}/check-imports.cmake)
