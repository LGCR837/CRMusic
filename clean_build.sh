#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

echo "[0/3] Cleaning bin/ gen/ ..."
rm -rf bin gen
echo "      cleaned"
echo

echo "[1/3] Building..."
./build.sh

echo
echo "BUILD SUCCESSFUL"
