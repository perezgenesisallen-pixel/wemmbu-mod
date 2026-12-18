import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;

/** Offline checks of the fishing-rod poses (no Minecraft): finite numbers, angle limits, per-tick continuity, blends between phases, head height, rod tip placement. */
public class RodCheck {
    static int fails = 0;
    static void fail(String m) { fails++; System.out.println("FAIL " + m); }

    static float[] vec(DwellerMotion.Out o) {
        return new float[]{o.pelX, o.pelY, o.pelZ, o.waistX, o.waistY, o.waistZ, o.chestX, o.chestY, o.chestZ, o.neckAX, o.neckAY, o.neckAZ, o.neckBX, o.neckBY, o.neckBZ,
                o.headX, o.headY, o.headZ, o.jawX, o.rHipX, o.rHipY, o.rHipZ, o.rKneeX, o.rAnkleX, o.lHipX, o.lHipY, o.lHipZ, o.lKneeX, o.lAnkleX,
                o.rArmX, o.rArmY, o.rArmZ, o.rElbowX, o.rWristX, o.rWristZ, o.lArmX, o.lArmY, o.lArmZ, o.lElbowX, o.lWristX, o.lWristZ};
    }

    static DwellerMotion.In in(int phase, float t, float age, int prev, float prevT, float blend) {
        DwellerMotion.In in = new DwellerMotion.In();
        in.hunting = true;
        in.age = age;
        in.id = 7;
        in.weapon = Weapon.ROD;
        in.rodPhase = phase; in.rodT = t; in.rodPrevPhase = prev; in.rodPrevT = prevT; in.rodBlend = blend;
        return in;
    }

    static DwellerMotion.Out run(DwellerMotion.In i) { DwellerMotion.Out o = new DwellerMotion.Out(); DwellerMotion.compute(i, o); return o; }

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

    static final int[] PHASES = {RodPose.EQUIP, RodPose.CAST, RodPose.WAIT, RodPose.HOOKED, RodPose.REEL, RodPose.MISS, RodPose.RELEASE, RodPose.UNEQUIP};
    static final String[] NAMES = {"EQUIP", "CAST", "WAIT", "HOOKED", "REEL", "MISS", "RELEASE", "UNEQUIP"};

    public static void main(String[] a) {
        double worstStepAll = 0;
        for (int k = 0; k < PHASES.length; k++) {
            int ph = PHASES[k];
            float[] prev = null; double maxStep = 0, maxAngle = 0, maxTop = 0, minTipFwd = 1e9, tipMaxStep = 0;
            double[] prevTip = null;
            for (int t = 0; t <= 140; t++) {
                for (float f = 0; f < 1; f += 0.5f) {
                    DwellerMotion.Out o = run(in(ph, t + f, 200 + t + f, 0, 0, 1));
                    float[] x = vec(o), x0 = vec(run(in(0, 0, 200 + t + f, 0, 0, 1)));
                    float[] d = new float[x.length];
                    for (int i = 0; i < x.length; i++) {
                        if (Float.isNaN(x[i]) || Float.isInfinite(x[i])) fail(NAMES[k] + " NaN at t=" + t + " ch " + i);
                        maxAngle = Math.max(maxAngle, Math.abs(x[i]));
                        d[i] = x[i] - x0[i];                 // what the rod adds on top of the base pose (legs etc. have their own cycles)
                        if (prev != null) maxStep = Math.max(maxStep, Math.abs(d[i] - prev[i]));
                    }
                    for (double v : o.spearTip) if (Double.isNaN(v) || Double.isInfinite(v)) fail(NAMES[k] + " tip NaN t=" + t);
                    if (prevTip != null) {
                        double dd = Math.sqrt(Math.pow(o.spearTip[0] - prevTip[0], 2) + Math.pow(o.spearTip[1] - prevTip[1], 2) + Math.pow(o.spearTip[2] - prevTip[2], 2));
                        tipMaxStep = Math.max(tipMaxStep, dd);
                    }
                    prevTip = o.spearTip.clone();
                    prev = d;
                    maxTop = Math.max(maxTop, headTop(o));
                    minTipFwd = Math.min(minTipFwd, -o.spearTip[2]);   // forward = -z, px
                }
            }
            System.out.printf("%-8s max|angle|=%.2f  max step/half-tick=%.3f rad  tip step=%.1f px  head top=%.2f blocks  tip forward min=%.1f px%n",
                    NAMES[k], maxAngle, maxStep, tipMaxStep, maxTop, minTipFwd);
            if (maxAngle > 3.4) fail(NAMES[k] + " angle too large " + maxAngle);
            if (maxStep > (k == 3 || k == 5 ? 0.38 : 0.30)) fail(NAMES[k] + " step too large " + maxStep);
            if (tipMaxStep > (ph == RodPose.CAST ? 60 : 22)) fail(NAMES[k] + " rod tip jumps " + tipMaxStep + " px");
            if (maxTop > 3.9) fail(NAMES[k] + " head too high " + maxTop);
            worstStepAll = Math.max(worstStepAll, maxStep);
        }

        // blends: leaving phase A for B, the first frame must equal A, and the blend must be smooth
        int[][] pairs = {{RodPose.CAST, RodPose.WAIT}, {RodPose.CAST, RodPose.MISS}, {RodPose.WAIT, RodPose.HOOKED}, {RodPose.WAIT, RodPose.MISS}, {RodPose.HOOKED, RodPose.REEL},
                {RodPose.REEL, RodPose.RELEASE}, {RodPose.RELEASE, RodPose.UNEQUIP}, {RodPose.EQUIP, RodPose.CAST}, {RodPose.MISS, RodPose.UNEQUIP}, {RodPose.HOOKED, RodPose.RELEASE}};
        double worstBlend = 0;
        for (int[] pr : pairs) {
            float endT = 20;
            float[] before = vec(run(in(pr[0], endT, 300, 0, 0, 1)));
            float[] first = vec(run(in(pr[1], 0, 300, pr[0], endT, 0)));
            double jump = 0;
            for (int i = 0; i < before.length; i++) jump = Math.max(jump, Math.abs(before[i] - first[i]));
            float[] f0 = vec(run(in(0, 0, 300, 0, 0, 1)));
            float[] last = new float[first.length];
            for (int i = 0; i < last.length; i++) last[i] = first[i] - f0[i];
            double maxStep = 0;
            for (int s = 1; s <= 14; s++) {
                float blend = Math.min(1, s / 8.0f);
                blend = blend * blend * (3 - 2 * blend);
                float[] x = vec(run(in(pr[1], s, 300 + s, pr[0], endT, blend))), x0 = vec(run(in(0, 0, 300 + s, 0, 0, 1)));
                for (int i = 0; i < x.length; i++) { x[i] -= x0[i]; maxStep = Math.max(maxStep, Math.abs(x[i] - last[i])); }
                last = x;
            }
            System.out.printf("blend %-8s -> %-8s first-frame jump=%.4f rad, max step in blend=%.3f rad%n", NAMES[pr[0] - 1], NAMES[pr[1] - 1], jump, maxStep);
            if (jump > 0.02) fail("blend start jumps " + pr[0] + "->" + pr[1] + " " + jump);
            if (maxStep > 0.60) fail("blend step too big " + pr[0] + "->" + pr[1] + " " + maxStep);
            worstBlend = Math.max(worstBlend, maxStep);
        }

        // geometry sanity: tip is TIP px from the grip, along the arm direction
        for (int ph : PHASES) {
            DwellerMotion.Out o = run(in(ph, 10, 210, 0, 0, 1));
            double d = Math.sqrt(Math.pow(o.spearTip[0] - o.spearGrip[0], 2) + Math.pow(o.spearTip[1] - o.spearGrip[1], 2) + Math.pow(o.spearTip[2] - o.spearGrip[2], 2));
            if (Math.abs(d - RodPose.TIP) > 0.5) fail("tip distance " + d + " in phase " + ph);
        }
        // the rod is always in front of him and above the floor in the working phases
        for (int ph : new int[]{RodPose.CAST, RodPose.WAIT, RodPose.HOOKED, RodPose.REEL, RodPose.MISS}) {
            for (int t = 0; t < 100; t++) {
                DwellerMotion.Out o = run(in(ph, t, 210 + t, 0, 0, 1));
                double[] e = DwellerRig.toEntityFrame(o.spearTip);
                if (e[1] < 0.15) fail("rod tip near/under floor phase " + ph + " t=" + t + " y=" + e[1]);
            }
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILURES");
        if (fails != 0) System.exit(1);
    }
}
