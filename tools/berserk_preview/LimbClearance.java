import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.*;

import java.util.*;

/**
 * Offline check of the Berserker poses for limb clipping (pure Java, no Minecraft): for every state, many times, run phases, crouch values and with the head
 * shake on and off, the model's boxes (the same sizes as WemmbuDwellerModel.createBodyLayer) are placed with the same forward kinematics as the game and
 * random points of one part are tested against the boxes of another. Reports the deepest penetration (px) per state and per pair of body groups, and
 * fails (exit 1) when any pose is deeper than the tolerance.
 *
 * The upper arm is allowed to overlap the shoulder plates (they are pauldrons that sit on top of it by design) and the neck joint overlaps the chest.
 */
public class LimbClearance {
    static final Random R = new Random(2024);
    static final double TOL = 0.5;

    static final class Seg {
        final String name; final Node n; final double[] lo, hi; final int samples;
        Seg(String name, Node n, double lx, double ly, double lz, double hx, double hy, double hz, int samples) {
            this.name = name; this.n = n; this.lo = new double[]{lx, ly, lz}; this.hi = new double[]{hx, hy, hz}; this.samples = samples;
        }
        double[] sample() {
            return n.point(lo[0] + (hi[0] - lo[0]) * R.nextDouble(), lo[1] + (hi[1] - lo[1]) * R.nextDouble(), lo[2] + (hi[2] - lo[2]) * R.nextDouble());
        }
        /** depth (px) of a world point inside this box, <= 0 outside */
        double depth(double[] w) {
            double[] l = DwellerRig.applyInv(n.r, w[0] - n.p[0], w[1] - n.p[1], w[2] - n.p[2]);
            double d = Math.min(l[0] - lo[0], hi[0] - l[0]);
            d = Math.min(d, Math.min(l[1] - lo[1], hi[1] - l[1]));
            return Math.min(d, Math.min(l[2] - lo[2], hi[2] - l[2]));
        }
    }

    static final class Body {
        final List<Seg> torso = new ArrayList<>(), plates = new ArrayList<>(), head = new ArrayList<>(), upperR = new ArrayList<>(), upperL = new ArrayList<>(),
                lowerR = new ArrayList<>(), lowerL = new ArrayList<>(), legR = new ArrayList<>(), legL = new ArrayList<>(),
                legsBelowHip = new ArrayList<>();
    }

    static Body build(DwellerMotion.Out o) {
        Body b = new Body();
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        b.torso.add(new Seg("pelvis", pel, -3, -3, -1.5, 3, 0, 1.5, 30));
        b.torso.add(new Seg("waist", waist, -2.5, -6, -1.5, 2.5, 0, 1.5, 30));
        b.torso.add(new Seg("chest", chest, -3, -9, -1.5, 3, 0, 1.5, 40));
        b.torso.add(new Seg("backlump", chest, -2, -8, 1.5, 2, -4, 3.5, 20));
        b.plates.add(new Seg("plateR", chest, -6, -9, -2, -2, -7, 2, 20));
        b.plates.add(new Seg("plateL", chest, 1, -10, -2, 6, -8, 2, 20));
        Node na = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
        Node nb = na.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
        Node head = nb.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
        b.head.add(new Seg("head", head, -4.5, -9.5, -4.5, 4.5, 0.5, 4.5, 60));
        b.head.add(new Seg("cheek", head, 4, -5, -2, 5.5, -2, 1.5, 10));
        b.head.add(new Seg("skull lump", head, -3.5, -8.5, 4, 0.5, -4.5, 5.5, 10));
        Node jaw = head.child(new double[]{0, -1, 3}, o.jawX, 0, 0);
        b.head.add(new Seg("jaw", jaw, -3, 0, -6, 3, 3, 0, 30));
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            Node arm = chest.child(r ? DwellerRig.R_ARM : DwellerRig.L_ARM, r ? o.rArmX : o.lArmX, r ? o.rArmY : o.lArmY, r ? o.rArmZ : o.lArmZ);
            Node fore = arm.child(DwellerRig.ELBOW, r ? o.rElbowX : o.lElbowX, 0, 0);
            Node wrist = fore.child(DwellerRig.WRIST, r ? o.rWristX : o.lWristX, 0, r ? o.rWristZ : o.lWristZ);
            Node hand = wrist.child(new double[]{0, 0, 0}, 0, r ? o.rHandY : o.lHandY, 0);
            List<Seg> up = r ? b.upperR : b.upperL, low = r ? b.lowerR : b.lowerL;
            up.add(new Seg("upper arm", arm, -1, 0, -1, 1, 11, 1, 30));
            low.add(new Seg("forearm", fore, -1, 0, -1, 1, 12, 1, 30));
            low.add(new Seg("palm", hand, -2, 0, -1, 2, 3, 1, 16));
            float[] fa = r ? o.rFingA : o.lFingA, fb = r ? o.rFingB : o.lFingB;
            for (int i = 0; i < 4; i++) {
                Node a = hand.child(new double[]{DwellerRig.FINGER_X[i], DwellerRig.PALM_BOTTOM, 0}, fa[i], 0, 0);
                Node bb = a.child(new double[]{0, DwellerRig.FINGER_A, 0}, fb[i], 0, 0);
                low.add(new Seg("finger", a, -0.5, 0, -0.5, 0.5, 4, 0.5, 6));
                low.add(new Seg("finger tip", bb, -0.5, 0, -0.5, 0.5, 3, 0.5, 5));
            }
            Node hip = root.child(r ? DwellerRig.R_HIP : DwellerRig.L_HIP, r ? o.rHipX : o.lHipX, r ? o.rHipY : o.lHipY, r ? o.rHipZ : o.lHipZ);
            Node knee = hip.child(DwellerRig.KNEE, r ? o.rKneeX : o.lKneeX, 0, 0);
            Node ankle = knee.child(DwellerRig.ANKLE, r ? o.rAnkleX : o.lAnkleX, 0, 0);
            List<Seg> leg = r ? b.legR : b.legL;
            leg.add(new Seg("thigh", hip, -1.5, 0, -1, 1.5, 12, 1, 30));
            leg.add(new Seg("shin", knee, -1, 0, -1, 1, 13, 1, 30));
            leg.add(new Seg("knee cap", knee, -1.5, -1.5, -2.5, 1.5, 1.5, -0.5, 10));
            leg.add(new Seg("foot", ankle, -1.5, 0, -5, 1.5, 2, 2, 20));
            // for the leg / torso check: the top 2 px of the thigh are the hip joint, which overlaps the pelvis by design (even at rest)
            b.legsBelowHip.add(new Seg("thigh (below the hip joint)", hip, -1.5, 2, -1, 1.5, 12, 1, 30));
            b.legsBelowHip.add(leg.get(leg.size() - 3)); b.legsBelowHip.add(leg.get(leg.size() - 2)); b.legsBelowHip.add(leg.get(leg.size() - 1));
        }
        return b;
    }

    /** deepest penetration of random points of {@code a} into the boxes of {@code b} */
    static double worst(List<Seg> a, List<Seg> b, String[] who) {
        double best = 0;
        for (Seg sa : a) {
            for (int k = 0; k < sa.samples; k++) {
                double[] p = sa.sample();
                for (Seg sb : b) {
                    double d = sb.depth(p);
                    if (d > best) { best = d; who[0] = sa.name; who[1] = sb.name; }
                }
            }
        }
        return best;
    }

    static List<Seg> cat(List<Seg>... l) {
        List<Seg> r = new ArrayList<>();
        for (List<Seg> x : l) r.addAll(x);
        return r;
    }

    static DwellerMotion.Out pose(BerserkState st, float t, float speed, float phase, boolean shake, float pitchDeg, int id, float crouch) {
        DwellerMotion.In in = new DwellerMotion.In();
        in.berserk = st.id; in.bt = t; in.hunting = true; in.age = 100.0f + t + phase * 3.7f; in.id = id;
        in.runPhase = phase; in.runSpeed = speed; in.headShake = shake; in.headPitchDeg = pitchDeg; in.crouch = crouch;
        in.limbSwing = 2.0f; in.limbAmount = 0.5f; in.grounded = true;
        DwellerMotion.Out o = new DwellerMotion.Out();
        DwellerMotion.compute(in, o);
        return o;
    }

    static final String[] GROUPS = {"lower arm / head", "lower arm / torso", "lower arm / plates", "upper arm / head", "upper arm / torso", "R arm / L arm", "leg / torso (below hip)", "leg / leg", "lower arm / leg"};

    public static void main(String[] args) {
        int fails = 0;
        double[][] worstByState = new double[BerserkState.values().length][GROUPS.length];
        String[][] note = new String[BerserkState.values().length][GROUPS.length];
        List<String> deep = new ArrayList<>();
        long poses = 0;
        for (boolean shake : new boolean[]{false, true}) {
            for (BerserkState st : BerserkState.values()) {
                if (st == BerserkState.NONE) continue;
                int dur = Math.max(1, st.duration > 0 ? st.duration : 40);
                for (float crouch : new float[]{0.0f, 1.0f}) {
                    for (int ti = 0; ti < Math.min(dur, 60); ti += (dur > 30 ? 2 : 1)) {
                        for (int ph = 0; ph < 6; ph++) {
                            float pitch = (ph % 3 - 1) * 12.0f;
                            DwellerMotion.Out o = pose(st, ti + 0.5f * (ph & 1), 0.3f + 0.12f * ph, ph * 1.05f, shake, pitch, 3 + ph * 17, crouch);
                            Body b = build(o);
                            poses++;
                            List<Seg> lower = cat(b.lowerR, b.lowerL), upper = cat(b.upperR, b.upperL), legs = cat(b.legR, b.legL);
                            double[] w = new double[GROUPS.length];
                            String[][] who = new String[GROUPS.length][2];
                            for (int g = 0; g < GROUPS.length; g++) who[g] = new String[2];
                            w[0] = worst(lower, b.head, who[0]);
                            w[1] = worst(lower, b.torso, who[1]);
                            w[2] = worst(lower, b.plates, who[2]);
                            w[3] = worst(upper, b.head, who[3]);
                            w[4] = worst(upper, b.torso, who[4]);
                            w[5] = Math.max(worst(cat(b.upperR, b.lowerR), cat(b.upperL, b.lowerL), who[5]), 0);
                            w[6] = worst(b.legsBelowHip, b.torso, who[6]);
                            w[7] = worst(b.legR, b.legL, who[7]);
                            w[8] = worst(lower, legs, who[8]);
                            for (int g = 0; g < GROUPS.length; g++) {
                                if (w[g] > worstByState[st.id][g]) {
                                    worstByState[st.id][g] = w[g];
                                    note[st.id][g] = String.format("%s into %s at t=%d phase=%d shake=%b crouch=%.0f", who[g][0], who[g][1], ti, ph, shake, crouch);
                                }
                                if (w[g] > TOL) {
                                    fails++;
                                    if (deep.size() < 4000) deep.add(String.format("%s %s t=%d ph=%d shake=%b crouch=%.0f : %s into %s, %.2f px", GROUPS[g], st, ti, ph, shake, crouch, who[g][0], who[g][1], w[g]));
                                }
                            }
                        }
                    }
                }
            }
        }
        System.out.println(poses + " poses checked (tolerance " + TOL + " px)");
        System.out.printf("%-14s", "state");
        for (String g : GROUPS) System.out.printf(" %-17s", g);
        System.out.println();
        for (BerserkState st : BerserkState.values()) {
            if (st == BerserkState.NONE) continue;
            System.out.printf("%-14s", st);
            for (int g = 0; g < GROUPS.length; g++) System.out.printf(" %-17s", String.format("%.2f%s", worstByState[st.id][g], worstByState[st.id][g] > TOL ? " !" : ""));
            System.out.println();
        }
        // summary of the deep cases per state/group
        Map<String, Integer> count = new TreeMap<>();
        Map<String, String> example = new TreeMap<>();
        for (String s : deep) {
            String key = s.substring(0, s.indexOf(" t="));
            count.merge(key, 1, Integer::sum);
            example.putIfAbsent(key, s);
        }
        System.out.println(fails == 0 ? "NO POSE DEEPER THAN THE TOLERANCE" : fails + " (pose, group) cases deeper than the tolerance:");
        for (String k : count.keySet()) System.out.println("  " + count.get(k) + "x  e.g. " + example.get(k));
        System.out.println("deepest per state/group with where it happens:");
        for (BerserkState st : BerserkState.values()) {
            if (st == BerserkState.NONE) continue;
            for (int g = 0; g < GROUPS.length; g++) if (worstByState[st.id][g] > TOL) System.out.println("  " + st + " / " + GROUPS[g] + ": " + String.format("%.2f", worstByState[st.id][g]) + " px, " + note[st.id][g]);
        }
        System.exit(fails == 0 ? 0 : 1);
    }
}
