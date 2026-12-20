cmake_minimum_required(VERSION 3.22)
project(voiceengine_bench LANGUAGES C CXX)

# voiceengine-bench-<variant>: bench.cpp linked with each CPU variant's transcribe.cpp and ggml, built exactly as
# libvoiceengine's (the adapter's CMakeLists.txt, included here), for the app's variants and VOICEENGINE_EXTRA_VARIANTS.
# run.sh configures this with the NDK's toolchain.
add_subdirectory(${CMAKE_CURRENT_LIST_DIR}/../../adapter/android/src/main/cpp engine)

get_property(engines GLOBAL PROPERTY VOICEENGINE_ENGINES)
foreach(name IN LISTS engines)
    add_executable(voiceengine-bench-${name} bench.cpp)
    target_compile_features(voiceengine-bench-${name} PRIVATE cxx_std_17)
    target_compile_definitions(voiceengine-bench-${name} PRIVATE VOICEENGINE_VARIANT="${name}")
    target_link_libraries(voiceengine-bench-${name} PRIVATE transcribe_engine_${name} log)
    target_link_options(voiceengine-bench-${name} PRIVATE -Wl,--gc-sections)
endforeach()
