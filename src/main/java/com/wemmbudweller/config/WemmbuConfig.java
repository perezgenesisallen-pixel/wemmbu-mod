package com.wemmbudweller.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Server/common configuration (config/wemmbu_dweller-common.toml). */
public final class WemmbuConfig {
    public static final ForgeConfigSpec SPEC;

    // Spawning
    public static final ForgeConfigSpec.BooleanValue NATURAL_SPAWNING;
    public static final ForgeConfigSpec.DoubleValue SPAWN_CHANCE_DAY, SPAWN_CHANCE_NIGHT;
    public static final ForgeConfigSpec.IntValue SPAWN_INTERVAL_TICKS;
    public static final ForgeConfigSpec.BooleanValue TARGET_CREATIVE_PLAYERS;

    // Stats
    public static final ForgeConfigSpec.DoubleValue MAX_HEALTH;
    public static final ForgeConfigSpec.DoubleValue MOVE_SPEED;
    public static final ForgeConfigSpec.DoubleValue FLAIL_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue FLAIL_REACH;
    public static final ForgeConfigSpec.DoubleValue FLAIL_KNOCKBACK;
    public static final ForgeConfigSpec.IntValue FLAIL_COOLDOWN, BLOCK_BREAK_COOLDOWN;

    // Attacks
    public static final ForgeConfigSpec.IntValue WEIGHT_FORWARD, WEIGHT_OVERHEAD, WEIGHT_HORIZONTAL, WEIGHT_COMBO;
    public static final ForgeConfigSpec.BooleanValue RUNNING_ATTACK_ENABLED;
    public static final ForgeConfigSpec.DoubleValue RUNNING_MIN_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue RUNNING_MAX_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue AMBUSH_ENABLED;
    public static final ForgeConfigSpec.DoubleValue AMBUSH_CHANCE;

    // Special abilities
    public static final ForgeConfigSpec.IntValue ABILITY_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue INVISIBLE_ENABLED, BLOCK_BREAKING_ENABLED,
            ORBITAL_ENABLED, ORBITAL_BLOCK_DAMAGE, BOMBER_ENABLED, BOMBER_BLOCK_DAMAGE, LEAP_ENABLED, ESP_ENABLED,
            DOPPELGANGER_ENABLED, TIMEWARP_ENABLED, EGG_BAIT_ENABLED;
    public static final ForgeConfigSpec.DoubleValue BLOCK_BREAK_HARDNESS, DOPPELGANGER_CHANCE;
    public static final ForgeConfigSpec.IntValue TIMEWARP_SECONDS, EGG_BAIT_TICKS;

    // Stalking
    public static final ForgeConfigSpec.IntValue TRACK_RANGE;
    public static final ForgeConfigSpec.IntValue STALK_MIN_DISTANCE;
    public static final ForgeConfigSpec.IntValue STALK_MAX_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue PROVOKE_DISTANCE;
    public static final ForgeConfigSpec.IntValue LOOK_VANISH_TICKS;
    public static final ForgeConfigSpec.DoubleValue LOOK_VANISH_CHANCE;
    public static final ForgeConfigSpec.IntValue PERIPHERAL_MIN_INTERVAL;
    public static final ForgeConfigSpec.IntValue PERIPHERAL_MAX_INTERVAL;
    public static final ForgeConfigSpec.IntValue NO_TARGET_DESPAWN_TICKS;

    // Hunt
    public static final ForgeConfigSpec.BooleanValue HUNT_ON_HURT;
    public static final ForgeConfigSpec.IntValue AUTO_HUNT_AFTER_TICKS;
    public static final ForgeConfigSpec.IntValue HUNT_DURATION_TICKS;
    public static final ForgeConfigSpec.IntValue HUNT_COOLDOWN_TICKS;
    public static final ForgeConfigSpec.DoubleValue HUNT_SPEED_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue HUNT_BLINK_CHANCE;

    // Teleport
    public static final ForgeConfigSpec.BooleanValue TELEPORT_ENABLED;
    public static final ForgeConfigSpec.IntValue TELEPORT_COOLDOWN;

    // False Wemmbu
    public static final ForgeConfigSpec.BooleanValue FALSE_WEMMBU_ENABLED;
    public static final ForgeConfigSpec.IntValue FALSE_WEMMBU_MIN_INTERVAL;
    public static final ForgeConfigSpec.IntValue FALSE_WEMMBU_MAX_INTERVAL;
    public static final ForgeConfigSpec.DoubleValue FALSE_WEMMBU_VANISH_DISTANCE;

    // Reality distortion
    public static final ForgeConfigSpec.IntValue DISTORTION_RADIUS;
    public static final ForgeConfigSpec.BooleanValue HALLUCINATION_SOUNDS;
    public static final ForgeConfigSpec.BooleanValue SPEARS_ENABLED;
    public static final ForgeConfigSpec.DoubleValue SPEAR_CHANCE_DIAMOND, SPEAR_CHANCE_NETHERITE, SPEAR_DAMAGE_DIAMOND, SPEAR_DAMAGE_NETHERITE, SPEAR_REACH, NETHERITE_HUNT_SPEED;
    public static final ForgeConfigSpec.IntValue SPEAR_ROLL_COOLDOWN, SPEAR_USES_MIN, SPEAR_USES_MAX, SPEAR_ATTACK_COOLDOWN, NETHERITE_HUNT_TICKS, SPEAR_RECALL_DELAY;
    public static final ForgeConfigSpec.DoubleValue SPEAR_COOLDOWN_SCALE;
    public static final ForgeConfigSpec.BooleanValue DARKNESS_AURA;
    public static final ForgeConfigSpec.BooleanValue AURA_PARTICLES;

    // Sound library layers (sounds mixed from the sound-effect video, played on top of the original sounds)
    public static final ForgeConfigSpec.BooleanValue LIBRARY_SOUNDS, LIBRARY_LOOPS;
    public static final ForgeConfigSpec.DoubleValue LIBRARY_VOLUME;
    public static final ForgeConfigSpec.BooleanValue ANIM_VARIANTS;
    public static final ForgeConfigSpec.IntValue VARIANT_ATTACK_CHANCE;
    public static final ForgeConfigSpec.BooleanValue BLITZ_ENABLED, BLITZ_BREAK_BLOCKS;
    public static final ForgeConfigSpec.DoubleValue BLITZ_DAMAGE, BLITZ_MIN_RANGE, BLITZ_MAX_RANGE, BLITZ_MAX_HARDNESS;
    public static final ForgeConfigSpec.IntValue BLITZ_CHANCE, BLITZ_COOLDOWN;
    public static final ForgeConfigSpec.BooleanValue ROD_ENABLED, ROD_PRIORITISE_ESCAPING;
    public static final ForgeConfigSpec.DoubleValue ROD_DETECTION_RANGE, ROD_CAST_RANGE, ROD_ACCURACY, ROD_PULL_SPEED, ROD_HOOK_DAMAGE;
    public static final ForgeConfigSpec.IntValue ROD_MAX_PULL_TICKS, ROD_COOLDOWN, ROD_CHANCE, ROD_PLAYER_COOLDOWN;

    public static final ForgeConfigSpec.BooleanValue GRUDGE_ENABLED;
    public static final ForgeConfigSpec.DoubleValue GRUDGE_RADIUS, GRUDGE_GIVE_UP_DISTANCE;
    public static final ForgeConfigSpec.IntValue GRUDGE_PROXIMITY_CHANCE, GRUDGE_RETALIATION_CHANCE, GRUDGE_REROLL_TICKS, GRUDGE_MAX_TICKS, GRUDGE_COOLDOWN, GRUDGE_MAX_PER_MOB, GRUDGE_LOCKOUT_TICKS;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> GRUDGE_IGNORED;

    // Berserker Fury Mode
    public static final ForgeConfigSpec.BooleanValue BERSERK_ENABLED, BERSERK_ONCE_PER_ENCOUNTER, BERSERK_BLOCK_BREAKING;
    public static final ForgeConfigSpec.BooleanValue BERSERK_GRAB, BERSERK_GROUND_POUND, BERSERK_LUNGE, BERSERK_FERAL, BERSERK_STARE, BERSERK_ROAR, BERSERK_HEAD_TRACK;
    public static final ForgeConfigSpec.DoubleValue BERSERK_HEALTH_FRACTION, BERSERK_CHANCE, BERSERK_RED_EYES_CHANCE, BERSERK_HEAD_SHAKE_CHANCE;
    public static final ForgeConfigSpec.DoubleValue BERSERK_HEAVY_DAMAGE, BERSERK_CRIT_MIN_DAMAGE;
    public static final ForgeConfigSpec.IntValue BERSERK_HITS_MIN, BERSERK_HITS_MAX, BERSERK_WINDOW_TICKS, BERSERK_GRACE_TICKS, BERSERK_MAX_TICKS;
    public static final ForgeConfigSpec.DoubleValue BERSERK_SPEED, BERSERK_FERAL_SPEED, BERSERK_DAMAGE, BERSERK_POUND_RADIUS, BERSERK_KNOCKBACK, BERSERK_REACH_BONUS;
    public static final ForgeConfigSpec.BooleanValue BERSERK_CHASE_SCREAM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Spawning").push("spawning");
        NATURAL_SPAWNING = b.comment("Allow natural spawning (a timed roll per player, see below).")
                .define("naturalSpawning", true);
        SPAWN_INTERVAL_TICKS = b.comment("Ticks between spawn rolls for each player (1200 = 1 minute).")
                .defineInRange("spawnIntervalTicks", 1200, 100, 1_000_000);
        SPAWN_CHANCE_DAY = b.comment("Chance (0-1) per roll to spawn one Dweller near a player during the day.")
                .defineInRange("spawnChanceDay", 0.10D, 0.0D, 1.0D);
        SPAWN_CHANCE_NIGHT = b.comment("Chance (0-1) per roll to spawn one Dweller near a player at night.")
                .defineInRange("spawnChanceNight", 0.25D, 0.0D, 1.0D);
        TARGET_CREATIVE_PLAYERS = b.comment("If true, creative-mode players are also stalked (handy for testing).")
                .define("targetCreativePlayers", false);
        b.pop();

        b.comment("Diamond and Netherite spears").push("spears");
        SPEARS_ENABLED = b.comment("Allow him to switch from the flail to a spear after a completed attack or ability.").define("spearsEnabled", true);
        SPEAR_CHANCE_DIAMOND = b.comment("One roll after each completed attack/ability: this chance = Diamond Spear.")
                .defineInRange("diamondSpearChance", 0.10D, 0.0D, 1.0D);
        SPEAR_CHANCE_NETHERITE = b.comment("Same roll: this chance = Netherite Spear (the rest = no spear). Both together must stay at or below 1.")
                .defineInRange("netheriteSpearChance", 0.15D, 0.0D, 1.0D);
        SPEAR_ROLL_COOLDOWN = b.comment("Minimum ticks after a spear is put away before the next weapon roll (stops constant switching).")
                .defineInRange("spearRollCooldownTicks", 300, 0, 100_000);
        SPEAR_USES_MIN = b.comment("A spear stays in his hand for this many to ...").defineInRange("spearUsesMin", 3, 1, 50);
        SPEAR_USES_MAX = b.comment("... this many completed spear attacks, then he goes back to the flail.").defineInRange("spearUsesMax", 5, 1, 50);
        SPEAR_ATTACK_COOLDOWN = b.comment("Ticks between spear moves.").defineInRange("spearAttackCooldownTicks", 28, 0, 1000);
        SPEAR_COOLDOWN_SCALE = b.comment("Multiplier on every spear move's own cooldown (1.0 = default, 2.0 = half as often).")
                .defineInRange("spearCooldownScale", 1.0D, 0.1D, 10.0D);
        SPEAR_DAMAGE_DIAMOND = b.comment("Damage of a diamond spear hit as a multiple of flailDamage.").defineInRange("diamondSpearDamage", 1.0D, 0.0D, 10.0D);
        SPEAR_DAMAGE_NETHERITE = b.comment("Damage of a netherite spear hit as a multiple of flailDamage.").defineInRange("netheriteSpearDamage", 1.3D, 0.0D, 10.0D);
        SPEAR_REACH = b.comment("Blocks in front of him that a spear thrust reaches.").defineInRange("spearReach", 5.5D, 2.0D, 12.0D);
        SPEAR_RECALL_DELAY = b.comment("Ticks a thrown spear lies where it landed before he recalls it.").defineInRange("spearRecallDelayTicks", 30, 0, 600);
        NETHERITE_HUNT_TICKS = b.comment("Netherite Hunt: how long the enhanced hunting state lasts after the Netherite Spear appears.")
                .defineInRange("netheriteHuntTicks", 600, 0, 100_000);
        NETHERITE_HUNT_SPEED = b.comment("Movement speed multiplier during the Netherite Hunt.").defineInRange("netheriteHuntSpeed", 1.2D, 1.0D, 2.0D);
        b.pop();

        b.comment("Stats (applied when the entity spawns)").push("stats");
        MAX_HEALTH = b.defineInRange("maxHealth", 600.0D, 10.0D, 2000.0D);
        MOVE_SPEED = b.defineInRange("moveSpeed", 0.27D, 0.1D, 0.8D);
        FLAIL_DAMAGE = b.comment("Damage of one flail hit, in half hearts.").defineInRange("flailDamage", 9.0D, 0.0D, 200.0D);
        FLAIL_REACH = b.comment("Distance in blocks at which he starts a flail swing.").defineInRange("flailReach", 4.2D, 2.0D, 8.0D);
        FLAIL_KNOCKBACK = b.defineInRange("flailKnockback", 1.6D, 0.0D, 6.0D);
        FLAIL_COOLDOWN = b.comment("Ticks between flail swings.").defineInRange("flailCooldown", 30, 0, 400);
        b.pop();

        b.comment("Attack selection").push("attacks");
        WEIGHT_FORWARD = b.comment("Relative chance of the forward-moving swing at close range.").defineInRange("weightForward", 30, 0, 100);
        WEIGHT_OVERHEAD = b.comment("Relative chance of the heavy overhead slam.").defineInRange("weightOverhead", 20, 0, 100);
        WEIGHT_HORIZONTAL = b.comment("Relative chance of the horizontal sweep.").defineInRange("weightHorizontal", 25, 0, 100);
        WEIGHT_COMBO = b.comment("Relative chance of the 3-hit combo.").defineInRange("weightCombo", 15, 0, 100);
        RUNNING_ATTACK_ENABLED = b.comment("Allow the running attack from a distance.").define("runningAttack", true);
        RUNNING_MIN_DISTANCE = b.defineInRange("runningMinDistance", 6.0D, 3.0D, 20.0D);
        RUNNING_MAX_DISTANCE = b.defineInRange("runningMaxDistance", 14.0D, 6.0D, 40.0D);
        AMBUSH_ENABLED = b.comment("While hiding or watching, he may rush a player who has their back turned.").define("ambushEnabled", true);
        AMBUSH_CHANCE = b.comment("Per-tick chance of an ambush while a hidden/watching Dweller has a turned-away player within 14 blocks.")
                .defineInRange("ambushChance", 0.0025D, 0.0D, 1.0D);
        b.pop();

        b.comment("Special abilities (all individually switchable)").push("abilities");
        ABILITY_INTERVAL = b.comment("Minimum ticks between his special hunt abilities (orbital strike, bomber, time warp, cloak).")
                .defineInRange("abilityIntervalTicks", 500, 40, 100_000);
        INVISIBLE_ENABLED = b.comment("Invisible Knight: he cloaks himself while hunting (only eyes stay visible).").define("invisibleKnight", true);
        BLOCK_BREAKING_ENABLED = b.comment("He smashes soft blocks that hold him up during a hunt.").define("blockBreaking", true);
        BLOCK_BREAK_HARDNESS = b.comment("Maximum block hardness he can smash (dirt 0.5, wood 2.0, stone 1.5, cobblestone 2.0, deepslate 3.0, iron block 5.0, obsidian 50).").defineInRange("blockBreakMaxHardness", 5.0D, 0.0D, 50.0D);
        BLOCK_BREAK_COOLDOWN = b.comment("Seconds he waits after smashing a block before he may smash another (he only does it when he has been stuck for a few seconds).").defineInRange("blockBreakCooldownSeconds", 4, 2, 3600);
        ORBITAL_ENABLED = b.comment("Orbital strike: a telegraphed light beam that explodes after 3.5 seconds.").define("orbitalStrike", true);
        ORBITAL_BLOCK_DAMAGE = b.comment("Whether the orbital strike destroys blocks (also needs mobGriefing).").define("orbitalBlockDamage", false);
        BOMBER_ENABLED = b.comment("TNT bomber flyover: engine sounds, then a line of delayed blasts.").define("bomberRun", true);
        BOMBER_BLOCK_DAMAGE = b.comment("Whether the bomber blasts destroy blocks (also needs mobGriefing).").define("bomberBlockDamage", false);
        LEAP_ENABLED = b.comment("Mace-style leap slam attack (more fall height = more damage).").define("leapSlam", true);
        ESP_ENABLED = b.comment("While hunting he glows through walls so you can see him coming.").define("espGlow", true);
        DOPPELGANGER_ENABLED = b.comment("Sometimes the decoy is a copy of you instead of a Wemmbu silhouette.").define("doppelganger", true);
        DOPPELGANGER_CHANCE = b.defineInRange("doppelgangerChance", 0.12D, 0.0D, 1.0D);
        TIMEWARP_ENABLED = b.comment("Time warp: pulls the player back to where they stood a few seconds ago.").define("timeWarp", true);
        TIMEWARP_SECONDS = b.defineInRange("timeWarpSeconds", 4, 1, 12);
        EGG_BAIT_ENABLED = b.comment("Throwing an egg near him distracts him for a while.").define("eggBait", true);
        EGG_BAIT_TICKS = b.defineInRange("eggBaitTicks", 300, 20, 6000);
        b.pop();

        b.comment("Stalking behaviour").push("stalking");
        TRACK_RANGE = b.defineInRange("trackRange", 64, 16, 160);
        STALK_MIN_DISTANCE = b.defineInRange("stalkMinDistance", 16, 6, 64);
        STALK_MAX_DISTANCE = b.defineInRange("stalkMaxDistance", 34, 10, 96);
        PROVOKE_DISTANCE = b.comment("If the player gets this close while he is visible, the hunt starts.")
                .defineInRange("provokeDistance", 6.0D, 2.0D, 30.0D);
        LOOK_VANISH_TICKS = b.comment("Ticks of direct eye contact before he reacts (vanishes).")
                .defineInRange("lookVanishTicks", 25, 2, 400);
        LOOK_VANISH_CHANCE = b.comment("Chance he vanishes on eye contact. Otherwise he holds his ground and may become hostile.")
                .defineInRange("lookVanishChance", 0.75D, 0.0D, 1.0D);
        PERIPHERAL_MIN_INTERVAL = b.defineInRange("peripheralMinInterval", 600, 100, 72000);
        PERIPHERAL_MAX_INTERVAL = b.defineInRange("peripheralMaxInterval", 1800, 100, 72000);
        NO_TARGET_DESPAWN_TICKS = b.comment("He quietly disappears from the world after this long without any valid player nearby.")
                .defineInRange("noTargetDespawnTicks", 2400, 200, 72000);
        b.pop();

        b.comment("Hunt mode").push("hunt");
        HUNT_ON_HURT = b.comment("Hurting him starts the hunt.").define("huntOnHurt", true);
        AUTO_HUNT_AFTER_TICKS = b.comment("Ticks of stalking after which he hunts anyway. 0 disables. 36000 = 30 minutes.")
                .defineInRange("autoHuntAfterTicks", 36000, 0, 1_000_000);
        HUNT_DURATION_TICKS = b.defineInRange("huntDurationTicks", 2400, 100, 100_000);
        HUNT_COOLDOWN_TICKS = b.comment("Calm period after a hunt before auto-hunt can trigger again.")
                .defineInRange("huntCooldownTicks", 6000, 0, 1_000_000);
        HUNT_SPEED_MULTIPLIER = b.defineInRange("huntSpeedMultiplier", 1.35D, 1.0D, 3.0D);
        HUNT_BLINK_CHANCE = b.comment("Per-tick chance to blink closer while hunting and far away.")
                .defineInRange("huntBlinkChance", 0.012D, 0.0D, 1.0D);
        b.pop();

        b.comment("Unstable teleportation").push("teleport");
        TELEPORT_ENABLED = b.define("enabled", true);
        TELEPORT_COOLDOWN = b.defineInRange("cooldownTicks", 160, 0, 6000);
        b.pop();

        b.comment("False Wemmbu decoy").push("falseWemmbu");
        FALSE_WEMMBU_ENABLED = b.define("enabled", true);
        FALSE_WEMMBU_MIN_INTERVAL = b.defineInRange("minIntervalTicks", 3600, 100, 100_000);
        FALSE_WEMMBU_MAX_INTERVAL = b.defineInRange("maxIntervalTicks", 9600, 100, 100_000);
        FALSE_WEMMBU_VANISH_DISTANCE = b.defineInRange("vanishDistance", 10.0D, 2.0D, 40.0D);
        b.pop();

        b.comment("Reality distortion").push("distortion");
        DISTORTION_RADIUS = b.comment("Radius in blocks in which players feel the distortion.").defineInRange("radius", 48, 8, 128);
        HALLUCINATION_SOUNDS = b.comment("Send fake footsteps/doors/chain sounds to the targeted player.").define("hallucinationSounds", true);
        DARKNESS_AURA = b.comment("Apply the vanilla Darkness effect to nearby players.").define("darknessAura", true);
        AURA_PARTICLES = b.define("auraParticles", true);
        b.pop();

        b.comment("Berserker Fury Mode: a hidden second phase. It can only start below healthFraction of his health, while he is hunting a player he cannot hit,\n"
                + "after that player lands hitsMin..hitsMax consecutive heavy/critical hits (random per streak) within windowTicks; then ONE roll with 'chance' is made.").push("berserk");
        BERSERK_ENABLED = b.comment("Master switch of Berserker Fury Mode.").define("enabled", true);
        BERSERK_HEALTH_FRACTION = b.comment("Berserker Mode can only start while his health is BELOW this fraction of the maximum.")
                .defineInRange("healthFraction", 0.30D, 0.01D, 1.0D);
        BERSERK_HITS_MIN = b.comment("Smallest number of consecutive qualifying hits that triggers the roll.").defineInRange("hitsMin", 5, 1, 50);
        BERSERK_HITS_MAX = b.comment("Largest number of consecutive qualifying hits (each streak draws a whole number between hitsMin and hitsMax).").defineInRange("hitsMax", 7, 1, 50);
        BERSERK_WINDOW_TICKS = b.comment("The streak must be completed within this many ticks of its first hit, otherwise it starts over (20 ticks = 1 second).")
                .defineInRange("trackWindowTicks", 400, 20, 24000);
        BERSERK_GRACE_TICKS = b.comment("If he stops trying to reach the player for longer than this, the streak starts over.").defineInRange("graceTicks", 40, 0, 2400);
        BERSERK_CHANCE = b.comment("The ONE roll made when the hit threshold is reached. 0.10 = exactly 10%.").defineInRange("chance", 0.10D, 0.0D, 1.0D);
        BERSERK_HEAVY_DAMAGE = b.comment("A hit of at least this much damage (half hearts, before armour) is a heavy hit and counts.")
                .defineInRange("heavyHitDamage", 7.0D, 0.5D, 200.0D);
        BERSERK_CRIT_MIN_DAMAGE = b.comment("A critical hit (falling, not on ground) counts from this damage on. Low-damage hits are ignored.")
                .defineInRange("critMinDamage", 4.0D, 0.5D, 200.0D);
        BERSERK_ONCE_PER_ENCOUNTER = b.comment("Berserker Mode starts at most once per Dweller (a failed roll does not use it up).").define("oncePerEncounter", true);
        BERSERK_RED_EYES_CHANCE = b.comment("Independent roll at activation: both eyes glow red for the whole encounter.").defineInRange("redEyesChance", 0.50D, 0.0D, 1.0D);
        BERSERK_HEAD_SHAKE_CHANCE = b.comment("Independent roll at activation: the head shakes violently for the whole encounter.").defineInRange("headShakeChance", 0.25D, 0.0D, 1.0D);
        BERSERK_SPEED = b.comment("Movement speed multiplier of the Berserker chase (on top of the hunt speed).").defineInRange("speedMultiplier", 1.45D, 1.0D, 3.0D);
        BERSERK_FERAL_SPEED = b.comment("Extra multiplier during the Feral Sprint.").defineInRange("feralSpeedMultiplier", 1.2D, 1.0D, 2.0D);
        BERSERK_DAMAGE = b.comment("Multiplier of all unarmed Berserker damage (base: the flail damage).").defineInRange("damageMultiplier", 1.0D, 0.0D, 10.0D);
        BERSERK_KNOCKBACK = b.comment("Multiplier of the Berserker knockback.").defineInRange("knockbackMultiplier", 1.0D, 0.0D, 5.0D);
        BERSERK_POUND_RADIUS = b.comment("Radius in blocks of the Ground Pound shockwave.").defineInRange("groundPoundRadius", 7.5D, 2.0D, 24.0D);
        BERSERK_REACH_BONUS = b.comment("Blocks added to the reach of every unarmed move (punch, smash, swing, grab, lunge). The default reach is the length the fists really have in the animation plus a small allowance; raise this to make him hit from further away.")
                .defineInRange("reachBonus", 0.0D, -1.0D, 4.0D);
        BERSERK_MAX_TICKS = b.comment("Berserker Mode ends by itself after this many ticks. 0 = it lasts until the fight is over.").defineInRange("maxDurationTicks", 0, 0, 1_000_000);
        BERSERK_BLOCK_BREAKING = b.comment("He may smash a soft block column that holds him up while chasing (uses the normal block breaker rules).").define("blockBreaking", true);
        BERSERK_CHASE_SCREAM = b.comment("Play the looping scream during the chase. Off by default: the scream from the video plays once, in full, when Berserker Mode starts, and the chase is silent (the mouth still stays open).").define("chaseScreamLoop", false);
        BERSERK_GRAB = b.comment("Grab / Body Slam").define("grabSlam", true);
        BERSERK_GROUND_POUND = b.comment("Ground Pound with knock-back shockwave").define("groundPound", true);
        BERSERK_LUNGE = b.comment("Rage Lunge").define("rageLunge", true);
        BERSERK_FERAL = b.comment("Feral Sprint (low four-limbed run)").define("feralSprint", true);
        BERSERK_STARE = b.comment("Unsettling Stare").define("unsettlingStare", true);
        BERSERK_ROAR = b.comment("Rage Roar").define("rageRoar", true);
        BERSERK_HEAD_TRACK = b.comment("Unnatural Head Tracking (the head stays on you while he runs a curved line).").define("headTracking", true);
        b.pop();

        b.comment("Sound library: layered sounds built from the sound-effect video (idle, steps, chase, attacks, impacts, hurt, awakening, Berserker, abilities). They are played ON TOP of the original sounds; nothing is replaced.").push("soundLibrary");
        LIBRARY_SOUNDS = b.comment("Play the library layers (one-shots: steps, swings, impacts, hurt, awakening, transformation, abilities).").define("layers", true);
        LIBRARY_LOOPS = b.comment("Play the library's idle bed and chase loop (needs 'layers').").define("loops", true);
        LIBRARY_VOLUME = b.comment("Volume multiplier of every library layer (the originals are not changed).").defineInRange("volume", 0.7D, 0.0D, 2.0D);
        b.pop();

        b.comment("Animation variants: extra idle / walk / chase / damage-reaction animations and 8 more weapon attacks, all chosen on the server and synced to every client. The base animations are untouched.").push("animationVariants");
        ANIM_VARIANTS = b.comment("Master switch. Off = only the original animations and the 4 original close-range attacks.").define("enabled", true);
        VARIANT_ATTACK_CHANCE = b.comment("Percent of close-range attacks that use one of the 8 added attack variants (the rest use the classic weights above).").defineInRange("attackChance", 45, 0, 100);
        b.pop();

        b.comment("Speed Blitz: a charge-up, then a streak in a straight line through the player (damage) and through blocks in the way (destroyed). A raised shield facing him stops it.").push("speedBlitz");
        BLITZ_ENABLED = b.comment("Master switch for the ability.").define("enabled", true);
        BLITZ_DAMAGE = b.comment("Damage to every player he streaks through (8.0 = four hearts; a shield facing him blocks all of it).").defineInRange("damage", 8.0D, 0.0D, 100.0D);
        BLITZ_MIN_RANGE = b.comment("Minimum distance to the player to start a blitz.").defineInRange("minRange", 6.0D, 2.0D, 40.0D);
        BLITZ_MAX_RANGE = b.comment("Maximum distance to the player to start a blitz.").defineInRange("maxRange", 22.0D, 6.0D, 60.0D);
        BLITZ_CHANCE = b.comment("Percent chance that an eligible moment (checked about once a second while hunting) becomes a blitz.").defineInRange("chancePercent", 16, 0, 100);
        BLITZ_COOLDOWN = b.comment("Ticks before he can blitz again (a blitz stopped by a shield waits half as long).").defineInRange("cooldownTicks", 500, 0, 12000);
        BLITZ_BREAK_BLOCKS = b.comment("Whether he smashes the blocks he streaks through (also needs mobGriefing). Off = a solid block stops the blitz.").define("breakBlocks", true);
        BLITZ_MAX_HARDNESS = b.comment("Maximum block hardness he can smash (stone 1.5, deepslate 3.0, iron block 5.0, obsidian 50, bedrock is never broken). A harder block stops the blitz in front of it.").defineInRange("maxBlockHardness", 10.0D, 0.0D, 100.0D);
        b.pop();

        b.comment("Fishing rod ability: he conjures a rod, casts a hook at a player, and reels them in. Server-authoritative; the hook, line and animations are synced to every client.").push("fishingRod");
        ROD_ENABLED = b.comment("Master switch for the ability.").define("enabled", true);
        ROD_DETECTION_RANGE = b.comment("A player must be within this many blocks (and in line of sight) before he considers the rod.").defineInRange("detectionRange", 24.0D, 6.0D, 64.0D);
        ROD_CAST_RANGE = b.comment("How far the hook can fly (blocks).").defineInRange("castingRange", 20.0D, 6.0D, 48.0D);
        ROD_ACCURACY = b.comment("Hook accuracy: 1.0 = aims at where the player will be, 0.0 = wild and without leading the target.").defineInRange("hookAccuracy", 0.8D, 0.0D, 1.0D);
        ROD_PULL_SPEED = b.comment("Peak pull speed on the hooked player, blocks per tick (0.30 is a little faster than sprinting).").defineInRange("pullSpeed", 0.30D, 0.05D, 1.2D);
        ROD_MAX_PULL_TICKS = b.comment("The hooked player is released after this many ticks at the latest (20 ticks = 1 s).").defineInRange("maxPullTicks", 120, 20, 600);
        ROD_COOLDOWN = b.comment("Ticks before he can use the rod again after it ends.").defineInRange("cooldownTicks", 400, 0, 12000);
        ROD_CHANCE = b.comment("Percent chance that an eligible moment (checked about once a second while hunting) turns into a cast instead of the normal attack / chase.").defineInRange("chancePercent", 22, 0, 100);
        ROD_PLAYER_COOLDOWN = b.comment("Ticks before the SAME player can be hooked again.").defineInRange("samePlayerCooldownTicks", 1200, 0, 24000);
        ROD_PRIORITISE_ESCAPING = b.comment("Prefer (and be more eager to hook) a player who is running away.").define("prioritiseEscapingPlayers", true);
        ROD_HOOK_DAMAGE = b.comment("Damage when the hook sinks in (2.0 = one heart; 0 = none).").defineInRange("hookDamage", 2.0D, 0.0D, 40.0D);
        b.pop();

        b.comment("Mob retaliation: other mobs that come too close, or that hurt him, may become a temporary target. All dice are rolled on the server.").push("mobRetaliation");
        GRUDGE_ENABLED = b.comment("Master switch.").define("enabled", true);
        GRUDGE_RADIUS = b.comment("Proximity detection radius in blocks (a mob must also be in his line of sight).").defineInRange("detectionRadius", 6.0D, 2.0D, 24.0D);
        GRUDGE_PROXIMITY_CHANCE = b.comment("Percent chance that a mob coming into the radius provokes him. Rolled once per mob, then not again for rerollTicks.").defineInRange("proximityChancePercent", 25, 0, 100);
        GRUDGE_RETALIATION_CHANCE = b.comment("Percent chance that a mob which damages him becomes a target (independent of the proximity chance; rolled once per damaging hit).").defineInRange("retaliationChancePercent", 50, 0, 100);
        GRUDGE_REROLL_TICKS = b.comment("After a proximity roll (pass or fail) or a finished grudge the same mob is not rolled for again for this long.").defineInRange("rerollTicks", 600, 20, 24000);
        GRUDGE_MAX_TICKS = b.comment("A grudge ends after this long at the latest, then his normal behaviour resumes.").defineInRange("maxTicks", 200, 40, 1200);
        GRUDGE_COOLDOWN = b.comment("Ticks after a grudge before a new PROXIMITY grudge can start (retaliation is not held back by this).").defineInRange("cooldownTicks", 60, 0, 2400);
        GRUDGE_GIVE_UP_DISTANCE = b.comment("The mob escaped: he gives up when it is further away than this (or out of sight for 3 s).").defineInRange("giveUpDistance", 20.0D, 6.0D, 64.0D);
        GRUDGE_MAX_PER_MOB = b.comment("Loop guard: after this many grudges against the same mob within lockoutTicks, that mob is ignored for lockoutTicks.").defineInRange("maxGrudgesPerMob", 3, 1, 20);
        GRUDGE_LOCKOUT_TICKS = b.comment("See maxGrudgesPerMob.").defineInRange("lockoutTicks", 1200, 100, 72000);
        GRUDGE_IGNORED = b.comment("Entity types that never provoke him and are never targeted.").defineList("ignoredEntities", java.util.List.of("minecraft:armor_stand", "minecraft:bat"), o -> o instanceof String);
        b.pop();

        SPEC = b.build();
    }

    private WemmbuConfig() {}
}
