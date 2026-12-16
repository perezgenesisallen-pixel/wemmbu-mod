# Wemmbu Dweller audio library (from the 10:35 sound-effect video)

Nothing here touches the mod: no existing sound file, sounds.json entry or code was changed.
Original video is untouched. Raw clips are kept as extracted.

Folders
- raw_events/      302 mono OGG clips cut from the video audio (original sound, only 2 ms/10 ms edge fades)
- library/<category>/  48 layered/processed mono OGG Vorbis sounds (44.1 kHz) ready for Minecraft
- events_catalog.csv   every raw event: timestamp, duration, peak, centroid, class, suggested mod use
- library_catalog.csv  every library sound: duration, levels, loop/one-shot, exact recipe (which events were layered)
- tools/               the scripts used (re-runnable)

How classification was done: the on-screen labels in the video (e.g. WARP, CHARGEMENT, SCREAM, CREAKS,
LASER BURST, ORB IMPACT, TENTACLES ATTACH, CANNON IMPACT) were read from frames; each sound was then measured
(duration, peak, spectral centroid, bass share, tonality, attack). The class names in the CSV come from those
measurements. The audio was never listened to, so check by ear.

Labels read from the video (section starts, seconds): 5 BLAST (LOW PITCHED) | 11 SCREAMING 2 | 17 CRASH (DEBRIS) |
31 RELEASE TVS | 34 WARP | 38 WARP 3 | 42 CHARGE BLASTERS | 46 CHARGEMENT | 55 BEAK BLASTER | 108 SCREWED | 117 SCREAM |
126 EQUIP SHADES | 128 PLASMA BARRAGE | 135 WARP | 139 HEAD SHOT (DEATH) | 143 AMBIENCE | 150 WARP | 156 LASER BARRAGE |
164 CHARGEMENT | 169 WARP 2 | 176 RELEASE CORE HIJACKER | 179 SHOOTING 2 | 189 SHIELD | 193 TELEPORT | 266 DRUM BREAKING BLARE |
274 INFECTING | 283 FLY | 287 SHOOT | 291 LAUGH | 293 PREPARE DASH | 298 PREPARE DASH 2 | 300 SCREAM | 305 SHOOT 2 |
307 SHOOT 3 | 314 WARP | 323 WARP 2 | 327 GO ENTRANCE | 332 WARP 3 | 383 WARP | 387 TOSS ORB | 390 ENABLE CLAWS |
393 LASER BURST | 399 RELEASE TENTACLES | 402 TENTACLES ATTACH | 407 TENTACLES BACK / ABSORB ENERGY | 411 CLAW OVERCHARGEMENT |
422 DUAL LASER BURST | 425 DUAL CLAW PUNCH | 431 CRASH | 437 SPEED BLITZ | 446 TEAR OFF | 449 GOOFY AHH SCREAM |
458 CATCH ORB | 464 ORB IMPACT | 466 TOSS ORB | 476-487 WARP 1/3/4 | 492-495 CREAKS | 500-515 (…)UNCHES (punches) |
520+ CHARGEMENT, BLASTER SHOT, JET FLY BY, SPARKS | 565 WARP | 602 BLASTER SHOT | 607 LEAP | 615 G.O.O.L | 619-628 LAND / LAUGH / LAND 2.
Some labels scroll off-frame, so this list is partial.
