#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
k=embedded-keyboard/src/main/java/ru/govorun/keyboard
compiler=${KOTLINC:-kotlinc}
target=$(mktemp --suffix=.jar)
trap 'rm -f "$target"' EXIT
"$compiler" "$k/editor/RussianAbbreviations.kt" "$k/suggestions/NeuralPauseState.kt" "$k/suggestions/NeuralIdleState.kt" "$k/suggestions/ManualYoChoice.kt" "$k/suggestions/RupTable.kt" "$k/suggestions/WordBoundaryLexicon.kt" "$k/ui/KeyboardStrokeIntent.kt" fairy/src/main/java/ru/nanospora/fairykeyboard/LapkiMicPolicy.kt tests/stage14/TraceStub.kt tests/stage14/LexiconStub.kt tests/stage14/Stage14Test.kt -include-runtime -d "$target"
java -jar "$target"
