#!/usr/bin/env bash
# Offline checks of the animation variants (no Minecraft needed): javac on the pure-maths classes (+ tiny Mth/Vec3 stubs), then VariantCheck.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$HERE/../.."
OUT="${1:-$HERE/out}"
SRC="$ROOT/src/main/java/com/wemmbudweller"
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" $(find "$ROOT/tools/berserk_preview/stubs" -name '*.java') $SRC/entity/ability/{DwellerMotion,DwellerRig,CrouchPose,FlailPose,AttackType,AttackExtras,SpearPose,SpearMove,Weapon,BerserkPose,BerserkFace,BerserkHold,RodPose}.java \
  $SRC/entity/berserk/{BerserkState,BerserkScream,BerserkMove,BerserkTracker}.java $SRC/entity/anim/{AnimVariant,VariantSelector,VariantPose}.java "$HERE/VariantCheck.java"
java -cp "$OUT/classes" VariantCheck
