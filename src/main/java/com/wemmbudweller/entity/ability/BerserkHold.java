package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.BerserkMove;
import com.wemmbudweller.entity.berserk.BerserkState;

/**
 * Where the victim of the Grab / Body Slam is held. Pure maths, like the animation itself: the hold point is the middle between
 * the two palms of the very pose the arms are animated with ({@link DwellerMotion} + {@link BerserkPose}), tabulated once for every
 * tick of the move. The server places the victim from this table and the client animates the arms from the pose, so the victim is
 * always exactly where the hands show him - lifted when the arms lift, brought down when the arms come down for the slam.
 *
 * The table is built from the standing pose; a Dweller bent over in a low passage never starts the move (see the controller).
 */
public final class BerserkHold {
    private BerserkHold() {}

    /** A victim is held around the chest: this fraction of his height above his feet. */
    public static final float CHEST = 0.65F;
    /** The lowest a held victim's feet go (just above the floor, so the slam does not push him into it). */
    public static final float MIN_FEET = 0.02F;

    private static final int N = BerserkState.GRAB_SLAM.duration + 3;
    private static final float[] FORWARD = new float[N];
    private static final float[] UP = new float[N];
    private static final int TOP_TICK;

    static {
        DwellerMotion.In in = new DwellerMotion.In();
        DwellerMotion.Out o = new DwellerMotion.Out();
        in.berserk = BerserkState.GRAB_SLAM.id;
        in.hunting = true;
        in.grounded = true;
        in.id = 5;
        for (int t = 0; t < N; t++) {
            in.bt = t;
            in.age = 100.0F + t;
            DwellerMotion.compute(in, o);
            double[] p = palms(o);
            FORWARD[t] = (float) p[0];
            UP[t] = (float) p[1];
        }
        int top = BerserkMove.GRAB_CHECK;
        for (int t = BerserkMove.GRAB_CHECK; t <= BerserkMove.GRAB_SLAM_START; t++) if (UP[t] > UP[top]) top = t;
        TOP_TICK = top;
    }

    /** {forward, up} (blocks, from his feet) of the middle between the two palms. */
    private static double[] palms(DwellerMotion.Out o) {
        Node root = Node.root(o.rootY);
        Node pelvis = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pelvis.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double forward = 0.0D, up = 0.0D;
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            Node arm = chest.child(r ? DwellerRig.R_ARM : DwellerRig.L_ARM, r ? o.rArmX : o.lArmX, r ? o.rArmY : o.lArmY, r ? o.rArmZ : o.lArmZ);
            Node fore = arm.child(DwellerRig.ELBOW, r ? o.rElbowX : o.lElbowX, 0, 0);
            Node wrist = fore.child(DwellerRig.WRIST, r ? o.rWristX : o.lWristX, 0, r ? o.rWristZ : o.lWristZ);
            Node hand = wrist.child(new double[]{0, 0, 0}, 0, r ? o.rHandY : o.lHandY, 0);
            double[] e = DwellerRig.toEntityFrame(hand.point(0, 1.5, 0));
            forward += e[2] * 0.5D;
            up += e[1] * 0.5D;
        }
        return new double[]{forward, up};
    }

    private static float sample(float[] table, float t) {
        float c = Math.max(0.0F, Math.min(t, N - 1.0001F));
        int i = (int) c;
        float f = c - i;
        return table[i] + (table[i + 1] - table[i]) * f;
    }

    /** Blocks in front of his feet (the way he faces) of the point the hands hold, {@code t} ticks into the move. */
    public static float forward(float t) { return sample(FORWARD, t); }

    /** Blocks above his feet of the same point. */
    public static float up(float t) { return sample(UP, t); }

    /** Height above his feet of the held victim's own feet: the hands hold him around the chest. */
    public static float feet(float t, float victimHeight) { return Math.max(MIN_FEET, up(t) - CHEST * victimHeight); }

    /** The tick of the move where the lifted victim is highest. */
    public static int topTick() { return TOP_TICK; }

    /** Forward distance of the point the hands hold at the top of the lift. */
    public static float topForward() { return FORWARD[TOP_TICK]; }

    /**
     * Height of the victim's feet at {@code t}, with the lift scaled to {@code fraction} (1 = the full lift, 0 = he is held at the height
     * where he was grabbed): used where a low ceiling does not leave room for the whole lift.
     */
    public static float scaledFeet(float t, float victimHeight, float fraction) {
        float base = feet(BerserkMove.GRAB_CHECK, victimHeight);
        float h = feet(t, victimHeight);
        return h > base ? base + (h - base) * fraction : h;
    }
}
