import com.wemmbudweller.entity.berserk.*;

import java.io.File;
import java.util.*;

/**
 * Offline verification of the hidden Berserker activation (pure Java, no Minecraft): the REAL {@link BerserkTracker} the server uses is driven with scripted
 * sequences (every rule on its own) and with millions of simulated fights using java.util.Random (the same 48 bit generator algorithm Minecraft's
 * LegacyRandomSource uses).
 *
 * Checks: below 30 % health only (30 % exactly does not count), he must be trying to reach the player, only heavy / critical hits count, 5..7 hits (a fresh
 * number for every streak, uniform), the counter resets when he hits the player / stops trying / the window runs out / the target changes, ONE roll when the
 * threshold is reached (never per hit), exactly 10 % (stratified exact test + Monte-Carlo), once per encounter, a failed roll does not use the encounter up,
 * the red-eye (50 %) and head-shake (25 %) rolls independent of each other and of the activation roll, and the scream is exactly 1.5 s.
 *
 * Usage: java TrackerStats [path to berserk_scream_intro.ogg]      (exit code 1 when any check fails)
 */
public class TrackerStats {
    static int fails, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) fails++;
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
    }

    static final UUID P = new UUID(1, 2), Q = new UUID(3, 4);

    /** scripted random source: the next values are given in advance; counts its draws */
    static final class Script implements BerserkTracker.Rng {
        final Deque<Double> doubles = new ArrayDeque<>();
        int threshold = 6, doubleDraws, intDraws;
        @Override public double nextDouble() { doubleDraws++; return doubles.isEmpty() ? 0.5 : doubles.poll(); }
        @Override public int nextInt(int lo, int hi) { intDraws++; return Math.max(lo, Math.min(hi, threshold)); }
    }

    /** java.util.Random behind the Rng interface, with draw counters */
    static final class Rnd implements BerserkTracker.Rng {
        final Random r; int doubleDraws, intDraws;
        Rnd(long seed) { r = new Random(seed); }
        @Override public double nextDouble() { doubleDraws++; return r.nextDouble(); }
        @Override public int nextInt(int lo, int hi) { intDraws++; return hi <= lo ? lo : lo + r.nextInt(hi - lo + 1); }
    }

    static BerserkTracker.Settings settings() { return new BerserkTracker.Settings(); }

    /** a tracker that is tracking P (below 30 %, hunting) */
    static BerserkTracker tracking(BerserkTracker.Settings s) {
        BerserkTracker t = new BerserkTracker();
        t.tick(0, P, true, 0.2F, s);
        return t;
    }

    static final float HEAVY = 8.0F;

    // -------------------------------------------------------------------------------------------------------------------- scripted rules
    static void rules() {
        System.out.println("== rules, one by one (scripted)");
        BerserkTracker.Settings s = settings();

        // no roll before the threshold, exactly one at it
        {
            Script rng = new Script(); rng.threshold = 6; rng.doubles.add(0.5);
            BerserkTracker t = tracking(s);
            boolean allCounted = true;
            for (int i = 1; i <= 5; i++) allCounted &= t.onPlayerHit(P, HEAVY, false, true, 0.2F, i, s, rng) == BerserkTracker.Result.COUNTED;
            check(allCounted && rng.doubleDraws == 0 && t.rolls() == 0, "hits 1..5 of a streak with threshold 6 only count: no roll was made (0 draws of the activation roll)");
            BerserkTracker.Result r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, 6, s, rng);
            check(r == BerserkTracker.Result.ROLL_FAILED && rng.doubleDraws == 1 && t.rolls() == 1, "the 6th hit reaches the threshold: exactly one roll (failed here)");
            check(t.hits() == 0 && t.threshold() == -1 && !t.used(), "a failed roll empties the counter, draws no new threshold yet, and does NOT use up the encounter");
        }
        // exactly 10 %: the roll is `draw < 0.10`
        {
            for (double[] c : new double[][]{{0.0, 1}, {0.0999999, 1}, {0.1, 0}, {0.1000001, 0}, {0.5, 0}, {0.999999, 0}}) {
                Script rng = new Script(); rng.threshold = 5; rng.doubles.add(c[0]);
                BerserkTracker t = tracking(s);
                BerserkTracker.Result r = BerserkTracker.Result.IGNORED;
                for (int i = 1; i <= 5; i++) r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, i, s, rng);
                check((r == BerserkTracker.Result.ACTIVATE) == (c[1] == 1), String.format("draw %.7f -> %s", c[0], r));
            }
        }
        // once per encounter
        {
            Script rng = new Script(); rng.threshold = 5; rng.doubles.add(0.01);
            BerserkTracker t = tracking(s);
            BerserkTracker.Result r = null;
            for (int i = 1; i <= 5; i++) r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, i, s, rng);
            check(r == BerserkTracker.Result.ACTIVATE && t.used(), "a successful roll activates and marks the encounter used");
            boolean ignored = true;
            for (int i = 6; i < 60; i++) ignored &= t.onPlayerHit(P, HEAVY, false, true, 0.2F, i, s, rng) == BerserkTracker.Result.IGNORED;
            check(ignored && t.rolls() == 1 && rng.doubleDraws == 1, "afterwards every hit is ignored: no further roll (once per encounter)");
            t.resetAll();
            check(!t.used(), "resetAll (new entity life) allows an activation again");
            BerserkTracker.Settings many = settings(); many.oncePerEncounter = false;
            BerserkTracker t2 = tracking(many); Script rng2 = new Script(); rng2.threshold = 5; rng2.doubles.add(0.01);
            for (int i = 1; i <= 5; i++) t2.onPlayerHit(P, HEAVY, false, true, 0.2F, i, many, rng2);
            check(t2.onPlayerHit(P, HEAVY, false, true, 0.2F, 6, many, rng2) == BerserkTracker.Result.COUNTED, "with oncePerEncounter=false hits keep counting after an activation");
        }
        // health: strictly below 30 %
        {
            Script rng = new Script();
            BerserkTracker t = new BerserkTracker();
            t.tick(0, P, true, 0.30F, s);
            check(t.onPlayerHit(P, HEAVY, false, true, 0.30F, 1, s, rng) == BerserkTracker.Result.IGNORED, "at exactly 30 % health a hit does not count (must be BELOW 30 %)");
            t.tick(1, P, true, 0.299F, s);
            check(t.onPlayerHit(P, HEAVY, false, true, 0.299F, 2, s, rng) == BerserkTracker.Result.COUNTED, "at 29.9 % it counts");
            t.tick(3, P, true, 0.35F, s);
            check(t.hits() == 0, "health back above 30 % empties the counter");
            check(t.onPlayerHit(P, HEAVY, false, true, 0.35F, 4, s, rng) == BerserkTracker.Result.IGNORED, "and hits above 30 % are ignored");
        }
        // he must be trying to reach the player
        {
            Script rng = new Script();
            BerserkTracker t = tracking(s);
            t.onPlayerHit(P, HEAVY, false, true, 0.2F, 1, s, rng);
            check(t.onPlayerHit(P, HEAVY, false, false, 0.2F, 2, s, rng) == BerserkTracker.Result.IGNORED, "a hit while he is not trying to attack / reach the player is ignored");
            BerserkTracker t2 = tracking(s);
            t2.onPlayerHit(P, HEAVY, false, true, 0.2F, 1, s, rng);
            for (int i = 1; i <= s.graceTicks; i++) t2.tick(1 + i, P, false, 0.2F, s);
            check(t2.hits() == 1, "not trying for exactly graceTicks (" + s.graceTicks + ") keeps the streak");
            t2.tick(1 + s.graceTicks + 1, P, false, 0.2F, s);
            check(t2.hits() == 0, "not trying for longer than graceTicks resets it");
            BerserkTracker t3 = tracking(s);
            t3.onPlayerHit(P, HEAVY, false, true, 0.2F, 1, s, rng);
            for (int i = 1; i <= 30; i++) t3.tick(1 + i, P, false, 0.2F, s);
            t3.tick(32, P, true, 0.2F, s);
            for (int i = 1; i <= 30; i++) t3.tick(32 + i, P, false, 0.2F, s);
            check(t3.hits() == 1, "short pauses (shorter than the grace time each) do not accumulate");
        }
        // he hits the player
        {
            Script rng = new Script();
            BerserkTracker t = tracking(s);
            for (int i = 1; i <= 3; i++) t.onPlayerHit(P, HEAVY, false, true, 0.2F, i, s, rng);
            t.onDwellerHitPlayer(Q);
            check(t.hits() == 3, "he hits ANOTHER player: the streak against the tracked player stays");
            t.onDwellerHitPlayer(P);
            check(t.hits() == 0 && t.threshold() == -1, "he hits the tracked player: the counter is reset");
        }
        // time window
        {
            Script rng = new Script();
            BerserkTracker t = tracking(s);
            t.onPlayerHit(P, HEAVY, false, true, 0.2F, 100, s, rng);
            t.onPlayerHit(P, HEAVY, false, true, 0.2F, 100 + s.windowTicks, s, rng);
            check(t.hits() == 2, "the second hit exactly windowTicks (" + s.windowTicks + ") after the first is still inside the window");
            t.tick(100 + s.windowTicks + 1, P, true, 0.2F, s);
            check(t.hits() == 0, "one tick later the streak has expired");
            BerserkTracker t2 = tracking(s);
            t2.onPlayerHit(P, HEAVY, false, true, 0.2F, 100, s, rng);
            t2.onPlayerHit(P, HEAVY, false, true, 0.2F, 100 + s.windowTicks + 5, s, rng);
            check(t2.hits() == 1, "a hit after the window starts a NEW streak (counts as its first hit)");
        }
        // which hits qualify
        {
            Script rng = new Script();
            BerserkTracker t = tracking(s);
            BerserkTracker.Result[] r = {
                    t.onPlayerHit(P, 1.0F, false, true, 0.2F, 1, s, rng), t.onPlayerHit(P, 3.0F, false, true, 0.2F, 2, s, rng),
                    t.onPlayerHit(P, 6.99F, false, true, 0.2F, 3, s, rng), t.onPlayerHit(P, 3.9F, true, true, 0.2F, 4, s, rng)};
            check(Arrays.stream(r).allMatch(x -> x == BerserkTracker.Result.IGNORED) && t.hits() == 0, "low damage hits (1, 3, 6.99 without crit, 3.9 crit) are ignored and change nothing");
            check(t.onPlayerHit(P, 4.0F, true, true, 0.2F, 5, s, rng) == BerserkTracker.Result.COUNTED, "a critical hit from 4 damage counts");
            check(t.onPlayerHit(P, 7.0F, false, true, 0.2F, 6, s, rng) == BerserkTracker.Result.COUNTED, "a heavy hit (7+) counts without a crit");
            t.onPlayerHit(P, 2.0F, false, true, 0.2F, 7, s, rng);
            check(t.hits() == 2, "low-damage hits in between do not reset the streak either");
        }
        // other players
        {
            Script rng = new Script();
            BerserkTracker t = tracking(s);
            check(t.onPlayerHit(Q, HEAVY, false, true, 0.2F, 1, s, rng) == BerserkTracker.Result.IGNORED, "hits of a player he is not hunting are ignored");
            t.onPlayerHit(P, HEAVY, false, true, 0.2F, 2, s, rng);
            t.tick(3, Q, true, 0.2F, s);
            check(t.hits() == 0, "when he switches to another target the streak starts over");
            t.tick(4, null, false, 0.2F, s);
            check(t.hits() == 0 && t.onPlayerHit(P, HEAVY, false, true, 0.2F, 5, s, rng) == BerserkTracker.Result.IGNORED, "no target -> nothing counts");
        }
        // configuration
        {
            BerserkTracker.Settings c = settings(); c.hitsMin = 3; c.hitsMax = 3; c.chance = 1.0D;
            Rnd rng = new Rnd(5);
            BerserkTracker t = tracking(c);
            BerserkTracker.Result r = null; int n = 0;
            while (r != BerserkTracker.Result.ACTIVATE && n < 50) { r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, n, c, rng); n++; }
            check(n == 3, "hitsMin=hitsMax=3 and chance=1.0: activates on exactly the 3rd hit (configurable threshold and chance)");
            c.chance = 0.0D; BerserkTracker t0 = tracking(c); boolean never = true;
            for (int i = 0; i < 5000; i++) never &= t0.onPlayerHit(P, HEAVY, false, true, 0.2F, i, c, rng) != BerserkTracker.Result.ACTIVATE;
            check(never, "chance=0.0 never activates (5000 hits)");
            BerserkTracker.Settings rev = settings(); rev.hitsMin = 7; rev.hitsMax = 5;
            Rnd rr = new Rnd(9); BerserkTracker t4 = tracking(rev); t4.onPlayerHit(P, HEAVY, false, true, 0.2F, 1, rev, rr);
            check(t4.threshold() >= 5 && t4.threshold() <= 7, "hitsMin > hitsMax in the config is handled (threshold " + t4.threshold() + ")");
        }
    }

    // -------------------------------------------------------------------------------------------------------------------- statistics
    static void exactTenPercent() {
        System.out.println("== exactly 10 %");
        BerserkTracker.Settings s = settings();
        // stratified: 10 000 evenly spaced draws u = (i+0.5)/10000 through the real tracker -> exactly 1000 activations
        int succ = 0, n = 10_000;
        for (int i = 0; i < n; i++) {
            Script rng = new Script(); rng.threshold = 5; rng.doubles.add((i + 0.5) / n);
            BerserkTracker t = tracking(s);
            BerserkTracker.Result r = null;
            for (int k = 1; k <= 5; k++) r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, k, s, rng);
            if (r == BerserkTracker.Result.ACTIVATE) succ++;
        }
        check(succ == 1000, "10 000 evenly spaced draws over [0,1) -> exactly " + succ + " activations (1000 = exactly 10 %)");

        // Monte-Carlo
        long streaks = 4_000_000L, win = 0;
        Rnd rng = new Rnd(20261215L);
        BerserkTracker t = tracking(s);
        long now = 0;
        for (long i = 0; i < streaks; i++) {
            BerserkTracker.Result r;
            do { r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, now++, s, rng); if (now % 500 == 0) t.tick(now, P, true, 0.2F, s); } while (r == BerserkTracker.Result.COUNTED);
            if (r == BerserkTracker.Result.ACTIVATE) { win++; t.resetAll(); t.tick(now, P, true, 0.2F, s); }
        }
        double p = win / (double) streaks, sigma = Math.sqrt(0.1 * 0.9 / streaks);
        check(Math.abs(p - 0.10) < 5 * sigma, String.format("%,d streaks with the real tracker: %,d activations = %.4f%% (expected 10%% +/- %.4f%% at 5 sigma)", streaks, win, p * 100, 500 * sigma));
        check(rng.doubleDraws == streaks, String.format("the roll was drawn exactly once per streak: %,d draws for %,d streaks", rng.doubleDraws, streaks));
    }

    static void thresholdDistribution() {
        System.out.println("== 5..7 hit threshold");
        BerserkTracker.Settings s = settings(); s.chance = 0.0D;   // every roll fails, so streak after streak is drawn
        Rnd rng = new Rnd(77);
        BerserkTracker t = tracking(s);
        long[] count = new long[10]; long streaks = 3_000_000L, now = 0, hitsTotal = 0;
        int outside = 0;
        for (long i = 0; i < streaks; i++) {
            t.onPlayerHit(P, HEAVY, false, true, 0.2F, now++, s, rng);
            int th = t.threshold();
            if (th < 5 || th > 7) outside++; else count[th]++;
            int k = 1;
            BerserkTracker.Result r = BerserkTracker.Result.COUNTED;
            // if the threshold is 5 and one hit was made so far, make the rest
            while (t.hits() > 0) { r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, now++, s, rng); k++; }
            hitsTotal += k;
            if (r == BerserkTracker.Result.COUNTED) { check(false, "a streak never ended"); return; }
            if (k != th) outside++;
            if (now % 300 == 0) t.tick(now, P, true, 0.2F, s);
        }
        double exp = streaks / 3.0, sig = Math.sqrt(streaks * (1 / 3.0) * (2 / 3.0));
        boolean uniform = true;
        for (int v = 5; v <= 7; v++) uniform &= Math.abs(count[v] - exp) < 5 * sig;
        check(outside == 0, "every streak ended on exactly its threshold, and every threshold was 5, 6 or 7");
        check(uniform, String.format("thresholds uniform over 5/6/7: %,d / %,d / %,d of %,d streaks (expected %,.0f +/- %,.0f)", count[5], count[6], count[7], streaks, exp, 5 * sig));
        check(rng.intDraws == streaks, "a fresh threshold is drawn once per streak, not per hit");
        System.out.printf("  mean hits per streak %.4f (expected 6)%n", hitsTotal / (double) streaks);
    }

    /** realistic fights: mixed hits (low damage, heavy, crits), he sometimes hits the player or stops trying; invariants on every single event */
    static void fights() {
        System.out.println("== simulated fights (mixed hits, he sometimes hits the player or loses the player)");
        BerserkTracker.Settings s = settings();
        Rnd rng = new Rnd(4242);
        Random env = new Random(99);
        int fights = 300_000;
        long totalQualifying = 0; long activations = 0; long drawsWithoutThreshold = 0;
        boolean orderOk = true; boolean rollAtThreshold = true; boolean oneRollPerStreak = true; boolean noRollBeforeMin = true;
        long invariantBreaks = 0;
        for (int f = 0; f < fights; f++) {
            BerserkTracker t = new BerserkTracker();
            long now = 0; int qualifying = 0, sinceRoll = 0;
            t.tick(now, P, true, 0.25F, s);
            boolean active = false;
            for (int ev = 0; ev < 2000 && !active; ev++) {
                now += 1 + env.nextInt(15);
                int what = env.nextInt(100);
                if (what < 8) { t.onDwellerHitPlayer(P); sinceRoll = 0; qualifying = 0; continue; }
                if (what < 12) { for (int g = 0; g < 50; g++) t.tick(now + g, P, false, 0.25F, s); now += 50; sinceRoll = 0; continue; }
                t.tick(now, P, true, 0.25F, s);
                if (t.hits() == 0) sinceRoll = 0;
                float dmg = what < 55 ? 1 + env.nextInt(5) : what < 85 ? 7 + env.nextInt(8) : 4 + env.nextInt(5);
                boolean crit = what >= 85 || env.nextInt(6) == 0;
                boolean q = BerserkTracker.qualifies(dmg, crit, s);
                int hitsBefore = t.hits();
                int rollsBefore = t.rolls();
                int doubleBefore = rng.doubleDraws;
                BerserkTracker.Result r = t.onPlayerHit(P, dmg, crit, true, 0.25F, now, s, rng);
                if (!q) { if (r != BerserkTracker.Result.IGNORED || t.hits() != hitsBefore || rng.doubleDraws != doubleBefore) invariantBreaks++; continue; }
                totalQualifying++;
                if (hitsBefore == 0 && t.hits() == 0 && r == BerserkTracker.Result.COUNTED) invariantBreaks++;
                if (r == BerserkTracker.Result.COUNTED) {
                    if (rng.doubleDraws != doubleBefore) oneRollPerStreak = false;     // a roll on a hit below the threshold
                } else {
                    if (rng.doubleDraws != doubleBefore + 1 || t.rolls() != rollsBefore + 1) oneRollPerStreak = false;
                    if (hitsBefore + 1 < s.hitsMin) noRollBeforeMin = false;
                    if (hitsBefore + 1 > s.hitsMax) rollAtThreshold = false;
                    if (t.hits() != 0) orderOk = false;
                    if (r == BerserkTracker.Result.ACTIVATE) { active = true; activations++; }
                }
            }
        }
        check(invariantBreaks == 0, "ignored (low damage) hits never changed the counter and never drew a roll");
        check(oneRollPerStreak, "a roll was drawn only on the hit that reached the threshold, and exactly one");
        check(noRollBeforeMin && rollAtThreshold, "no roll with fewer than 5 or more than 7 hits in the streak");
        check(orderOk, "the counter is empty again right after every roll");
        System.out.printf("  %,d fights, %,d reached an activation, %,d qualifying hits in total%n", fights, activations, totalQualifying);
    }

    /** average number of qualifying hits until the activation: 10 streaks on average x 6 hits = 60 */
    static void expectedHits() {
        System.out.println("== qualifying hits needed on average");
        BerserkTracker.Settings s = settings();
        Rnd rng = new Rnd(31337);
        long fights = 200_000, hits = 0;
        for (long f = 0; f < fights; f++) {
            BerserkTracker t = tracking(s);
            long now = 0;
            BerserkTracker.Result r;
            do { r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, now++, s, rng); hits++; if (now % 300 == 0) t.tick(now, P, true, 0.2F, s); } while (r != BerserkTracker.Result.ACTIVATE);
        }
        double mean = hits / (double) fights;
        check(Math.abs(mean - 60.0) < 0.6, String.format("mean qualifying hits until activation %.2f (expected 10 streaks x 6 hits = 60)", mean));
    }

    /** the two feature rolls: independent of each other and of the activation roll */
    static void features() {
        System.out.println("== red eyes 50 %, head shake 25 %, independent");
        // extremes
        Script z = new Script(); z.doubles.add(0.0); z.doubles.add(0.0);
        check(BerserkTracker.rollFeatures(z, 0.0, 0.0) == 0, "chance 0 / 0 -> no feature (draw 0.0 is not < 0.0)");
        Script one = new Script(); one.doubles.add(0.9999999); one.doubles.add(0.9999999);
        check(BerserkTracker.rollFeatures(one, 1.0, 1.0) == 3, "chance 1 / 1 -> both features");
        Script sc = new Script(); sc.doubles.add(0.49); sc.doubles.add(0.26);
        check(BerserkTracker.rollFeatures(sc, 0.5, 0.25) == BerserkTracker.FEATURE_RED_EYES, "draws 0.49 / 0.26 with 50 % / 25 % -> red eyes only");
        Script sc2 = new Script(); sc2.doubles.add(0.51); sc2.doubles.add(0.24);
        check(BerserkTracker.rollFeatures(sc2, 0.5, 0.25) == BerserkTracker.FEATURE_HEAD_SHAKE, "draws 0.51 / 0.24 -> head shake only (each roll has its own draw)");
        check(sc.doubleDraws == 2, "two separate draws");

        // the whole chain as the server does it: activation roll, then (on success) the two feature rolls from the same source
        BerserkTracker.Settings s = settings();
        Rnd rng = new Rnd(8675309);
        long activations = 0, red = 0, shake = 0, both = 0, redNoAct = 0, redAct = 0, plainAct = 0, plainTotal = 0;
        long target = 400_000;
        int[][] table = new int[2][2];
        while (activations < target) {
            BerserkTracker t = tracking(s);
            long now = 0;
            BerserkTracker.Result r;
            do { r = t.onPlayerHit(P, HEAVY, false, true, 0.2F, now++, s, rng); } while (r == BerserkTracker.Result.COUNTED);
            if (r != BerserkTracker.Result.ACTIVATE) continue;
            activations++;
            int f = BerserkTracker.rollFeatures(rng, 0.50, 0.25);
            boolean rd = (f & BerserkTracker.FEATURE_RED_EYES) != 0, sh = (f & BerserkTracker.FEATURE_HEAD_SHAKE) != 0;
            if (rd) red++;
            if (sh) shake++;
            if (rd && sh) both++;
            table[rd ? 1 : 0][sh ? 1 : 0]++;
        }
        double n = activations;
        double pr = red / n, ps = shake / n, pb = both / n;
        check(Math.abs(pr - 0.50) < 5 * Math.sqrt(0.25 / n), String.format("red eyes in %,d activations: %.3f%% (expected 50%%)", activations, pr * 100));
        check(Math.abs(ps - 0.25) < 5 * Math.sqrt(0.1875 / n), String.format("head shake: %.3f%% (expected 25%%)", ps * 100));
        check(Math.abs(pb - 0.125) < 5 * Math.sqrt(0.125 * 0.875 / n), String.format("both together: %.3f%% (independent => 12.5%%)", pb * 100));
        // chi-square of independence (1 dof; 10.83 = p 0.001)
        double chi = 0;
        for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
            double rowA = table[a][0] + table[a][1], colB = table[0][b] + table[1][b];
            double e = rowA * colB / n;
            chi += (table[a][b] - e) * (table[a][b] - e) / e;
        }
        check(chi < 10.83, String.format("chi-square test of independence red eyes x head shake: %.2f (< 10.83)", chi));

        // independence of the activation roll: among streaks that fail the roll, the next feature draws are still 50 / 25 (same stream, drawn afterwards anyway)
        Rnd rng2 = new Rnd(1234567);
        long m = 3_000_000, act = 0, actRed = 0, noActRed = 0, noAct = 0;
        for (long i = 0; i < m; i++) {
            boolean a = rng2.nextDouble() < 0.10;
            int f = BerserkTracker.rollFeatures(rng2, 0.50, 0.25);
            boolean rd = (f & 1) != 0;
            if (a) { act++; if (rd) actRed++; } else { noAct++; if (rd) noActRed++; }
        }
        double d = actRed / (double) act - noActRed / (double) noAct;
        check(Math.abs(d) < 5 * Math.sqrt(0.25 / act + 0.25 / noAct), String.format("P(red | activation roll succeeded) - P(red | failed) = %+.4f (independent => 0)", d));
    }

    static void duration(String file) {
        System.out.println("== the 1.5 s scream");
        check(BerserkState.TRANSFORM.duration == 30 && BerserkScream.TICKS == 30, "the transformation ANIMATION lasts exactly 30 ticks = 30 x 50 ms = " + (BerserkState.TRANSFORM.duration * 50) + " ms");
        check(BerserkState.TRANSFORM.duration == BerserkScream.TICKS, "animation length == length of the scream timeline the animation and screen warp follow (one constant each, equal)");
        if (file != null && new File(file).isFile()) {
            try {
                Process p = new ProcessBuilder("ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "default=nw=1:nk=1", file).redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes()).trim();
                p.waitFor();
                double sec = Double.parseDouble(out);
                check(sec >= 1.5, "audio file " + new File(file).getName() + " lasts " + out + " s (ffprobe): the whole scream, longer than the 1.5 s animation, played once");
            } catch (Exception e) {
                System.out.println("  (ffprobe not available: " + e.getMessage() + ")");
            }
        }
    }

    public static void main(String[] args) {
        rules();
        exactTenPercent();
        thresholdDistribution();
        fights();
        expectedHits();
        features();
        duration(args.length > 0 ? args[0] : null);
        System.out.println();
        System.out.println(fails == 0 ? "ALL " + checks + " CHECKS PASSED" : fails + " OF " + checks + " CHECKS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
