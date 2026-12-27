#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac --release 17 -d "$tmp" app/src/main/java/company/sala/ring/{WavWriter,ClipMath,PcmProcessor,JobControl,PermissionFlow,WavEffects,ClipSuggestions}.java tests/{WavTest,PcmTest,PermissionFlowTest,AudioToolsTest}.java
java -cp "$tmp" company.sala.ring.PcmTest
java -cp "$tmp" company.sala.ring.PermissionFlowTest
java -cp "$tmp" company.sala.ring.AudioToolsTest
