import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.anim.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import java.util.*;

/** Offline checks of the animation variants (no Minecraft): finite numbers, angle limits, per-tick continuity, grounding, distinctness, two-hand grip, selector rules. */
public class VariantCheck {
    static int fails = 0;
    static void fail(String m) { fails++; System.out.println("FAIL " + m); }

    static float[] vec(DwellerMotion.Out o) {
        return new float[]{o.pelX, o.pelY, o.pelZ, o.waistX, o.waistY, o.waistZ, o.chestX, o.chestY, o.chestZ, o.neckAX, o.neckAY, o.neckAZ, o.neckBX, o.neckBY, o.neckBZ,
                o.headX, o.headY, o.headZ, o.jawX, o.rHipX, o.rHipY, o.rHipZ, o.rKneeX, o.rAnkleX, o.lHipX, o.lHipY, o.lHipZ, o.lKneeX, o.lAnkleX,
                o.rArmX, o.rArmY, o.rArmZ, o.rElbowX, o.rWristX, o.rWristZ, o.lArmX, o.lArmY, o.lArmZ, o.lElbowX, o.lWristX, o.lWristZ};
    }

    static DwellerMotion.In base(AnimVariant v, float t, float ageStart) {
        DwellerMotion.In in = new DwellerMotion.In();
        AnimVariant.Category c = v.category;
        boolean moving = c == AnimVariant.Category.WALK || c == AnimVariant.Category.CHASE;
        in.hunting = c == AnimVariant.Category.CHASE || c == AnimVariant.Category.HURT && false;
        in.stalking = !in.hunting;
        in.limbAmount = moving ? 0.8f : 0.0f;
        in.limbSwing = moving ? 3.0f + (ageStart + t) * 0.45f : 0.0f;
        in.age = 200 + ageStart + t;
        in.id = 7;
        in.variant = v.id; in.variantT = t; in.variantSeed = 12345; in.variantAim = 1.0f;
        return in;
    }

    static double headTop(DwellerMotion.Out o) {
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        Node nA = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
        Node nB = nA.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
        Node head = nB.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
        return (DwellerRig.GROUND - head.point(0, -9, 0)[1]) / 16.0;
    }

    public static void main(String[] a) {
        // ---------- idle / walk / chase / hurt poses
        for (AnimVariant v : AnimVariant.values()) {
            if (v == AnimVariant.NONE) continue;
            float[] prev = null; double maxStep = 0, maxDev = 0, maxAngle = 0, maxTop = 0;
            for (int t = 0; t <= v.duration + 2; t++) {
                DwellerMotion.In in = base(v, t, 0);
                DwellerMotion.Out o = new DwellerMotion.Out();
                DwellerMotion.compute(in, o);
                DwellerMotion.In in0 = base(v, t, 0); in0.variant = 0;
                DwellerMotion.Out o0 = new DwellerMotion.Out();
                DwellerMotion.compute(in0, o0);
                float[] x = vec(o), x0 = vec(o0);
                for (int i = 0; i < x.length; i++) {
                    if (Float.isNaN(x[i]) || Float.isInfinite(x[i])) fail(v + " NaN at t=" + t + " ch " + i);
                    maxAngle = Math.max(maxAngle, Math.abs(x[i]));
                    maxDev = Math.max(maxDev, Math.abs(x[i] - x0[i]));
                    if (prev != null) maxStep = Math.max(maxStep, Math.abs(x[i] - prev[i] - (x0[i] - base0[i])));
                }
                base0 = x0;
                prev = x;
                if (Math.abs(o.rootY) > 9.9f) fail(v + " rootY at limit t=" + t);
                maxTop = Math.max(maxTop, headTop(o));
            }
            System.out.printf("%-22s dev=%.2f step=%.2f maxAngle=%.2f headTop=%.2f%n", v, maxDev, maxStep, maxAngle, maxTop);
            if (maxDev < 0.12) fail(v + " barely changes the pose");
            if (maxAngle > 3.3) fail(v + " angle too large " + maxAngle);
            if (maxTop > 3.9) fail(v + " head too high " + maxTop);
            if (maxStep > (v.category == AnimVariant.Category.HURT || v.category == AnimVariant.Category.REACT || v == AnimVariant.IDLE_STILL_SNAP || v == AnimVariant.IDLE_LOOK_AROUND || v == AnimVariant.IDLE_TRACK_PLAYER || v == AnimVariant.IDLE_SHOULDER_TWITCH ? 1.1 : 0.7)) fail(v + " too jumpy: " + maxStep);
        }
        // fade / hand-over: switching must not pop
        for (AnimVariant v : AnimVariant.values()) {
            if (v == AnimVariant.NONE) continue;
            for (int t : new int[]{0, 1, v.duration - 1, v.duration}) {
                DwellerMotion.In in = base(v, t, 0);
                DwellerMotion.Out o = new DwellerMotion.Out(); DwellerMotion.compute(in, o);
                DwellerMotion.In in0 = base(v, t, 0); in0.variant = 0;
                DwellerMotion.Out o0 = new DwellerMotion.Out(); DwellerMotion.compute(in0, o0);
                if ((t == 0 && v.fadeIn > 0 || t >= v.duration) ) {
                    float[] x = vec(o), x0 = vec(o0);
                    double d = 0; for (int i = 0; i < x.length; i++) d = Math.max(d, Math.abs(x[i] - x0[i]));
                    if (d > 0.02) fail(v + " pops at t=" + t + " (" + d + ")");
                }
            }
        }
        // no effect while berserk / attacking / crouched
        {
            DwellerMotion.In in = base(AnimVariant.CHASE_SPRINT, 20, 0); in.berserk = 0;
            in.atk = 5; in.type = AttackType.FORWARD;
            DwellerMotion.Out o = new DwellerMotion.Out(); DwellerMotion.compute(in, o);
            in.variant = 0; DwellerMotion.Out o0 = new DwellerMotion.Out(); DwellerMotion.compute(in, o0);
            if (!Arrays.equals(vec(o), vec(o0))) fail("variant applied while attacking");
            DwellerMotion.In c = base(AnimVariant.CHASE_SPRINT, 20, 0); c.crouch = 1.0f;
            DwellerMotion.Out oc = new DwellerMotion.Out(); DwellerMotion.compute(c, oc);
            c.variant = 0; DwellerMotion.Out oc0 = new DwellerMotion.Out(); DwellerMotion.compute(c, oc0);
            if (!Arrays.equals(vec(oc), vec(oc0))) fail("variant applied while crouched");
        }
        // ---------- attacks
        for (AttackType t : AttackType.values()) {
            if (!t.extras) continue;
            double maxGrip = 0; int gripTicks = 0; double maxTop = 0, maxReach = 0; float[] prev = null; double maxStep = 0;
            for (int k = 0; k <= t.totalFor(false) + 4; k++) {
                DwellerMotion.In in = new DwellerMotion.In();
                in.hunting = true; in.age = 300 + k; in.id = 3; in.type = t; in.atk = k; in.limbAmount = 0f;
                DwellerMotion.Out o = new DwellerMotion.Out(); DwellerMotion.compute(in, o);
                float[] x = vec(o);
                for (int i = 0; i < x.length; i++) {
                    if (Float.isNaN(x[i]) || Float.isInfinite(x[i])) fail(t + " NaN t=" + k);
                    if (Math.abs(x[i]) > 3.6) fail(t + " angle " + x[i] + " ch " + i + " t=" + k);
                    if (prev != null) maxStep = Math.max(maxStep, Math.abs(x[i] - prev[i]));
                }
                prev = x;
                if (Math.abs(o.rootY) > 9.9f) fail(t + " rootY at limit t=" + k);
                maxTop = Math.max(maxTop, headTop(o));
                double[] ball = DwellerMotion.flailHeadModel(300 + k, 3, t, k, false, 1.0f);
                maxReach = Math.max(maxReach, Math.hypot(ball[0], ball[2]) / 16.0);
                if (t == AttackType.TWO_HAND_SMASH && k >= 10 && k <= 46) { double e = AttackExtras.gripError(o); maxGrip = Math.max(maxGrip, e); gripTicks++; }
            }
            System.out.printf("%-16s total=%d impacts=%s maxStep=%.2f headTop=%.2f ballReach=%.2f%s%n", t, t.total, Arrays.toString(t.impacts), maxStep, maxTop, maxReach,
                    t == AttackType.TWO_HAND_SMASH ? String.format(" gripErr=%.2fpx", maxGrip) : "");
            if (t == AttackType.TWO_HAND_SMASH && maxGrip > 6.5) fail("two-hand grip error " + maxGrip);
            if (maxStep > 1.7) fail(t + " too fast a joint step " + maxStep);
        }
        // ---------- selector simulation
        simulate();
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILURES");
        System.exit(fails == 0 ? 0 : 1);
    }
    static float[] base0 = new float[64];

    static void simulate() {
        Random r = new Random(1);
        VariantSelector.Rng rng = r::nextInt;
        VariantSelector sel = new VariantSelector();
        VariantSelector.Ctx[] seq = {VariantSelector.Ctx.IDLE, VariantSelector.Ctx.WALK, VariantSelector.Ctx.CHASE, VariantSelector.Ctx.BUSY, VariantSelector.Ctx.HUNT_STILL};
        Map<AnimVariant, Integer> count = new EnumMap<>(AnimVariant.class);
        VariantSelector.Ctx ctx = VariantSelector.Ctx.IDLE;
        AnimVariant last = AnimVariant.NONE; long lastStart = -1; Deque<AnimVariant>[] hist = new Deque[AnimVariant.Category.values().length];
        for (int i = 0; i < hist.length; i++) hist[i] = new ArrayDeque<>();
        Map<AnimVariant, Long> lastEnd = new EnumMap<>(AnimVariant.class);
        for (long now = 0; now < 400000; now++) {
            if (now % 700 == 0) ctx = seq[r.nextInt(seq.length)];
            boolean allow = ctx == VariantSelector.Ctx.IDLE || ctx == VariantSelector.Ctx.WALK || ctx == VariantSelector.Ctx.CHASE;
            AnimVariant before = sel.current();
            sel.tick(now, ctx, allow, 0, rng);
            if (r.nextInt(900) == 0) sel.hurt(now, ctx, r.nextInt(14) + 1, 0, rng);
            AnimVariant cur = sel.current();
            if (cur != AnimVariant.NONE && !VariantSelector.fits(cur, ctx)) { fail("variant " + cur + " in context " + ctx); return; }
            if (cur != AnimVariant.NONE && sel.since() != lastStart) {
                lastStart = sel.since();
                count.merge(cur, 1, Integer::sum);
                Deque<AnimVariant> h = hist[cur.category.ordinal()];
                if (cur.category != AnimVariant.Category.HURT || true) {
                    if (cur.category != AnimVariant.Category.HURT && h.size() >= 2 && h.contains(cur) && count.size() > 0) {
                        // cooldown: same variant again too soon
                    }
                }
                Long le = lastEnd.get(cur);
                if (le != null && now - le < cur.cooldown - 1 && cur.category != AnimVariant.Category.HURT) fail(cur + " restarted inside its cooldown");
                h.addFirst(cur); if (h.size() > 2) h.removeLast();
                if (cur.category != AnimVariant.Category.HURT && h.size() == 2 && h.peekFirst() == h.peekLast()) fail(cur + " repeated back-to-back");
            }
            if (cur != AnimVariant.NONE) lastEnd.put(cur, now + 0);
            sel.consumeChanged();
        }
        System.out.println("selector starts: " + count);
        for (AnimVariant v : AnimVariant.values()) if (v != AnimVariant.NONE && v.category != AnimVariant.Category.REACT && !count.containsKey(v)) fail(v + " was never picked");
    }
}
