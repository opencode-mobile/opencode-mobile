#!/bin/bash
# The voice engine's native benchmark on an Android phone or arm64 emulator, in one command:
#
#   ANDROID_SERIAL=<serial> shared/voice-engine/lab/bench/run.sh [model id ...]
#
# Builds bench.cpp with the NDK once per CPU variant of libvoiceengine (the same transcribe.cpp and ggml build),
# downloads the models from models.json (checked against their SHA-256) unless they are cached, pushes everything to
# the device and runs each configuration (by default, each of the app's variants) over the clip sets there, pulls the
# TSVs and prints the table (table.py). The model defaults to Parakeet 110M (Q8_0) and the set to the bundled
# technical clips: about 2 minutes on a phone.
#
# A phone heats as it runs and slows down, so the configurations take turns: pass 1 of each, then pass 2 of each,
# and so on (A B A B ...). The table gives each one's best and median pass, and the thermal status and CPU
# contention before each pass.
# Variants the device's CPU can't run are listed as skipped.
#
# Settings, all optional:
#   VE_BENCH_PASSES    passes over the clips per configuration (default 3)
#   VE_BENCH_COOLDOWN  seconds of rest before each run (default 5)
#   VE_BENCH_SETS      more clip sets, "name=folder name=folder"; each folder has clips.json and its WAVs (as
#                      make-edacc-set.py writes). The bundled technical set always runs. Never commit these sets.
#   VE_BENCH_VARIANTS  variant names to run (default: all built)
#   VE_BENCH_EXTRA     variants to build next to the app's, as VOICEENGINE_VARIANTS in the adapter's CMakeLists.txt,
#                      or "lab" for armv8_f16pw (the baseline with F16 pointwise weights), i8mm (ggml's i8mm build)
#                      and i8mm_tinyblas (i8mm keeping tinyBLAS). Default: none, only the app's.
#   VE_BENCH_CONFIGS   configurations instead of one per variant, ";" separated, each "label=variant threads cpu-mask
#                      [bench arguments]", for example "t4=dotprod 4 f0;t2=dotprod 2 c0". Labels are letters, digits,
#                      "_" and "-".
#   VE_BENCH_THREADS   threads (default: one per core the app picks, as Cores in VoiceEngine.kt does)
#   VE_BENCH_CPUS      CPU mask in hex to pin to (default: those cores)
#   VE_BENCH_ARGS      more bench arguments for every run, such as --no-mmap or "--warmup 0"
#   VE_BENCH_OUT       work folder on this computer (default: $TMPDIR/voice-engine-bench)
#   VE_BENCH_MODELS    folder of cached models (default: $VE_BENCH_OUT/models)
#   VE_BENCH_MODELS_JSON  model list to take the ids from, in models.json's format (default: the app's models.json),
#                      to measure models the app doesn't offer
#   ANDROID_HOME       Android SDK (default: ~/Library/Android/sdk); the NDK and CMake versions are the module's
set -euo pipefail

: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the device to run on (adb devices)}"
export ANDROID_SERIAL
here=$(cd "$(dirname "$0")" && pwd)
lab=$(dirname "$here")
# The model list ships in the library; the technical clips are only in Hex Code and the instrumented test.
assets="$lab/../adapter/android/src/main/assets/lab"
clips="$lab/../adapter/android/src/lab/assets/lab"
sdk=${ANDROID_HOME:-$HOME/Library/Android/sdk}
ndk="$sdk/ndk/27.2.12479018"
cmake_bin="$sdk/cmake/3.31.6/bin"
out=${VE_BENCH_OUT:-${TMPDIR:-/tmp}/voice-engine-bench}
models_dir=${VE_BENCH_MODELS:-$out/models}
cooldown=${VE_BENCH_COOLDOWN:-5}
passes=${VE_BENCH_PASSES:-3}
device_dir=/data/local/tmp/vebench
models=("$@")
[ ${#models[@]} -gt 0 ] || models=(parakeet-110m-q8)
mkdir -p "$out" "$models_dir"

extra=${VE_BENCH_EXTRA:-}
if [ "$extra" = lab ]; then
  extra="armv8_f16pw=armv8-a=VOICEENGINE_F16_POINTWISE;i8mm=armv8.2-a+dotprod+fp16+i8mm=VOICEENGINE_F16_POINTWISE"
  extra="$extra;i8mm_tinyblas=armv8.2-a+dotprod+fp16+i8mm=VOICEENGINE_F16_POINTWISE,VOICEENGINE_KEEP_TINYBLAS"
fi
echo "== building the benchmark"
"$cmake_bin/cmake" -S "$here" -B "$out/build" -G Ninja -DCMAKE_MAKE_PROGRAM="$cmake_bin/ninja" \
  -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON \
  -DCMAKE_BUILD_TYPE=Release -Wno-deprecated "-DVOICEENGINE_EXTRA_VARIANTS=$extra" >/dev/null
"$cmake_bin/cmake" --build "$out/build" >/dev/null
# The app's variants (VOICEENGINE_VARIANTS in the adapter's CMakeLists.txt), then the extra ones.
built=$(python3 -I - "$lab/../adapter/android/src/main/cpp/CMakeLists.txt" <<'EOF'
import re, sys
body = re.search(r"^set\(VOICEENGINE_VARIANTS\s+(.*?)\)", open(sys.argv[1]).read(), re.M | re.S)[1]
print(";".join(v for v in re.split(r"[\s;\"]+", body) if v))
EOF
)${extra:+;$extra}
variants=()
for v in $(echo "$built" | tr ';' ' '); do
  name=${v%%=*}
  if [ -z "${VE_BENCH_VARIANTS:-}" ] || [[ " $VE_BENCH_VARIANTS " == *" $name "* ]]; then variants+=("$name"); fi
done

echo "== models: ${models[*]}"
files=()
for id in "${models[@]}"; do
  line=$(python3 -I - "${VE_BENCH_MODELS_JSON:-$assets/models.json}" "$id" <<'EOF'
import json, sys
m = next((m for m in json.load(open(sys.argv[1]))["models"] if m["id"] == sys.argv[2]), None)
if not m or m["engine"] != "transcribe.cpp": sys.exit(f"no transcribe.cpp model {sys.argv[2]} in models.json")
f = m["files"][0]
print(f["name"], f["url"], f["sha256"], m.get("languages", ["en"])[0] if m["family"] == "whisper" else "")
EOF
  )
  read -r name url sha lang <<<"$line"
  if [ ! -f "$models_dir/$name" ] || [ "$(shasum -a 256 "$models_dir/$name" | cut -d' ' -f1)" != "$sha" ]; then
    echo "   downloading $name"
    curl -fL --retry 3 -o "$models_dir/$name.part" "$url"
    [ "$(shasum -a 256 "$models_dir/$name.part" | cut -d' ' -f1)" = "$sha" ] || { echo "$name: SHA-256 mismatch" >&2; exit 1; }
    mv "$models_dir/$name.part" "$models_dir/$name"
  fi
  files+=("$id|$name|$lang")
done

sets=("technical=$clips")
for s in ${VE_BENCH_SETS:-}; do sets+=("$s"); done

stamp=$(date +%Y%m%d-%H%M%S)
results="$out/results/$stamp"
mkdir -p "$results/sets"

echo "== pushing to the device"
adb wait-for-device
adb shell "mkdir -p $device_dir/bin $device_dir/models $device_dir/sets $device_dir/results && rm -f $device_dir/results/*"
# Stripped: the build keeps symbols for profiling (simpleperf report --symfs), the phone doesn't need them.
strip="$ndk/toolchains/llvm/prebuilt/$(ls "$ndk/toolchains/llvm/prebuilt" | head -1)/bin/llvm-strip"
for v in $(echo "$built" | tr ';' '\n' | cut -d= -f1); do
  "$strip" -o "$out/voiceengine-bench-$v" "$out/build/voiceengine-bench-$v"
  adb push -q "$out/voiceengine-bench-$v" "$device_dir/bin/" >/dev/null
done
for f in "${files[@]}"; do
  IFS='|' read -r id name lang <<<"$f"
  size=$(stat -f %z "$models_dir/$name" 2>/dev/null || stat -c %s "$models_dir/$name")
  [ "$(adb shell "stat -c %s $device_dir/models/$name 2>/dev/null" | tr -d '\r')" = "$size" ] ||
    adb push "$models_dir/$name" "$device_dir/models/$name" >/dev/null
done
for s in "${sets[@]}"; do
  name=${s%%=*}
  folder=${s#*=}
  # On this computer: id, seconds and reference per clip, for scoring. On the device: id and WAV path.
  python3 -I - "$folder/clips.json" "$results/sets/$name.tsv" "$device_dir/sets/$name" "$out/$name.list" <<'EOF'
import json, sys
clips = json.load(open(sys.argv[1]))["clips"]
with open(sys.argv[2], "w") as score, open(sys.argv[4], "w") as lst:
    for c in clips:
        score.write(f"{c['id']}\t{c['seconds']}\t{c['reference']}\n")
        lst.write(f"{c['id']}\t{sys.argv[3]}/{c['file']}\n")
EOF
  adb shell "mkdir -p $device_dir/sets/$name"
  adb push -q --sync "$folder"/*.wav "$device_dir/sets/$name/" >/dev/null
  adb push -q "$out/$name.list" "$device_dir/sets/$name.list" >/dev/null
done

# The app's cores (Cores in VoiceEngine.kt): two cores (one with fewer than 6) left for the app's own threads, then of
# the rest the strongest k, at most 8, for the k with the most k x the capacity of the weakest of them; one thread on
# each. Ties go to the higher-numbered core.
caps=$(adb shell 'n=$(ls -d /sys/devices/system/cpu/cpu[0-9]* | wc -l); i=0; while [ $i -lt $n ]; do cat /sys/devices/system/cpu/cpu$i/cpu_capacity 2>/dev/null || echo 1024; i=$((i + 1)); done' | tr -d '\r')
read -r run_count run_mask < <(python3 -I - $caps <<'EOF'
import sys
caps = [int(c) for c in sys.argv[1:]]
limit = max(1, min(8, len(caps) - (2 if len(caps) >= 6 else 1)))
strongest = sorted(range(len(caps)), key=lambda i: (-caps[i], -i))[:limit]
k = max(range(1, len(strongest) + 1), key=lambda k: (k * caps[strongest[k - 1]], -k)) if strongest else 1
print(k, format(sum(1 << i for i in strongest[:k]), "x"))
EOF
)
threads=${VE_BENCH_THREADS:-$run_count}
cpus=${VE_BENCH_CPUS:-$run_mask}
configs=()
if [ -n "${VE_BENCH_CONFIGS:-}" ]; then
  IFS=';' read -ra configs <<<"$VE_BENCH_CONFIGS"
else
  for v in "${variants[@]}"; do configs+=("$v=$v $threads $cpus"); done
fi

prop() { adb shell getprop "$1" | tr -d '\r'; }
{
  echo "Commit: $(git -C "$here" rev-parse --short HEAD)$(git -C "$here" diff --quiet HEAD -- "$lab/.." || echo ' (with local changes)')"
  echo "Build: NDK $(basename "$ndk"), Release, -O3 by ggml, variants $(echo "$built" | tr ';' ' ')"
  echo "Device: $(prop ro.product.manufacturer) $(prop ro.product.model), $(prop ro.soc.manufacturer) $(prop ro.soc.model), Android $(prop ro.build.version.release), $(echo $caps | wc -w | tr -d ' ') CPUs (capacities: $(echo $caps))"
  echo "CPU features: $(adb shell grep -m1 Features /proc/cpuinfo | tr -d '\r' | cut -d: -f2)"
  echo "Runs: $passes passes, taking turns; ${cooldown} s rest before each run; args: ${VE_BENCH_ARGS:-none}"
  for c in "${configs[@]}"; do echo "Configuration ${c%%=*}: ${c#*=} (variant, threads, CPU mask, arguments)"; done
} >"$results/meta.txt"

# Runs on the device under nohup, so a dropped USB connection doesn't stop it; writes done when finished.
runner="$out/run-device.sh"
{
  echo "cd $device_dir"
  # Thermal status, battery temperature, the 1-minute load average and, where the phone lets the shell read it, the
  # share of the last 10 s some task waited for a CPU (PSI): other work on the phone (an app update's dexopt, say)
  # slows a run as much as heat does. Some kernels count tasks stuck in I/O sleep in the load, so PSI is the better
  # of the two.
  echo 'thermal() { echo "$(dumpsys thermalservice 2>/dev/null | grep -m1 "Thermal Status" | tr -d " ") battery$(dumpsys battery 2>/dev/null | grep -m1 temperature | tr -d " ") load:$(cut -d" " -f1 /proc/loadavg) $(sed -n "s/^some avg10=\([0-9.]*\).*/cpu-wait:\1%/p" /proc/pressure/cpu 2>/dev/null)"; }'
  echo "rm -f done progress.txt"
  for pass in $(seq 1 "$passes"); do
    for f in "${files[@]}"; do
      IFS='|' read -r id name lang <<<"$f"
      for s in "${sets[@]}"; do
        set_name=${s%%=*}
        for c in "${configs[@]}"; do
          label=${c%%=*}
          read -r v t m args <<<"${c#*=}"
          base="results/$label.$id.$set_name.p$pass"
          echo "sleep $cooldown"
          echo "echo \"\$(date +%T) $label $id $set_name p$pass \$(thermal)\" >> progress.txt"
          echo "echo \"# thermal\t\$(thermal)\" > $base.tsv"
          echo "bin/voiceengine-bench-$v models/$name $t $m sets/$set_name.list ${lang:+--lang $lang} ${args:-} ${VE_BENCH_ARGS:-} >> $base.tsv 2> $base.err; echo \"exit \$?\" >> $base.err"
        done
      done
    done
  done
  echo "touch done"
} >"$runner"
adb push -q "$runner" "$device_dir/run.sh" >/dev/null
n=$((passes * ${#files[@]} * ${#sets[@]} * ${#configs[@]}))
echo "== running $n runs on the device; progress: adb shell cat $device_dir/progress.txt"
adb shell "cd $device_dir && rm -f done && nohup sh run.sh > run.log 2>&1 &"
seen=0
until adb shell "test -f $device_dir/done" 2>/dev/null; do
  sleep 3
  adb wait-for-device
  lines=$(adb shell "cat $device_dir/progress.txt 2>/dev/null" | tr -d '\r' || true)
  count=$(printf '%s\n' "$lines" | grep -c . || true)
  if [ "$count" -gt "$seen" ]; then printf '%s\n' "$lines" | tail -n $((count - seen)); seen=$count; fi
done

adb pull "$device_dir/results/." "$results/" >/dev/null
adb pull "$device_dir/progress.txt" "$results/thermal.txt" >/dev/null
for e in "$results"/*.err; do
  grep -q "^exit 0$" "$e" || grep -q "^exit 10$" "$e" || echo "!! $(basename "$e" .err) failed: $(tail -2 "$e" | tr '\n' ' ')"
done
printf '%s\n' "${configs[@]}" | cut -d= -f1 >"$results/configs.txt"
python3 -I "$here/table.py" "$results" | tee "$results/table.md"
echo
echo "Results: $results"
