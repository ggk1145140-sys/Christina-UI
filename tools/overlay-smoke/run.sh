#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
src="$root/app/src/main/java/studio/guoug/christina/overlay"
classes="$(mktemp -d)"
trap 'rm -rf "$classes"' EXIT
javac="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
"$javac" -d "$classes" "$src/SpringAxis.java" "$src/LrcLyrics.java" "$here/SpringSmoke.java" "$here/LrcSmoke.java"
"$java" -cp "$classes" studio.guoug.christina.overlay.SpringSmoke
"$java" -cp "$classes" studio.guoug.christina.overlay.LrcSmoke
