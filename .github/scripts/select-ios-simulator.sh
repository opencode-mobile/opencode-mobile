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
# The new device copies the type of the first available iPhone on that runtime,
# or takes the newest iPhone type the runtime supports when no iPhone is left.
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


def iphone_type(runtime, iphones):
    # Copy an existing iPhone when there is one. Otherwise take the first iPhone
    # type the runtime supports (simctl lists the newest first): cleanup on the
    # runner can delete every stock "iPhone …" simulator, leaving only the
    # devices CI and agents named themselves.
    if iphones and iphones[0].get("deviceTypeIdentifier"):
        return iphones[0]["deviceTypeIdentifier"]
    for device_type in runtime.get("supportedDeviceTypes", []):
        if device_type.get("productFamily") == "iPhone":
            return device_type["identifier"]
    return None


name = os.environ.get("DEVICE_NAME", "")
devices = simctl_json("devices", "available")["devices"]
ios_runtimes = sorted(
    (
        runtime
        for runtime in simctl_json("runtimes", "available")["runtimes"]
        if runtime.get("isAvailable") and ".iOS-" in runtime["identifier"]
    ),
    key=lambda runtime: runtime_version(runtime["identifier"]),
    reverse=True,
)

for runtime in ios_runtimes:
    runtime_id = runtime["identifier"]
    available = [d for d in devices.get(runtime_id, []) if d.get("isAvailable")]
    iphones = [d for d in available if "iPhone" in d["name"]]
    if not name:
        if iphones:
            print(iphones[0]["udid"])
            sys.exit(0)
        continue
    for device in available:
        if device["name"] == name:
            print(device["udid"])
            sys.exit(0)
    device_type = iphone_type(runtime, iphones)
    if not device_type:
        continue
    udid = subprocess.check_output(["xcrun", "simctl", "create", name, device_type, runtime_id], text=True).strip()
    print(f"Created simulator {name!r} ({device_type}, {runtime_id})", file=sys.stderr)
    print(udid)
    sys.exit(0)

sys.exit("No available iPhone simulator found")
PY
)"

echo "Simulator: ${device_name:-first available iPhone} (${device_id})"
echo "destination=platform=iOS Simulator,id=${device_id}" >> "${GITHUB_OUTPUT}"
echo "udid=${device_id}" >> "${GITHUB_OUTPUT}"
