#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PLATFORM="${1:-}"
VERSION_FILE="${ROOT}/VERSION"

# Android and iOS share the repo VERSION file. The `ios` argument is accepted
# for callers that name their platform.
case "$PLATFORM" in
  "" | ios) ;;
  *)
    echo "Unknown platform: ${PLATFORM} (expected: ios, or no argument)." >&2
    exit 1
    ;;
esac

if [[ ! -f "$VERSION_FILE" ]]; then
  echo "Version file is missing at ${VERSION_FILE}." >&2
  exit 1
fi

VERSION="$(tr -d '[:space:]' < "$VERSION_FILE")"
# App Store marketing versions must be 1–3 period-separated integers.
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "${VERSION_FILE} must be MAJOR.MINOR.PATCH with integers only (got: ${VERSION})." >&2
  exit 1
fi

printf '%s\n' "$VERSION"
