# Code from Hex

Parts of this module are copied from the Android app of [Hex](https://github.com/anomalyco/hex) at commit
`f2454f70e`, under the MIT License below.

| File here | Copied from (`android/app/src/` in Hex) | Changes |
|---|---|---|
| `src/main/cpp/hexenglish.cpp` | `main/cpp/hexenglish.cpp` | JNI entry points renamed from `ly.anoma.hex.speech.Parakeet` to `dev.opencode.voiceengine.hex.Parakeet` |
| `src/main/cpp/check-imports.cmake` | `main/cpp/check-imports.cmake` | none |
| `src/main/cpp/ggml-no-debugger.patch` | `main/cpp/ggml-no-debugger.patch` | none |
| `src/main/cpp/.gitattributes` | `main/cpp/.gitattributes` | none |
| `src/main/cpp/CMakeLists.txt` | `main/cpp/CMakeLists.txt` | the transcribe.cpp half only (no whisper.cpp), the library `libvoiceengine` with our JNI files, our families patch instead of `transcribe-parakeet-only.patch`, symbols stripped at link time; one source download built once per CPU variant (`libvoiceengine`, `libvoiceengine_dotprod`) with our ggml and Parakeet patches and ggml threaded through the NDK's OpenMP runtime, the `libvoiceengine_cpu` feature check, and targets for `lab/bench` |
| `src/main/java/dev/opencode/voiceengine/hex/ModelStore.kt` | `main/java/ly/anoma/hex/speech/ModelStore.kt` | package; a public constructor instead of Hex's two fixed models; the folder as a parameter (Hex: `noBackupFilesDir`); `anyHost` for custom models; `downloadNow`, a blocking download with a byte callback and a stop check that keeps the partial file, and closes its connection when the check says stop so a stalled read ends at once; a rename in place of `Files.move`, which needs API 26; the problems `Damaged` (checksum) and `Missing` (401, 403, 404, 410) besides Hex's three; `partIn` internal; a neutral User-Agent. The comment above the class lists them, and the new code is marked `opencode` |
| `src/main/java/dev/opencode/voiceengine/hex/Parakeet.kt` | `main/java/ly/anoma/hex/speech/Parakeet.kt` | package; loads `libvoiceengine` through our `NativeLibrary` (the variant for the CPU) |
| `src/test/java/dev/opencode/voiceengine/hex/ModelStoreTest.kt` | `test/java/ly/anoma/hex/speech/ModelStoreTest.kt` | package; builds the store Hex's `ModelStore.english` was |

Our own files next to them: `src/main/cpp/voiceengine_jni.cpp` (sessions with up to 8 threads, decoding with a language, Silero VAD),
`src/main/cpp/transcribe-families.patch` (keeps Parakeet, Whisper and Silero VAD in transcribe.cpp, where Hex keeps
Parakeet only), `src/main/cpp/cpu_features_jni.c` and `NativeLibrary.kt` (which CPU variant to load),
`src/main/cpp/parakeet-f16-pointwise.patch` (F16 pointwise conv weights on CPUs with F16 arithmetic),
`src/main/cpp/parakeet-decoder-weights.patch` (F16 decoder weights there too),
`src/main/cpp/ggml-sgemm-q0-chunks.patch` (tinyBLAS's Q8_0 tiles shared out as threads finish),
`src/main/cpp/openmp_runtime.c` (the OpenMP runtime's settings and its `dlopen` stub) and
`src/main/cpp/ggml-keep-tinyblas.patch` (tinyBLAS in an i8mm build, for the benchmark).

Not copied: Hex's whisper.cpp library (`hexspeech.cpp` and its patches), since transcribe.cpp runs Whisper too, and
Hex's microphone, routing and text cleanup code.

```text
MIT License

Copyright (c) 2026 Christopher Langton

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
