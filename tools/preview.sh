#!/bin/bash
# Draws the screens without a device: tools/preview.sh <folder for the pictures> ["Names of some of them"]
# (the previews are in app/src/debug/.../ui/Previews.kt; needs the Android CLI, `android`)
set -e
cd "$(dirname "$0")/.."
out="${1:?where to put the pictures}"; mkdir -p "$out"
P=com.jeiel85.omok.ui.PreviewsKt
android preview render --output "$(cygpath -w "$out" 2>/dev/null || echo "$out")" \
  $(for name in ${2:-First Middle Won Lost Paused Anew Rules Wide Small Mark Menu MenuGoing MenuWide MenuSmall MenuLarge Choose HowTo Setting SettingSale Credit}; do echo "--fqn $P.$name"; done) :app
