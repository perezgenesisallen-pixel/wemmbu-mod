package com.wemmbudweller.entity.berserk;

import java.util.UUID;

/**
 * The hidden activation logic of Berserker Mode, as pure Java (no Minecraft classes) so it can be tested outside the game
 * with millions of simulated fights.
 *
 * Rules (all of them must hold):
 * <ol>
 *   <li>His health is below {@code healthFraction} of the maximum (checked every tick and at every hit; a counter is dropped the moment it is not).</li>
 *   <li>He is actively hunting the player (trying to reach / hit them) - {@code attempting}. If he stops trying for longer than
 *       {@code graceTicks}, the counter is dropped.</li>
 *   <li>The player lands qualifying hits: heavy hits or critical hits ({@link #qualifies}); ordinary low-damage hits are ignored
 *       completely (they neither count nor reset anything).</li>
 *   <li>He has not hit the player in between ({@link #onDwellerHitPlayer} resets the counter).</li>
 *   <li>The hits happen within {@code windowTicks} of the first one of the streak (older streaks expire).</li>
 *   <li>When the streak reaches the threshold (a fresh random whole number in [hitsMin, hitsMax] for every streak) exactly ONE
 *       roll with probability {@code chance} is made. A failed roll empties the counter and a new streak has to be built
 *       before there can be another roll; a successful roll activates the mode (once per encounter by default).</li>
 * </ol>
 * The roll is never made per hit: only when the threshold is reached.
 */
public final class BerserkTracker {
    /** Random source (the game's RandomSource on the server, java.util.Random in the tests). */
    public interface Rng {
        double nextDouble();

        /** Uniform integer in [lo, hi] (both inclusive). */
        int nextInt(int lo, int hi);
    }

    /** Tuning (read from the config each time, so edits apply without a restart). */
    public static final class Settings {
        public int hitsMin = 5, hitsMax = 7;
        public int windowTicks = 400;
        public int graceTicks = 40;
        public double chance = 0.10D;
        public double healthFraction = 0.30D;
        public boolean oncePerEncounter = true;
        /** damage at or above which a hit is a "heavy" hit */
        public float heavyDamage = 7.0F;
        /** a critical hit counts from this damage on */
        public float critMinDamage = 4.0F;
    }

    public enum Result { IGNORED, COUNTED, ROLL_FAILED, ACTIVATE }

    private UUID tracked;
    private int hits, threshold = -1, notAttempting;
    private long firstHitTick;
    private boolean used;
    private int rolls, rollsPassed, streaksStarted;

    /** Is this hit one of the heavy or critical ones that count? Low-damage hits do not. */
    public static boolean qualifies(float damage, boolean critical, Settings s) {
        return damage >= s.heavyDamage || (critical && damage >= s.critMinDamage);
    }

    public boolean used() { return used; }

    public int hits() { return hits; }

    public int threshold() { return threshold; }

    public int rolls() { return rolls; }

    public int rollsPassed() { return rollsPassed; }

    public UUID tracked() { return tracked; }

    /** Forget the encounter (new entity life) - also used by tests and the /wemmbu berserk reset command. */
    public void resetAll() {
        resetStreak();
        tracked = null;
        used = false;
    }

    public void markUsed(boolean u) { used = u; }

    public void resetStreak() {
        hits = 0;
        threshold = -1;
        notAttempting = 0;
        firstHitTick = 0L;
    }

    /**
     * Called every tick while he is alive.
     *
     * @param target       the player he is hunting right now (null = none)
     * @param attempting   he is actively trying to reach / attack that player
     * @param healthFraction current health / max health
     */
    public void tick(long now, UUID target, boolean attempting, float healthFraction, Settings s) {
        if (healthFraction >= s.healthFraction || target == null) {
            if (hits > 0 || tracked != null) resetStreak();
            tracked = target;
            return;
        }
        if (!target.equals(tracked)) {
            resetStreak();
            tracked = target;
        }
        if (attempting) notAttempting = 0;
        else if (++notAttempting > s.graceTicks && hits > 0) resetStreak();
        if (hits > 0 && now - firstHitTick > s.windowTicks) resetStreak();
    }

    /** He landed damage on this player: the "unable to hit them" condition is broken. */
    public void onDwellerHitPlayer(UUID player) {
        if (player != null && player.equals(tracked)) resetStreak();
    }

    /**
     * The tracked player hit him. Call after the hit was applied, so {@code healthFraction} is the health left.
     *
     * @return what happened; {@link Result#ACTIVATE} means the single roll succeeded and Berserker Mode starts now.
     */
    public Result onPlayerHit(UUID attacker, float damage, boolean critical, boolean attempting, float healthFraction,
                              long now, Settings s, Rng rng) {
        if (used && s.oncePerEncounter) return Result.IGNORED;
        if (attacker == null || !attacker.equals(tracked)) return Result.IGNORED;
        if (healthFraction >= s.healthFraction || !attempting) return Result.IGNORED;
        if (!qualifies(damage, critical, s)) return Result.IGNORED;
        if (hits > 0 && now - firstHitTick > s.windowTicks) resetStreak();
        if (hits == 0) {
            firstHitTick = now;
            int lo = Math.max(1, Math.min(s.hitsMin, s.hitsMax)), hi = Math.max(s.hitsMin, s.hitsMax);
            threshold = rng.nextInt(lo, hi);
            streaksStarted++;
        }
        hits++;
        if (hits < threshold) return Result.COUNTED;
        // the threshold is reached: exactly one roll for this streak, then the counter starts over
        rolls++;
        boolean success = rng.nextDouble() < s.chance;
        resetStreak();
        if (!success) return Result.ROLL_FAILED;
        rollsPassed++;
        used = true;
        return Result.ACTIVATE;
    }

    public int streaksStarted() { return streaksStarted; }

    /** Result bit of {@link #rollFeatures}: both eyes glow red. */
    public static final int FEATURE_RED_EYES = 1;
    /** Result bit of {@link #rollFeatures}: the head shakes violently. */
    public static final int FEATURE_HEAD_SHAKE = 2;

    /**
     * The two independent rolls made when Berserker Mode starts (red eyes, head shake): two separate draws, one after the other, each
     * compared with its own chance, and neither of them related to the activation roll. Used by the controller and by the offline statistics test.
     */
    public static int rollFeatures(Rng rng, double redEyesChance, double headShakeChance) {
        boolean red = rng.nextDouble() < redEyesChance;
        boolean shake = rng.nextDouble() < headShakeChance;
        return (red ? FEATURE_RED_EYES : 0) | (shake ? FEATURE_HEAD_SHAKE : 0);
    }
}
