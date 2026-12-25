#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/../.."
k=embedded-keyboard/src/main/java/ru/govorun/keyboard/suggestions
out=$(mktemp --suffix=.jar)
trap 'rm -f "$out"' EXIT
mapfile -t files < <(for f in "$k"/*.kt; do if ! grep -qE '^import (android|ru.govorun)' "$f"; then case "$f" in *KeyboardDictionaryWord*|*PersonalSpellings*) ;; *) echo "$f";; esac; fi; done)
"${KOTLINC:-kotlinc}" "${files[@]}" tests/stage15/Stage15Test.kt -include-runtime -d "$out"
java -Xmx1g -jar "$out" embedded-keyboard/src/main/assets/keyboard
