cmake_minimum_required(VERSION 3.22)
project(voiceengine LANGUAGES C CXX)

# The voice engine's native library, libvoiceengine.so: transcribe.cpp (ggml) with Parakeet, Whisper and Silero VAD,
# behind Hex's JNI bridge (hexenglish.cpp), our own entry points (voiceengine_jni.cpp) and the fast-core pinning
# (cpu_affinity_jni.c). Adapted from the transcribe.cpp half of Hex's android/app/src/main/cpp/CMakeLists.txt; see
# ../../../HEX_NOTICE.md for what was copied and changed.
#
# transcribe.cpp vendors its own ggml, so it is a separate CMake build. ggml-no-debugger.patch (Hex's) keeps ggml_abort's
# backtrace in process instead of forking gdb or lldb, and transcribe-families.patch (ours) leaves only Parakeet,
# Whisper and Silero VAD in transcribe.cpp's model registry, so the linker drops the other families. Either failing to
# apply fails the build. The source is fetched while the native library builds, pinned to a commit and its SHA-256.
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
# Decoding needs optimized kernels even in the debuggable APK.
add_compile_options($<$<CONFIG:Debug>:-O2>)
# Only the JNI entry points (JNIEXPORT) are exported; unused code, such as ggml's backend loader, is dropped.
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)
add_compile_options(-fvisibility=hidden -ffunction-sections -fdata-sections)
find_program(PATCH_EXECUTABLE patch REQUIRED)

include(ExternalProject)
set(TRANSCRIBE_FLAGS "-fvisibility=hidden -ffunction-sections -fdata-sections")
ExternalProject_Add(transcribe_cpp
    URL https://codeload.github.com/anomalyco/transcribe.cpp/tar.gz/60bed89dab84f7c1fddc3a17ad7fa8a27ddfba19
    URL_HASH SHA256=45dbe23f9d061ba9182ff93770c61fa608cd53c8f3b6503c4efca1c9fd1045f6
    TLS_VERIFY ON
    DOWNLOAD_EXTRACT_TIMESTAMP ON
    PATCH_COMMAND ${PATCH_EXECUTABLE} -p1 -N -t -F0 -i ${CMAKE_CURRENT_LIST_DIR}/ggml-no-debugger.patch
        COMMAND ${PATCH_EXECUTABLE} -p1 -N -t -F0 -i ${CMAKE_CURRENT_LIST_DIR}/transcribe-families.patch
    CMAKE_ARGS -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE} -DANDROID_ABI=${ANDROID_ABI}
        -DANDROID_PLATFORM=${ANDROID_PLATFORM} -DANDROID_STL=${ANDROID_STL}
        -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=${ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES}
        -DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM} -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON
        "-DCMAKE_C_FLAGS=${TRANSCRIBE_FLAGS}" "-DCMAKE_CXX_FLAGS=${TRANSCRIBE_FLAGS} -fvisibility-inlines-hidden"
        -DTRANSCRIBE_BUILD_TESTS=OFF -DTRANSCRIBE_BUILD_EXAMPLES=OFF -DTRANSCRIBE_BUILD_TOOLS=OFF -DTRANSCRIBE_METAL=OFF
        -DTRANSCRIBE_VULKAN=OFF -DTRANSCRIBE_USE_SYSTEM_BLAS=OFF -DTRANSCRIBE_USE_OPENMP=OFF -DTRANSCRIBE_BUILD_SHARED=OFF
        -DTRANSCRIBE_GGML_BACKEND_DL=OFF -DTRANSCRIBE_INSTALL=OFF -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF
        -DGGML_CPU_ARM_ARCH=armv8-a
    INSTALL_COMMAND ""
    BUILD_BYPRODUCTS <BINARY_DIR>/src/libtranscribe.a <BINARY_DIR>/ggml/src/libggml.a
        <BINARY_DIR>/ggml/src/libggml-cpu.a <BINARY_DIR>/ggml/src/libggml-base.a)
ExternalProject_Get_Property(transcribe_cpp SOURCE_DIR BINARY_DIR)

add_library(voiceengine SHARED hexenglish.cpp voiceengine_jni.cpp cpu_affinity_jni.c)
add_dependencies(voiceengine transcribe_cpp)
target_compile_features(voiceengine PRIVATE cxx_std_17)
target_include_directories(voiceengine PRIVATE ${SOURCE_DIR}/include)
target_link_libraries(voiceengine PRIVATE -Wl,--start-group ${BINARY_DIR}/src/libtranscribe.a ${BINARY_DIR}/ggml/src/libggml.a
    ${BINARY_DIR}/ggml/src/libggml-cpu.a ${BINARY_DIR}/ggml/src/libggml-base.a -Wl,--end-group android log)
# Debug info and symbols are stripped here, so the library ships small whether or not the app's build strips
# native libraries.
target_link_options(voiceengine PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--strip-all)
add_custom_command(TARGET voiceengine POST_BUILD VERBATIM
    COMMAND ${CMAKE_COMMAND} -DNM=${CMAKE_NM} -DLIB=$<TARGET_FILE:voiceengine> -P ${CMAKE_CURRENT_LIST_DIR}/check-imports.cmake)
