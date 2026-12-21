#!/usr/bin/env python3
"""Check a release AAB against Play's DEX code optimization bar.

Play Console reads R8's shrinking, optimization, and obfuscation statistics
from BUNDLE-METADATA/com.android.tools/r8.json and requires each to reach 25%
for apps with at least 10 MB of uncompressed DEX. A score is the share of
classes, fields, and methods R8 may process, so it is 100 minus the matching
no*Percentage stat.

Prints the uncompressed DEX size and the three scores, adds them to the job
summary when GITHUB_STEP_SUMMARY is set, and fails when r8.json is missing or
any score is under 25%, whatever the DEX size, so a broad keep rule is caught
before Play flags the release.

Usage: verify-android-aab-r8.py <aab>
"""

import json
import os
import sys
import zipfile

R8_METADATA = "BUNDLE-METADATA/com.android.tools/r8.json"
MINIMUM_SCORE = 25.0
SCORES = (
    ("Shrinking", "noShrinkingPercentage"),
    ("Optimization", "noOptimizationPercentage"),
    ("Obfuscation", "noObfuscationPercentage"),
)


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print(f"Usage: {argv[0]} <aab>", file=sys.stderr)
        return 2
    aab_path = argv[1]
    if not os.path.isfile(aab_path):
        print(f"Release AAB not found: {aab_path}", file=sys.stderr)
        return 1

    with zipfile.ZipFile(aab_path) as aab:
        names = aab.namelist()
        if R8_METADATA not in names:
            print(f"AAB is missing {R8_METADATA}; Play cannot read R8 scores.", file=sys.stderr)
            return 1
        stats = json.loads(aab.read(R8_METADATA)).get("stats", {})
        dex_bytes = sum(aab.getinfo(name).file_size for name in names if name.endswith(".dex"))

    rows = []
    failures = []
    for label, key in SCORES:
        value = stats.get(key)
        if not isinstance(value, (int, float)):
            print(f"r8.json has no numeric stats.{key}.", file=sys.stderr)
            return 1
        score = 100.0 - value
        rows.append((label, score))
        if score < MINIMUM_SCORE:
            failures.append(label)

    lines = [f"- Uncompressed DEX: {dex_bytes / 1_000_000:.2f} MB"]
    lines += [f"- {label}: {score:.2f}%" for label, score in rows]
    print("R8 DEX code optimization (Play requires at least 25% each):")
    print("\n".join(lines))

    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write("## R8 DEX code optimization\n\n")
            summary.write("\n".join(lines) + "\n\n")

    if failures:
        print(
            f"Under {MINIMUM_SCORE:.0f}%: {', '.join(failures)}. "
            "Narrow the keep rules that block R8 before shipping.",
            file=sys.stderr,
        )
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
