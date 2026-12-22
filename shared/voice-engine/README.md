# Voice engine

On-device dictation: record a take and turn it into text on the phone. Speech never leaves the device. iOS runs
NVIDIA's Parakeet TDT 0.6B v2 by default, Android the smaller Parakeet TDT-CTC 110M, with 0.6B v2 as the more accurate
option.

The Android side is a standalone Gradle module, `:voice-engine`, with no dependency on an app's code, resources or
package name. OpenCode Mobile and Hex Code both use it, and both iOS apps link `VoiceEngineKit`.

## What runs where

| Platform | Default model | Runtime | Where it's set |
|---|---|---|---|
| iOS | Parakeet TDT 0.6B v2 | FluidAudio 0.18.5, speech recognition only (CoreML, Apple Neural Engine) | `adapter/ios/` (Swift package `VoiceEngineKit`) |
| Android | Parakeet TDT-CTC 110M, Q8_0 GGUF (135 MB); 0.6B v2 (730 MB) is more accurate and about four times slower | [transcribe.cpp](https://github.com/anomalyco/transcribe.cpp) (ggml) on the CPU, one thread on each core `Cores` picks: of those the app's cpuset allows, less two for the app's own threads (one under 6 cores), the strongest k (at most 8) with the most k × the slowest one's capacity | `SpeechModels.DICTATION_DEFAULT` and `EngineOptions` in `adapter/android/` |

## The Android engine

One native library, `libvoiceengine`, built from source with the NDK when the module builds:

- **transcribe.cpp** at a pinned commit (checked by SHA-256), with its own ggml. A patch keeps three model families and
  drops the rest at link time:
  - **Parakeet** for English: TDT-CTC 110M (the default) and TDT 0.6B v2 (more accurate, larger);
  - **Whisper** for other languages (`EngineOptions.language`, or detected);
  - **Silero VAD** for the pause detector that cuts a locked take into parts (`PauseDetector`).
- ggml runs on the CPU with its NEON kernels, its threads through the NDK's OpenMP runtime (linked in) instead of
  ggml's own pool, whose waiting threads give up their cores on phones with cores of different speeds. Its threads
  spin 20 ms after each step (`KMP_BLOCKTIME`, set in `openmp_runtime.c`), and each run pins them to its cores.
  There is no GPU, NPU or XNNPACK path.
- It's built twice, and `NativeLibrary.kt` loads the faster one the CPU can run (the kernel's `AT_HWCAP` bits, read by
  the tiny `libvoiceengine_cpu.so`):
  - `libvoiceengine.so` for any arm64 CPU (ARMv8.0);
  - `libvoiceengine_dotprod.so` for CPUs with the dot product and half-precision instructions (Cortex-A55, A75 and
    later, most phones from 2018 on). ggml's 8-bit matrix kernels use `SDOT` there, about twice as fast, and
    Parakeet's pointwise convolution weights stay F16 in the mapped file instead of F32 copies (about 290 MB less
    for Parakeet V2). Its decoder's LSTM and joint weights stay F16 too, so each token reads half the bytes.

  There's no i8mm build: ggml swaps its faster tinyBLAS kernels for its i8mm ones there, which ran slower. ggml's own
  runtime choice (`GGML_CPU_ALL_VARIANTS`) needs `dlopen`, which the import check below forbids.
- The JNI bridge and the build are adapted from [Hex](https://github.com/anomalyco/hex)'s Android app
  (`adapter/android/HEX_NOTICE.md` lists what was copied and changed).
- Only `arm64-v8a` is built. On other ABIs `NativeSpeech.isSupported` is false and the engine reports speech as not
  supported instead of crashing.
- About 2.8 MB stripped for each build, 5.6 MB together (0.4 MB of each is OpenMP). The libraries export only JNI
  entry points, and the build fails if they import calls that start or trace processes or load other libraries
  (`check-imports.cmake`, from Hex); OpenMP's one `dlopen` call, its profiler-tool loader, goes to a stub that loads
  nothing (`openmp_runtime.c`).
- The model file is memory-mapped, so most of its memory is clean file pages the system can drop. A process's RSS
  counts them, so it shows about the file's size more than the engine's own memory.

Android's own on-device recognizer (Android 13 and later) is also listed, for comparison in the lab.

The module's minimum is API 24 so OpenCode Mobile can link it without a manifest override, which makes Android Lint
misread the app's minimum. The engine is supported from Android 8.0 (API 26) on arm64: OpenCode Mobile touches it
only behind `OnDeviceSpeechGate`, and Hex Code's own minimum is API 26.

## Models

- **The list:** `adapter/android/src/main/assets/lab/models.json`, written by `lab/make-models.py`. Every model is one
  GGUF file published by transcribe.cpp's authors on Hugging Face, pinned to a revision, with its size, SHA-256,
  family and languages.
- **Custom models:** `VoiceEngine.addCustomModel(url, sha256, family)` registers any GGUF file of a family the library
  keeps (Parakeet or Whisper) by HTTPS URL. It's kept across launches, listed after the bundled models, and downloads
  and checks like them.
- **Downloads** go through Hex's `ModelStore`, one file at a time, into the app's no-backup folder, `models/<id>/`:
  - resumed with an HTTP `Range` after a dropped connection;
  - held back on a network that charges for data when the model is Wi-Fi-first (all the bundled ones), until the
    person chooses mobile data (`VoiceEngine.useMobileData`);
  - checked against the pinned size and SHA-256, and moved into place atomically;
  - hashed again once per process before the first load.
- **Skipping the download on a test phone:** copy the files in yourself. Each one is named
  `<file name without .gguf>-<sha256>.gguf`. `adb push` alone isn't readable by the app on recent Android, so use
  `run-as`:

```bash
adb -s <serial> push <file>.gguf /data/local/tmp/
```

```bash
adb -s <serial> shell "chmod a+r /data/local/tmp/<file>.gguf && run-as dev.opencode.hexcode sh -c 'mkdir -p no_backup/models/<id> && cp /data/local/tmp/<file>.gguf no_backup/models/<id>/<file>-<sha256>.gguf' && rm /data/local/tmp/<file>.gguf"
```

## Layout

- `Package.swift` and `adapter/ios/`: the Swift package `VoiceEngineKit`.
  - **Public surface:** `VoiceEngine.swift`.
  - **Transcriber:** `ParakeetTranscriber.swift` (FluidAudio).
  - **Recorder:** `TakeRecorder.swift` (16 kHz WAV takes).
  - The transcriber and recorder are adapted from Hex's iOS app (MIT; see `THIRD_PARTY_NOTICES.md`).
- `adapter/android/`: the Gradle module `:voice-engine`.
  - **Public surface:** `VoiceEngine.kt`, `PauseDetector.kt`, `SpeechModels.kt`.
  - **Engines:** `Engines.kt` (transcribe.cpp and Android's recognizer), `Transcribe.kt` (the native calls).
  - **Downloads:** `hex/ModelStore.kt` (from Hex).
  - **Lab:** `SpeechLab.kt` (the speech model lab and its word error rate).
  - **Native code:** `src/main/cpp/`.
  - **On-device test:** `src/androidTest/` runs every engine and the pause detector on the bundled clips. Push the GGUF
    files to `/data/local/tmp/ve/` first, then run
    `./gradlew :voice-engine:connectedDebugAndroidTest` from `android/`; results are in logcat under `VoiceEngineTest`.
- `lab/`: scripts that make test clips and model lists, run lab runs and score results, and `lab/bench/`, the native
  benchmark.

## The speech model lab (Android)

Hex Code's Settings › Developer has the lab, where you can:
- download, delete and switch models;
- choose the picked cores or all of them, and Whisper's language;
- run every downloaded model through a clip set;
- read a sentence aloud with your own voice, which is scored too;
- share the results as CSV.

Results are kept in `/sdcard/Android/data/dev.opencode.hexcode/files/lab/results.jsonl`, one JSON object per clip.

**Running without taps:** debug builds take launch extras:
- `HexCodeLab`: model ids, comma separated, or `all`.
- `HexCodeLabOptions`: `allCores` and `lang=<code>`, comma separated.
- `HexCodeLabSet`: a clip set copied into `files/lab-sets/<name>/`.

`lab/run-android.sh` runs a list of them one after another. It restarts the app for each run, so a model that
runs out of memory only loses its own run:

```bash
shared/voice-engine/lab/run-android.sh <serial> "parakeet-v2-q8,parakeet-110m-q8||" "whisper-base-q8|lang=en|edacc"
```

```bash
adb -s <serial> pull /sdcard/Android/data/dev.opencode.hexcode/files/lab/results.jsonl results-<phone>.jsonl
```

The lab keeps the screen on while it runs, because a locked screen throttles the app. Long sessions heat the
phone too, so give it a few minutes between big runs, and repeat any close call.

## The native benchmark (Android)

`lab/bench/` runs the engine without the app: `bench.cpp` linked with each CPU build of transcribe.cpp and ggml, the
same as the app's, to measure on phones. One command builds it, downloads the model, runs it on the device, and prints
a table (word errors, wait per 10 s of speech, the mel, encoder and decoder split, load, peak RSS and PSS), with the
commit, build flags, device and its thermal status:

```bash
ANDROID_SERIAL=<serial> shared/voice-engine/lab/bench/run.sh
```

By default it runs Parakeet 110M on the technical set, three passes per build taking turns (A B A B), and gives each
build's best and median pass and the thermal status of each pass, on the cores and thread count the app picks; it
takes about 80 seconds once built. Model ids as arguments
pick others. `VE_BENCH_CONFIGS` compares thread counts, CPU masks or bench arguments instead of builds,
`VE_BENCH_EXTRA=lab` adds the i8mm builds and the ARMv8.0 build with F16 weights, `VE_BENCH_SETS="edacc=<folder>"`
adds a clip set, and the comment at the top of `run.sh` lists the other settings. Results stay in the work folder it
prints. An arm64 emulator hides i8mm from its guest, so it skips those builds unless `VE_BENCH_ARGS=--force`.

## The lab on iOS

Debug builds take `-HexCodeLab <set>`. It runs the clips of `Documents/<set>/` (the same `clips.json` and WAVs as
on Android) through FluidAudio after one warm-up run, and writes `Documents/lab/<set>.jsonl` in the Android
result format:

```bash
xcrun devicectl device copy to --device <device id> --domain-type appDataContainer --domain-identifier dev.opencode.hexcode --source <clip set folder> --destination Documents/<set>
```

```bash
xcrun devicectl device process launch --device <device id> --terminate-existing dev.opencode.hexcode -- -HexCodeLab <set>
```

```bash
xcrun devicectl device copy from --device <device id> --domain-type appDataContainer --domain-identifier dev.opencode.hexcode --source Documents/lab/<set>.jsonl --destination results-iphone-<set>.jsonl
```

For the bundled set, use `adapter/android/src/lab/assets/lab/` as the clip set folder and `technical` as the name.

## Clip sets

- **technical:** bundled with Hex Code, not OpenCode Mobile (`adapter/android/src/lab/assets/lab/`). 12 clips, 81 s
  and 239 words of technical English, spoken by macOS text-to-speech voices. It's clean audio, good for timing and for
  big quality gaps. `lab/make-technical-clips.py` writes it.
- **edacc:** never committed, because the corpus may not be redistributed. 99 utterances, 13 minutes and 2,112
  words of real conversation from [EdAcc](https://huggingface.co/datasets/edinburghcstr/edacc)'s test split, with
  speakers of 21 first languages. Download a few `test-*.parquet` shards, then run
  `lab/make-edacc-set.py <shards> <out>`. Copy the result to `files/lab-sets/edacc/` on Android, or
  `Documents/edacc/` on iOS.

Any folder with a `clips.json` (`{"clips": [{"id", "file", "seconds", "voice", "reference"}]}`) and 16 kHz mono
16-bit WAVs works as a set.

## Scoring

```bash
python3 shared/voice-engine/lab/score.py results-*.jsonl
```

It prints one table per phone and clip set from the latest run of each model and setting:
- **Wait:** time from the end of the audio to the text, scaled to 10 s of speech.
- **Longest clip:** the wait on the longest clip.
- **Word errors:** words wrong against the reference. Case, punctuation, camelCase, digits against words and
  "uh"/"um" don't count.
- **Differs from default:** words that differ from Android's default, Parakeet 110M on transcribe.cpp.
- **Load time** and **memory**.

The app uses the same word rules (`Wer` in `SpeechLab.kt`).
