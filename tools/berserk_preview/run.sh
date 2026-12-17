#!/usr/bin/env bash
# Renders every Berserker pose offline (no Minecraft needed): javac on the pure-maths classes (+ tiny Mth/Vec3 stubs), then a stick-figure contact sheet.
# Usage: tools/berserk_preview/run.sh [output dir] [headShake 0|1]      needs: JDK 17, python3 with pillow
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$HERE/../.."
OUT="${1:-$HERE/out}"
SHAKE="${2:-0}"
SRC="$ROOT/src/main/java/com/wemmbudweller"
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" $(find "$HERE/stubs" -name '*.java') $SRC/entity/ability/{DwellerMotion,DwellerRig,CrouchPose,FlailPose,AttackType,AttackExtras,SpearPose,SpearMove,Weapon,BerserkPose,BerserkFace,BerserkHold,RodPose}.java \
  $SRC/entity/berserk/{BerserkState,BerserkScream,BerserkMove,BerserkTracker}.java $SRC/entity/anim/{AnimVariant,VariantSelector,VariantPose}.java "$HERE/BerserkDump.java"
java -cp "$OUT/classes" BerserkDump "$SHAKE" > "$OUT/dump.txt"
python3 "$HERE/sheet.py" "$OUT/dump.txt" "$OUT/poses.png"
