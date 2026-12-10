#!/usr/bin/env bash
# Renders every facial expression of the Dweller offline (no Minecraft needed).
# FaceMotion and FaceGeometry are pure Java, so plain javac compiles them; raster.py paints the same rectangle list the game draws.
# Usage: tools/face_preview/run.sh [output dir]      needs: JDK 17, python3 with pillow + numpy
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$HERE/../.."
OUT="${1:-$HERE/out}"
mkdir -p "$OUT/classes"
FACE="$ROOT/src/main/java/com/wemmbudweller/client/face"
javac -d "$OUT/classes" "$FACE/FaceMotion.java" "$FACE/FaceGeometry.java" "$HERE/FaceDump.java"
java -cp "$OUT/classes" FaceDump "$OUT/frames.txt"
python3 "$HERE/raster.py" "$OUT/frames.txt" "$OUT/faces.png" "" 6
echo "contact sheet: $OUT/faces.png"
