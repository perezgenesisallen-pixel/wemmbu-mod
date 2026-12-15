import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.*;

import java.lang.reflect.Method;
import java.util.*;

/**
 * Grab / Body Slam fitting and verification (pure Java).
 *
 *  eval   : for every tick of the grab, where are the hands (midpoint of the palms, blocks: forward, up from his feet), where would a 1.8 block victim held by his
 *           chest end up, does that victim's body intersect the Dweller (head, torso, legs), do the hands/forearms intersect his head or torso.
 *  search : coordinate grid search of the keyframe parameters (spine lean, arm pitch, elbow) so the hands reach a target, with the penalties above.
 */
public class GrabFit {
    static final double CHEST = 0.65 * 1.8;      // chest height of the victim above his feet when held by the hands

    static final Method PARAMS, SOLVE;
    static {
        try {
            PARAMS = BerserkPose.class.getDeclaredMethod("params", DwellerMotion.In.class, float[].class);
            SOLVE = BerserkPose.class.getDeclaredMethod("solve", DwellerMotion.In.class, float[].class, DwellerMotion.Out.class);
            PARAMS.setAccessible(true);
            SOLVE.setAccessible(true);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    static final int LEAN = 0, RP = 7, RS = 8, RE = 9, LP = 10, LS = 11, LE = 12;

    static DwellerMotion.In in(float t) {
        DwellerMotion.In in = new DwellerMotion.In();
        in.berserk = BerserkState.GRAB_SLAM.id; in.bt = t; in.hunting = true; in.age = 100.0f + t; in.id = 5;
        in.runPhase = 0; in.runSpeed = 0.0f; in.crouch = 0; in.limbSwing = 0; in.limbAmount = 0; in.grounded = true;
        return in;
    }

    /** the pose of the real pipeline (what the game animates) */
    static DwellerMotion.Out real(float t) {
        DwellerMotion.Out o = new DwellerMotion.Out();
        DwellerMotion.compute(in(t), o);
        return o;
    }

    /** the pose of a hand-made parameter vector (same as BerserkPose.solve + the foot snapping of DwellerMotion.compute) */
    static DwellerMotion.Out fromParams(float[] v, float t) {
        try {
            DwellerMotion.Out o = new DwellerMotion.Out();
            SOLVE.invoke(null, in(t), v, o);
            double low = -1e9;
            Node root = Node.root(0);
            for (int side = 0; side < 2; side++) {
                boolean r = side == 0;
                Node hip = root.child(r ? DwellerRig.R_HIP : DwellerRig.L_HIP, r ? o.rHipX : o.lHipX, r ? o.rHipY : o.lHipY, r ? o.rHipZ : o.lHipZ);
                Node knee = hip.child(DwellerRig.KNEE, r ? o.rKneeX : o.lKneeX, 0, 0);
                Node ankle = knee.child(DwellerRig.ANKLE, r ? o.rAnkleX : o.lAnkleX, 0, 0);
                for (double fx : new double[]{-1.5, 1.5}) for (double fz : new double[]{-5.0, 2.0}) low = Math.max(low, ankle.point(fx, 2.0, fz)[1]);
            }
            o.rootY = (float) Math.max(-10, Math.min(7, DwellerRig.GROUND - low));
            return o;
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    /** {forward, up} of the midpoint of the palms */
    static double[] hands(DwellerMotion.Out o) {
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double f = 0, u = 0;
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            Node arm = chest.child(r ? DwellerRig.R_ARM : DwellerRig.L_ARM, r ? o.rArmX : o.lArmX, r ? o.rArmY : o.lArmY, r ? o.rArmZ : o.lArmZ);
            Node fore = arm.child(DwellerRig.ELBOW, r ? o.rElbowX : o.lElbowX, 0, 0);
            Node wrist = fore.child(DwellerRig.WRIST, r ? o.rWristX : o.lWristX, 0, r ? o.rWristZ : o.lWristZ);
            Node hand = wrist.child(new double[]{0, 0, 0}, 0, r ? o.rHandY : o.lHandY, 0);
            double[] e = DwellerRig.toEntityFrame(hand.point(0, 1.5, 0));
            f += e[2] / 2; u += e[1] / 2;
        }
        return new double[]{f, u};
    }

    /** deepest penetration (px) of the Dweller's body parts into the victim box held at (f, chest height u) */
    static double victimClip(DwellerMotion.Out o, double f, double u, String[] who) {
        double feet = Math.max(0.0, u - CHEST);
        double x0 = -0.3 * 16, x1 = 0.3 * 16, z0 = -(f + 0.3) * 16, z1 = -(f - 0.3) * 16, y0 = DwellerRig.GROUND - (feet + 1.8) * 16, y1 = DwellerRig.GROUND - feet * 16;
        LimbClearance.Body b = LimbClearance.build(o);
        List<LimbClearance.Seg> parts = new ArrayList<>();
        parts.addAll(b.torso); parts.addAll(b.head); parts.addAll(b.legR); parts.addAll(b.legL); parts.addAll(b.upperR); parts.addAll(b.upperL);
        double best = 0;
        Random r = new Random(1);
        for (LimbClearance.Seg s : parts) {
            for (int k = 0; k < s.samples * 2; k++) {
                double[] p = s.sample();
                double d = Math.min(Math.min(p[0] - x0, x1 - p[0]), Math.min(Math.min(p[1] - y0, y1 - p[1]), Math.min(p[2] - z0, z1 - p[2])));
                if (d > best) { best = d; who[0] = s.name; }
            }
        }
        return best;
    }

    /** forearms and hands into his head / torso (px) */
    static double armClip(DwellerMotion.Out o, String[] who) {
        LimbClearance.Body b = LimbClearance.build(o);
        List<LimbClearance.Seg> lower = new ArrayList<>(b.lowerR); lower.addAll(b.lowerL);
        List<LimbClearance.Seg> hard = new ArrayList<>(b.head); hard.addAll(b.torso);
        return LimbClearance.worst(lower, hard, who);
    }

    static void eval(boolean verbose) {
        System.out.println("   t | hands fwd,up | victim chest held by hands | clip victim<->body px | clip arms<->head/torso px | legs gap");
        double worstClip = 0, worstArm = 0;
        for (int t = 0; t <= 38; t += 1) {
            DwellerMotion.Out o = real(t);
            double[] h = hands(o);
            String[] w1 = {"", ""}, w2 = {"", ""};
            double clip = victimClip(o, h[0], h[1], w1);
            double arm = armClip(o, w2);
            if (t >= BerserkMove.GRAB_CHECK) worstClip = Math.max(worstClip, clip);
            worstArm = Math.max(worstArm, arm);
            if (verbose && (t % 2 == 0 || t == BerserkMove.GRAB_CHECK || t == BerserkMove.GRAB_HIT))
                System.out.printf("  %2d | %5.2f, %5.2f | feet %.2f             | %5.2f (%s)        | %5.2f (%s)%n", t, h[0], h[1], Math.max(0, h[1] - CHEST), clip, w1[0], arm, w2[0] + ">" + w2[1]);
        }
        System.out.printf("  worst victim/body clip from the grab on: %.2f px; worst arm clip: %.2f px%n", worstClip, worstArm);
    }

    static final int HIPR = 13, HIPL = 14, KNR = 15, KNL = 16;

    /** grid search for one keyframe including a deep lunge of the legs (q 0..1): hands at (tf, tu) with the victim not clipping the body */
    static void searchLunge(String name, float t, double tf, double tu, float[] base, double leanMax) {
        double bestCost = 1e9; float[] best = null; double[] bestH = null; double bestClip = 0, bestArm = 0; float bestQ = 0;
        for (float q = 0f; q <= 1.001f; q += 0.25f) {
            for (float lean = 0.3f; lean <= leanMax + 1e-4; lean += 0.05f) {
                for (float rp = -2.2f; rp <= -0.4f; rp += 0.05f) {
                    for (float re = -0.8f; re <= 0.01f; re += 0.05f) {
                        float[] v = base.clone();
                        v[LEAN] = lean; v[RP] = rp; v[LP] = rp; v[RE] = re; v[LE] = re;
                        v[HIPR] = base[HIPR] + 0.30f * q; v[HIPL] = base[HIPL] - 0.45f * q; v[KNR] = base[KNR] + 0.50f * q; v[KNL] = base[KNL] + 0.70f * q;
                        DwellerMotion.Out o = fromParams(v, t);
                        double[] h = hands(o);
                        double cost = 6.0 * ((h[0] - tf) * (h[0] - tf) + (h[1] - tu) * (h[1] - tu))
                                + 0.35 * ((lean - base[LEAN]) * (lean - base[LEAN])) + 0.25 * ((rp - base[RP]) * (rp - base[RP])) + 0.1 * (re - base[RE]) * (re - base[RE]) + 0.05 * q;
                        if (cost > bestCost + 3) continue;
                        String[] w = {"", ""};
                        double clip = victimClip(o, h[0], h[1], w), arm = armClip(o, w);
                        cost += 40.0 * Math.max(0, clip - 0.3) + 40.0 * Math.max(0, arm - 0.3);
                        if (cost < bestCost) { bestCost = cost; best = v; bestH = h; bestClip = clip; bestArm = arm; bestQ = q; }
                    }
                }
            }
        }
        System.out.printf("  %s (t=%.0f) target (%.2f, %.2f), lean <= %.2f: LEAN %.2f  RP/LP %.2f  RE/LE %.2f  lunge q %.2f (HIPR %.2f HIPL %.2f KNR %.2f KNL %.2f) -> hands (%.2f, %.2f), victim clip %.2f px, arm clip %.2f px, cost %.3f%n",
                name, t, tf, tu, leanMax, best[LEAN], best[RP], best[RE], bestQ, best[HIPR], best[HIPL], best[KNR], best[KNL], bestH[0], bestH[1], bestClip, bestArm, bestCost);
    }

    /** grid search for one keyframe: hands at (tf, tu) with the victim not clipping the body */
    static void search(String name, float t, double tf, double tu, float[] base, double lo, double hi) {
        double bestCost = 1e9; float[] best = null; double[] bestH = null; double bestClip = 0, bestArm = 0;
        for (float lean = -0.7f; lean <= 1.4f; lean += 0.05f) {
            for (float rp = -3.1f; rp <= -0.2f; rp += 0.05f) {
                for (float re = -1.2f; re <= 0.01f; re += 0.05f) {
                    float[] v = base.clone();
                    v[LEAN] = lean; v[RP] = rp; v[LP] = rp; v[RE] = re; v[LE] = re;
                    DwellerMotion.Out o = fromParams(v, t);
                    double[] h = hands(o);
                    double cost = 6.0 * ((h[0] - tf) * (h[0] - tf) + (h[1] - tu) * (h[1] - tu))
                            + 0.25 * ((lean - base[LEAN]) * (lean - base[LEAN]) + (rp - base[RP]) * (rp - base[RP])) + 0.1 * (re - base[RE]) * (re - base[RE]);
                    if (cost > bestCost + 3) continue;
                    String[] w = {"", ""};
                    double clip = victimClip(o, h[0], h[1], w), arm = armClip(o, w);
                    cost += 40.0 * Math.max(0, clip - 0.3) + 40.0 * Math.max(0, arm - 0.3);
                    if (cost < bestCost) { bestCost = cost; best = v; bestH = h; bestClip = clip; bestArm = arm; }
                }
            }
        }
        System.out.printf("  %s (t=%.0f) target (%.2f, %.2f): LEAN %.2f  RP/LP %.2f  RE/LE %.2f -> hands (%.2f, %.2f), victim clip %.2f px, arm clip %.2f px, cost %.3f%n",
                name, t, tf, tu, best[LEAN], best[RP], best[RE], bestH[0], bestH[1], bestClip, bestArm, bestCost);
    }

    public static void main(String[] a) {
        String mode = a.length > 0 ? a[0] : "eval";
        if (mode.equals("eval")) { eval(true); return; }
        // search: start from the pose parameters of the current grab at the keyframe times
        float[] base = new float[BerserkPose.N];
        try { PARAMS.invoke(null, in(8), base); } catch (Exception e) { throw new RuntimeException(e); }
        search("reach", 8, 2.0, 1.30, base, 0, 0);
        for (double lm : new double[]{1.0, 1.1, 1.2}) searchLunge("reach lunge", 8, 2.0, 1.30, base, lm);
        searchLunge("reach lunge, hands a little higher", 8, 2.0, 1.50, base, 1.1);
        try { PARAMS.invoke(null, in(24), base); } catch (Exception e) { throw new RuntimeException(e); }
        search("lift top", 24, 1.05, 3.50, base, 0, 0);
        search("lift top (lower)", 24, 1.05, 3.20, base, 0, 0);
        try { PARAMS.invoke(null, in(29), base); } catch (Exception e) { throw new RuntimeException(e); }
        search("slam", 29, 1.9, 1.00, base, 0, 0);
    }
}
