#!/usr/bin/env python3
"""Scores a run.sh results folder: one Markdown table per model and clip set, one row per configuration, with the
lab's word rules (../score.py). Wait is the decode's wall time scaled to 10 s of speech. For each pass over the clips
it takes the median over the clips; the table gives the best and the median of those passes, the thermal status and
CPU contention before each pass, and the mel, encoder and decoder split of the best pass. Contention is the share of
time a task waited for a CPU, in %, where the phone shows it, else the 1-minute load average, which counts the bench's
own threads too: well above the threads used means other work competed. Word errors are the first pass's ("passes
differ" if another pass wrote different text). "Differs from <first>" compares each configuration's text with the
first configuration's, which should be (nearly) zero.

  python3 table.py <results folder>
"""
import collections
import os
import re
import statistics
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
from score import errors, words  # noqa: E402


def read_tsv(path):
    meta, rows, header = {}, [], None
    for line in open(path, encoding="utf-8"):
        line = line.rstrip("\n")
        if line.startswith("# "):
            k, _, v = line[2:].partition("\t")
            meta[k] = v
        elif header is None and line.startswith("id\t"):
            header = line.split("\t")
        elif header and line:
            rows.append(dict(zip(header, line.split("\t", len(header) - 1))))
    return meta, rows


def rate(errs, ref):
    return f"{100 * errs / max(ref, 1):.1f}%"


def main(folder):
    print(open(os.path.join(folder, "meta.txt"), encoding="utf-8").read().rstrip())
    configs = open(os.path.join(folder, "configs.txt")).read().split()
    runs = collections.defaultdict(dict)  # (model, set) -> config -> pass -> path
    for name in sorted(os.listdir(folder)):
        m = re.fullmatch(r"([A-Za-z0-9_-]+)\.(.+)\.([^.]+)\.p(\d+)\.tsv", name)
        if m:
            runs[(m[2], m[3])].setdefault(m[1], {})[int(m[4])] = os.path.join(folder, name)
    for (model, cset), by_config in sorted(runs.items()):
        clips = {}
        for line in open(os.path.join(folder, "sets", cset + ".tsv"), encoding="utf-8"):
            cid, seconds, reference = line.rstrip("\n").split("\t", 2)
            clips[cid] = (float(seconds), reference)
        print(f"\n### {model} · {cset} clips ({len(clips)}, {sum(s for s, _ in clips.values()):.0f} s)\n")
        print(f"| Configuration | Passes | Word errors | Wait per 10 s, best | Median pass | p90, best pass | "
              f"Mel · encoder · decoder | Load | Peak RSS | PSS | Thermal (contention) per pass | Differs from {configs[0]} |")
        print("|---|---:|---:|---:|---:|---:|---|---:|---:|---:|---|---:|")
        base = None
        for config in configs:
            passes = by_config.get(config)
            if not passes:
                continue
            results = []
            for n in sorted(passes):
                meta, rows = read_tsv(passes[n])
                thermal = re.search(r"ThermalStatus:(\d+)", meta.get("thermal", ""))
                # CPU wait (PSI) where the phone shows it, else the load average.
                busy = re.search(r"cpu-wait:([\d.]+%)", meta.get("thermal", "")) or re.search(
                    r"load:([\d.]+)", meta.get("thermal", ""))
                results.append((n, meta, rows, (thermal[1] if thermal else "?") + (f" ({busy[1]})" if busy else "")))
            if any("skipped" in meta.get("variant", "") for _, meta, _, _ in results):
                print(f"| {config} | skipped: the CPU lacks its features |||||||||||")
                continue
            done = [(n, meta, rows, t) for n, meta, rows, t in results if len(rows) == len(clips)]
            if not done:
                print(f"| {config} | failed (see {config}.{model}.{cset}.p*.err) |||||||||||")
                continue
            per_pass = []
            for n, meta, rows, t in done:
                per10 = sorted(float(r["wall_ms"]) / 1000 / clips[r["id"]][0] * 10 for r in rows)
                per_pass.append((statistics.median(per10), per10, rows))
            best = min(per_pass, key=lambda p: p[0])
            first = {r["id"]: r["text"] for r in done[0][2]}
            err = sum(errors(clips[i][1], t) for i, t in first.items())
            ref = sum(len(words(clips[i][1])) for i in first)
            same = all({r["id"]: r["text"] for r in rows} == first for _, _, rows, _ in done)
            rows = best[2]
            mel = sum(float(r["mel_ms"]) for r in rows)
            enc = sum(float(r["encode_ms"]) for r in rows)
            dec = sum(float(r["decode_ms"]) for r in rows)
            split = max(mel + enc + dec, 1e-9)
            p90 = best[1][min(len(best[1]) - 1, round(0.9 * (len(best[1]) - 1)))]
            if base is None:
                base, differs = first, ""
            else:
                pairs = [(base[i], t) for i, t in first.items() if i in base]
                differs = rate(sum(errors(a, b) for a, b in pairs), sum(len(words(a)) for a, _ in pairs))
            load = statistics.median(float(rows[0]["load_ms"]) for _, _, rows, _ in done)
            mb = lambda key: f"{max(int(r[key]) for _, _, rows, _ in done for r in rows) / 1024:.0f} MB"
            print(f"| {config} | {len(done)}/{len(results)} | {rate(err, ref)}{'' if same else ' (passes differ)'} | "
                  f"{best[0]:.2f} s | {statistics.median(p[0] for p in per_pass):.2f} s | {p90:.2f} s | "
                  f"{100 * mel / split:.0f}% · {100 * enc / split:.0f}% · {100 * dec / split:.0f}% | "
                  f"{load / 1000:.2f} s | {mb('peak_rss_kb')} | {mb('pss_kb')} | "
                  f"{', '.join(t for _, _, _, t in results)} | {differs} |")


if __name__ == "__main__":
    main(sys.argv[1])
