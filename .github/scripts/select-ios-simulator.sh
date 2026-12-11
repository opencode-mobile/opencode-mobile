#!/usr/bin/env bash
# Pick the iPhone simulator a CI job tests on and write its destination and
# udid to $GITHUB_OUTPUT.
#
# Usage: select-ios-simulator.sh [device-name]
#
# With a name, the job gets its own simulator: the device with that name on the
# newest iOS runtime, created there when missing. The macOS runner is a shared
# machine, and the first iPhone on the newest runtime is the device people and
# local tooling use too; a test run on a simulator that something else holds
# (or left with a stuck app) can wait tens of minutes before the first test.
# The new device copies the type of the first available iPhone on that runtime.
#
# Without a name, use the first available iPhone on the newest iOS runtime.
set -euo pipefail

device_name="${1:-}"

device_id="$(
  DEVICE_NAME="${device_name}" python3 - <<'PY'
import json
import os
import re
import subprocess
import sys


def simctl_json(*args):
    return json.loads(subprocess.check_output(["xcrun", "simctl", "list", *args, "-j"]))


def runtime_version(identifier):
    # com.apple.CoreSimulator.SimRuntime.iOS-27-2 -> (27, 2)
    return tuple(int(part) for part in re.findall(r"\d+", identifier.rsplit(".", 1)[-1]))


name = os.environ.get("DEVICE_NAME", "")
devices = simctl_json("devices", "available")["devices"]
ios_runtimes = sorted(
    (runtime for runtime in devices if ".iOS-" in runtime),
    key=runtime_version,
    reverse=True,
)

for runtime in ios_runtimes:
    iphones = [d for d in devices[runtime] if d.get("isAvailable") and "iPhone" in d["name"]]
    if not iphones:
        continue
    if not name:
        print(iphones[0]["udid"])
        sys.exit(0)
    for device in devices[runtime]:
        if device.get("isAvailable") and device["name"] == name:
            print(device["udid"])
            sys.exit(0)
    device_type = iphones[0].get("deviceTypeIdentifier")
    if not device_type:
        sys.exit(f"Cannot read the device type of {iphones[0]['name']} on {runtime}")
    udid = subprocess.check_output(["xcrun", "simctl", "create", name, device_type, runtime], text=True).strip()
    print(f"Created simulator {name!r} ({device_type}, {runtime})", file=sys.stderr)
    print(udid)
    sys.exit(0)

sys.exit("No available iPhone simulator found")
PY
)"

echo "Simulator: ${device_name:-first available iPhone} (${device_id})"
echo "destination=platform=iOS Simulator,id=${device_id}" >> "${GITHUB_OUTPUT}"
echo "udid=${device_id}" >> "${GITHUB_OUTPUT}"
