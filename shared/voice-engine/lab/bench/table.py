#!/usr/bin/env python3
"""Scores a run.sh results folder: one Markdown table per clip set, one row per CPU variant and model, with the
lab's word rules (../score.py). Wait is the decode's wall time scaled to 10 s of speech, per clip; the table gives the
median and 90th percentile over the clips. "Differs from <baseline>" compares each variant's text with the baseline
variant's (armv8) for the same model, which should be (nearly) zero.

  python3 table.py <results folder>
"""
import os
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


def p90(xs):
    xs = sorted(xs)
    return xs[min(len(xs) - 1, round(0.9 * (len(xs) - 1)))]


def main(folder):
    print(open(os.path.join(folder, "meta.txt"), encoding="utf-8").read().rstrip())
    runs = {}
    for name in sorted(os.listdir(folder)):
        if name.endswith(".tsv"):
            variant, model, cset = name[:-4].split(".", 2)
            runs[(cset, model, variant)] = os.path.join(folder, name)
    variants = [v.split("=")[0] for v in open(os.path.join(folder, "variants.txt")).read().split()]
    for cset in sorted({k[0] for k in runs}):
        clips = {}
        for line in open(os.path.join(folder, "sets", cset + ".tsv"), encoding="utf-8"):
            cid, seconds, reference = line.rstrip("\n").split("\t", 2)
            clips[cid] = (float(seconds), reference)
        print(f"\n### {cset} clips ({len(clips)}, {sum(s for s, _ in clips.values()):.0f} s)\n")
        print(f"| Model | Variant | Clips | Word errors | Wait per 10 s, median | p90 | Longest clip | CPU per 10 s | "
              f"Mel · encoder · decoder | Load | Peak RSS | Anon | PSS | Differs from {variants[0]} |")
        print("|---|---|---:|---:|---:|---:|---:|---:|---|---:|---:|---:|---:|---:|")
        for model in sorted({k[1] for k in runs if k[0] == cset}):
            base = None
            for variant in variants:
                path = runs.get((cset, model, variant))
                if not path:
                    continue
                meta, rows = read_tsv(path)
                if "skipped" in meta.get("variant", ""):
                    print(f"| {model} | {variant} | skipped: the CPU lacks its features |||||||||||")
                    continue
                if not rows:
                    print(f"| {model} | {variant} | failed (see {os.path.basename(path)[:-4]}.err) |||||||||||")
                    continue
                label = f"{variant} (forced)" if "forced" in meta.get("variant", "") else variant
                err = ref = 0
                per10, cpu10 = [], []
                mel = enc = dec = 0.0
                for r in rows:
                    seconds, reference = clips[r["id"]]
                    err += errors(reference, r["text"])
                    ref += len(words(reference))
                    per10.append(float(r["wall_ms"]) / 1000 / seconds * 10)
                    cpu10.append(float(r["cpu_ms"]) / 1000 / seconds * 10)
                    mel += float(r["mel_ms"]); enc += float(r["encode_ms"]); dec += float(r["decode_ms"])
                longest = max(rows, key=lambda r: clips[r["id"]][0])
                split = mel + enc + dec
                texts = {r["id"]: r["text"] for r in rows}
                if base is None:
                    base = texts
                    differs = ""
                else:
                    pairs = [(base[i], t) for i, t in texts.items() if i in base]
                    differs = f"{100 * sum(errors(a, b) for a, b in pairs) / max(1, sum(len(words(a)) for a, _ in pairs)):.1f}%"
                mb = lambda kb: f"{int(kb) / 1024:.0f} MB"
                print(f"| {model} | {label} | {len(rows)}/{len(clips)} | {100 * err / max(ref, 1):.1f}% | "
                      f"{statistics.median(per10):.2f} s | {p90(per10):.2f} s | {float(longest['wall_ms']) / 1000:.2f} s | "
                      f"{statistics.median(cpu10):.2f} s | "
                      f"{100 * mel / split:.0f}% · {100 * enc / split:.0f}% · {100 * dec / split:.0f}% | "
                      f"{float(rows[0]['load_ms']) / 1000:.2f} s | {mb(max(int(r['peak_rss_kb']) for r in rows))} | "
                      f"{mb(max(int(r['rss_anon_kb']) for r in rows))} | {mb(max(int(r['pss_kb']) for r in rows))} | {differs} |")


if __name__ == "__main__":
    main(sys.argv[1])
