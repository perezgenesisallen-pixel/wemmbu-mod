package com.wemmbudweller.entity.anim;

import com.wemmbudweller.entity.anim.AnimVariant.Category;

/**
 * Server-side choice of the animation variants (plain Java, no Minecraft classes; the rules are simulated offline).
 *
 * What it guarantees:
 * <ul>
 *   <li>one variant at a time, so two variants can never fight over the same bones;</li>
 *   <li>a variant only plays in a context it fits ({@link Ctx}): idle variants only while he stands, walk variants only
 *       while he walks, chase variants only while he hunts on the move; a hit reaction may interrupt those three but never an attack,
 *       and when the context changes the running variant is cancelled (the client fades it out);</li>
 *   <li>no attack or Berserker context ever gets a variant, so nothing here can move a bone during an attack;</li>
 *   <li>a variant is not repeated while one of the last two of its category is still in memory, and each variant has its own cooldown;</li>
 *   <li>a random gap between variants of the same category, longer for idle than for walking.</li>
 * </ul>
 */
public final class VariantSelector {
    /** What he is doing right now (decided by the caller from the real entity state). */
    public enum Ctx {
        /** nothing may play: attacking, Berserker, crouching, vanished, switching weapon ... */
        BUSY,
        /** standing still, not hunting */
        IDLE,
        /** moving, not hunting */
        WALK,
        /** hunting and moving */
        CHASE,
        /** hunting but standing (waiting at a gap, next to the player): hit reactions only */
        HUNT_STILL
    }

    public interface Rng { int nextInt(int bound); }

    /** Flags a caller can pass: variants that would break the current performance are left out. */
    public static final int NO_LOOK_AROUND = 1;

    private AnimVariant current = AnimVariant.NONE;
    private long since = -1000L, endsAt = -1000L;
    private final long[] cooldownUntil = new long[AnimVariant.values().length];
    private final long[] gapUntil = new long[Category.values().length];
    private final AnimVariant[][] history = new AnimVariant[Category.values().length][2];
    private long hurtLockUntil = -1000L;
    /** set whenever the current variant changed (started, ended or cancelled) since the caller last cleared it */
    private boolean changed;

    public AnimVariant current() { return current; }

    public long since() { return since; }

    public boolean consumeChanged() {
        boolean c = changed;
        changed = false;
        return c;
    }

    public void reset(long now) {
        if (current != AnimVariant.NONE) changed = true;
        current = AnimVariant.NONE;
        for (int i = 0; i < gapUntil.length; i++) gapUntil[i] = now + 20;
    }

    /** True when {@code v} fits the context. */
    public static boolean fits(AnimVariant v, Ctx ctx) {
        return switch (v.category) {
            case IDLE -> ctx == Ctx.IDLE;
            case WALK -> ctx == Ctx.WALK;
            case CHASE -> ctx == Ctx.CHASE;
            case REACT -> true;
            case HURT -> ctx == Ctx.IDLE || ctx == Ctx.WALK || ctx == Ctx.CHASE || ctx == Ctx.HUNT_STILL;
            case NONE -> true;
        };
    }

    private static Category categoryFor(Ctx ctx) {
        return switch (ctx) {
            case IDLE -> Category.IDLE;
            case WALK -> Category.WALK;
            case CHASE -> Category.CHASE;
            default -> Category.NONE;
        };
    }

    /** One server tick. {@code now} is the world game time; {@code allowStart} is false until he has been standing / walking steadily for a moment. Call {@link #consumeChanged()} afterwards. */
    public void tick(long now, Ctx ctx, boolean allowStart, int flags, Rng rnd) {
        if (current != AnimVariant.NONE) {
            if (!fits(current, ctx)) {
                finish(now, rnd, true);
                return;
            }
            if (now >= endsAt) finish(now, rnd, false);
            return;
        }
        Category cat = categoryFor(ctx);
        if (!allowStart || cat == Category.NONE || now < gapUntil[cat.ordinal()]) return;
        AnimVariant pick = choose(cat, now, flags, rnd, false);
        if (pick != AnimVariant.NONE) start(pick, now);
    }

    /**
     * A hit landed. Returns the reaction that started, or NONE. Rules: only in a context that allows reactions, not within 14 ticks of the last
     * reaction, and while a reaction is still in its first part it is left alone (so a flurry of hits does not restart it every tick).
     * Big hits prefer the heavy reactions, small hits the twitches.
     */
    public AnimVariant hurt(long now, Ctx ctx, float damage, int flags, Rng rnd) {
        if (!fits(AnimVariant.HURT_RECOIL, ctx)) return AnimVariant.NONE;
        if (now < hurtLockUntil) return AnimVariant.NONE;
        if ((current.category == Category.HURT || current.category == Category.REACT) && now - since < current.duration * 0.6F) return AnimVariant.NONE;
        AnimVariant pick = chooseHurt(now, damage, rnd);
        if (pick == AnimVariant.NONE) return AnimVariant.NONE;
        if (current != AnimVariant.NONE) { current = AnimVariant.NONE; }   // the old variant is replaced; the client cross-fades
        start(pick, now);
        hurtLockUntil = now + 14;
        return pick;
    }

    /** Starts a hostile reaction right now (replacing whatever plays; the client cross-fades). Used by the mob-retaliation controller. */
    public void force(long now, AnimVariant v) {
        if (current != AnimVariant.NONE) current = AnimVariant.NONE;
        start(v, now);
    }

    private void start(AnimVariant v, long now) {
        current = v;
        since = now;
        endsAt = now + v.duration;
        cooldownUntil[v.ordinal()] = now + v.duration + v.cooldown;
        AnimVariant[] h = history[v.category.ordinal()];
        h[1] = h[0];
        h[0] = v;
        changed = true;
    }

    private void finish(long now, Rng rnd, boolean cancelled) {
        Category cat = current.category;
        current = AnimVariant.NONE;
        changed = true;
        int gap = switch (cat) {
            case IDLE -> 50 + rnd.nextInt(130);
            case WALK -> cancelled ? 20 : 4 + rnd.nextInt(40);
            case CHASE -> cancelled ? 20 : 16 + rnd.nextInt(50);
            default -> 10;
        };
        gapUntil[cat.ordinal()] = now + gap;
        // a reaction ends in the context he is in: the other categories wait a moment before they start something else
        if (cat == Category.HURT) for (Category c : new Category[]{Category.IDLE, Category.WALK, Category.CHASE}) gapUntil[c.ordinal()] = Math.max(gapUntil[c.ordinal()], now + 24 + rnd.nextInt(30));
    }

    private AnimVariant choose(Category cat, long now, int flags, Rng rnd, boolean ignoreHistory) {
        AnimVariant[] h = history[cat.ordinal()];
        int total = 0;
        for (AnimVariant v : AnimVariant.values()) {
            if (eligible(v, cat, now, flags) && (ignoreHistory || (v != h[0] && v != h[1]))) total += v.weight;
        }
        if (total <= 0) return ignoreHistory ? AnimVariant.NONE : choose(cat, now, flags, rnd, true);
        int r = rnd.nextInt(total);
        for (AnimVariant v : AnimVariant.values()) {
            if (eligible(v, cat, now, flags) && (ignoreHistory || (v != h[0] && v != h[1])) && (r -= v.weight) < 0) return v;
        }
        return AnimVariant.NONE;
    }

    private boolean eligible(AnimVariant v, Category cat, long now, int flags) {
        if (v.category != cat || v == AnimVariant.NONE || cooldownUntil[v.ordinal()] > now) return false;
        return !(v == AnimVariant.IDLE_LOOK_AROUND && (flags & NO_LOOK_AROUND) != 0);
    }

    private AnimVariant chooseHurt(long now, float damage, Rng rnd) {
        AnimVariant[] h = history[Category.HURT.ordinal()];
        boolean big = damage >= 8.0F;
        int total = 0;
        int[] w = new int[AnimVariant.values().length];
        for (AnimVariant v : AnimVariant.values()) {
            if (v.category != Category.HURT) continue;
            if (v == h[0] || v == h[1]) continue;
            int weight = v.weight;
            boolean heavy = v == AnimVariant.HURT_RECOIL || v == AnimVariant.HURT_STAGGER || v == AnimVariant.HURT_LEAN;
            weight = big == heavy ? weight * 3 : weight;
            w[v.ordinal()] = weight;
            total += weight;
        }
        if (total <= 0) return AnimVariant.NONE;
        int r = rnd.nextInt(total);
        for (AnimVariant v : AnimVariant.values()) {
            if (w[v.ordinal()] > 0 && (r -= w[v.ordinal()]) < 0) return v;
        }
        return AnimVariant.NONE;
    }
}
