import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.*;

/**
 * Offline check that the damage of each Berserker move is where the animation shows it: at the impact tick of every move the fists (both hands, the
 * furthest fingertip) are measured in the entity frame (blocks: left, up, forward from his feet) and compared with the reach the server uses; the Grab hold is
 * compared with the position of the victim's chest; the Rage Swing sweep direction is compared with the side the arms are on.
 */
public class ReachCheck {
    static DwellerMotion.Out pose(BerserkState st, float t) {
        DwellerMotion.In in = new DwellerMotion.In();
        in.berserk = st.id; in.bt = t; in.hunting = true; in.age = 100.0f + t; in.id = 5;
        in.runPhase = 0; in.runSpeed = 0.0f; in.crouch = 0; in.limbSwing = 0; in.limbAmount = 0; in.grounded = true;
        DwellerMotion.Out o = new DwellerMotion.Out();
        DwellerMotion.compute(in, o);
        return o;
    }

    /** {forward, up, left} of the hand centre (palm centre) and of the furthest fingertip in blocks, per side */
    static double[][] hands(DwellerMotion.Out o) {
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double[][] res = new double[4][];
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            Node arm = chest.child(r ? DwellerRig.R_ARM : DwellerRig.L_ARM, r ? o.rArmX : o.lArmX, r ? o.rArmY : o.lArmY, r ? o.rArmZ : o.lArmZ);
            Node fore = arm.child(DwellerRig.ELBOW, r ? o.rElbowX : o.lElbowX, 0, 0);
            Node wrist = fore.child(DwellerRig.WRIST, r ? o.rWristX : o.lWristX, 0, r ? o.rWristZ : o.lWristZ);
            Node hand = wrist.child(new double[]{0, 0, 0}, 0, r ? o.rHandY : o.lHandY, 0);
            double[] palm = DwellerRig.toEntityFrame(hand.point(0, 1.5, 0));
            double bestFwd = -1e9; double[] tip = null;
            float[] fa = r ? o.rFingA : o.lFingA, fb = r ? o.rFingB : o.lFingB;
            for (int i = 0; i < 4; i++) {
                Node a = hand.child(new double[]{DwellerRig.FINGER_X[i], DwellerRig.PALM_BOTTOM, 0}, fa[i], 0, 0);
                Node b = a.child(new double[]{0, DwellerRig.FINGER_A, 0}, fb[i], 0, 0);
                double[] e = DwellerRig.toEntityFrame(b.point(0, DwellerRig.FINGER_B, 0));
                if (e[2] > bestFwd) { bestFwd = e[2]; tip = e; }
            }
            res[side * 2] = new double[]{palm[2], palm[1], palm[0]};
            res[side * 2 + 1] = new double[]{tip[2], tip[1], tip[0]};
        }
        return res;   // right palm, right tip, left palm, left tip  (forward, up, left)
    }

    static double[] chestCentre(DwellerMotion.Out o) {
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double[] e = DwellerRig.toEntityFrame(chest.point(0, -4.5, 0));
        return new double[]{e[2], e[1], e[0]};
    }

    public static void main(String[] a) {
        System.out.println("== fist reach at the impact tick (blocks in front of his feet) vs the range the server uses and the distance the AI starts the move from");
        // {state, impact tick, server range, steps taken before the impact check, step speed}
        Object[][] moves = {
                {BerserkState.HEAVY_PUNCH, BerserkMove.PUNCH_HIT, BerserkMove.PUNCH_RANGE, 3, BerserkMove.PUNCH_STEP},
                {BerserkState.DOUBLE_SMASH, BerserkMove.SMASH_HIT, BerserkMove.SMASH_RANGE, 3, BerserkMove.SMASH_STEP},
                {BerserkState.RAGE_SWING, BerserkMove.SWING_HIT, BerserkMove.SWING_RANGE, 3, BerserkMove.SWING_STEP},
                {BerserkState.GRAB_SLAM, BerserkMove.GRAB_CHECK, BerserkMove.GRAB_RANGE, 6, BerserkMove.GRAB_STEP},
                {BerserkState.RAGE_LUNGE, BerserkMove.LUNGE_HIT, BerserkMove.LUNGE_RANGE, 0, 0.0},
                {BerserkState.GROUND_POUND, BerserkMove.POUND_HIT, BerserkMove.POUND_RADIUS, 0, 0.0},
        };
        for (Object[] m : moves) {
            BerserkState st = (BerserkState) m[0];
            int t = (Integer) m[1];
            double range = (Double) m[2];
            int steps = (Integer) m[3];
            double step = (Double) m[4];
            DwellerMotion.Out o = pose(st, t);
            double[][] h = hands(o);
            double fwdPalm = Math.max(h[0][0], h[2][0]), fwdTip = Math.max(h[1][0], h[3][0]);
            double pickMax = 0;
            for (double d = 0.1; d < 14; d += 0.05) if (BerserkMove.weight(st, d) > 0) pickMax = d;
            double stepped = steps * step;
            // victim (0.6 wide) standing still at the start distance d: his nearest side is d - 0.3 from the start and d - 0.3 - stepped from the feet at the impact
            double hitMax = range + stepped + 0.3;
            System.out.printf("  %-13s impact t=%2d | palms %.2f fingertips %.2f ahead (R tip up %.2f, L tip up %.2f) | server range %.2f = fingertips + %.2f | steps in %.2f | hits a standing victim up to %.2f away, AI starts it up to %.2f%n",
                    st, t, fwdPalm, fwdTip, h[1][1], h[3][1], range, range - fwdTip, stepped, hitMax, pickMax);
        }
        System.out.println("  (the server measures from his feet to the victim's nearest side; the victim is 0.6 wide)");

        System.out.println("== furthest reach of any fingertip inside the strike window (blocks ahead of his feet), per tick");
        Object[][] windows = {
                {BerserkState.HEAVY_PUNCH, 8, 14}, {BerserkState.DOUBLE_SMASH, 14, 20}, {BerserkState.RAGE_SWING, 10, 18}, {BerserkState.RAGE_LUNGE, 10, 18}, {BerserkState.GROUND_POUND, 18, 24},
        };
        for (Object[] w : windows) {
            BerserkState st = (BerserkState) w[0];
            StringBuilder sb = new StringBuilder(String.format("  %-13s", st));
            double best = -9;
            for (int t = (Integer) w[1]; t <= (Integer) w[2]; t++) {
                double[][] h = hands(pose(st, t));
                double reach = Math.max(h[1][0], h[3][0]);
                best = Math.max(best, reach);
                sb.append(String.format(" t%d:%.2f", t, reach));
            }
            System.out.println(sb + String.format("  | max %.2f (impact tick %d)", best, st.impact));
        }

        System.out.println("== grab: hands vs the held victim's chest (blocks), victim 1.8 tall, as BerserkHold places him");
        System.out.println("   t | hands mid fwd,up | victim chest fwd,up | gap | palm spread (left-right) | victim feet");
        double worst = 0; int worstT = 0;
        for (int t = 0; t <= 38; t += 2) {
            DwellerMotion.Out o = pose(BerserkState.GRAB_SLAM, t);
            double[][] h = hands(o);
            double mf = (h[0][0] + h[2][0]) / 2, mu = (h[0][1] + h[2][1]) / 2, ml = (h[0][2] + h[2][2]) / 2;
            double vf = BerserkHold.forward(t), feet = BerserkHold.feet(t, 1.8f), vu = feet + BerserkHold.CHEST * 1.8;
            double gap = Math.hypot(mf - vf, mu - vu);
            double spread = h[2][2] - h[0][2];
            System.out.printf("  %2d | %5.2f, %5.2f    | %5.2f, %5.2f        | %.2f | %.2f | %.2f%n", t, mf, mu, vf, vu, gap, spread, feet);
            if (t >= BerserkMove.GRAB_CHECK + 2 && t <= BerserkMove.GRAB_HIT && gap > worst) { worst = gap; worstT = t; }
        }
        System.out.printf("  worst gap while he holds the victim: %.2f blocks at t=%d (the victim is clamped to the floor in the slam)%n", worst, worstT);
        System.out.printf("  top of the lift: tick %d, held %.2f ahead, victim feet %.2f above his feet (he is 3.9 tall)%n", BerserkHold.topTick(), BerserkHold.topForward(), BerserkHold.feet(BerserkHold.topTick(), 1.8f));

        System.out.println("== rage swing: side of the arms vs the bearing the server hits (right = +)");
        for (int t : new int[]{9, 11, 13, 14, 15, 17, 18}) {
            DwellerMotion.Out o = pose(BerserkState.RAGE_SWING, t);
            double[][] h = hands(o);
            double left = (h[1][2] + h[3][2]) / 2;      // + = to his left
            double bearing = BerserkMove.swingAngle(t);  // + = to his right
            System.out.printf("  t=%2d  fingertips %.2f blocks %s of centre | server sweep bearing %+.2f rad (%s)%n", t, Math.abs(left), left > 0 ? "left" : "right", bearing, bearing > 0 ? "right" : "left");
        }
    }
}
