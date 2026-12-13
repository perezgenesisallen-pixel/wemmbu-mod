import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.*;

/**
 * Prints stick-figure joints (model px) of the Berserker poses for every state at a list of times; drawn by sheet.py.
 * Usage: BerserkDump [headShake 0|1] > dump.txt     (plain javac, no Minecraft needed)
 */
public class BerserkDump {
    static double[] p(Node n, double x, double y, double z) { return n.point(x, y, z); }

    static void frame(String name, BerserkState st, float t, float speed, float phase, boolean shake, float pitchDeg, float crouch, java.io.PrintStream out) {
        DwellerMotion.In in = new DwellerMotion.In();
        in.berserk = st.id; in.bt = t; in.hunting = true; in.age = 100.0f + t; in.id = 5;
        in.runPhase = phase; in.runSpeed = speed; in.headShake = shake; in.headPitchDeg = pitchDeg; in.crouch = crouch;
        in.limbSwing = 2.0f; in.limbAmount = 0.5f;
        DwellerMotion.Out o = new DwellerMotion.Out();
        DwellerMotion.compute(in, o);
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        Node nA = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
        Node nB = nA.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
        Node head = nB.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
        Node rArm = chest.child(DwellerRig.R_ARM, o.rArmX, o.rArmY, o.rArmZ);
        Node rFore = rArm.child(DwellerRig.ELBOW, o.rElbowX, 0, 0);
        Node rWr = rFore.child(DwellerRig.WRIST, o.rWristX, 0, o.rWristZ);
        Node lArm = chest.child(DwellerRig.L_ARM, o.lArmX, o.lArmY, o.lArmZ);
        Node lFore = lArm.child(DwellerRig.ELBOW, o.lElbowX, 0, 0);
        Node lWr = lFore.child(DwellerRig.WRIST, o.lWristX, 0, o.lWristZ);
        Node rHip = root.child(DwellerRig.R_HIP, o.rHipX, o.rHipY, o.rHipZ);
        Node rKnee = rHip.child(DwellerRig.KNEE, o.rKneeX, 0, 0);
        Node rAnk = rKnee.child(DwellerRig.ANKLE, o.rAnkleX, 0, 0);
        Node lHip = root.child(DwellerRig.L_HIP, o.lHipX, o.lHipY, o.lHipZ);
        Node lKnee = lHip.child(DwellerRig.KNEE, o.lKneeX, 0, 0);
        Node lAnk = lKnee.child(DwellerRig.ANKLE, o.lAnkleX, 0, 0);
        double[][] pts = {
                p(pel, 0, 0, 0), p(chest, 0, 0, 0), p(nA, 0, 0, 0), p(head, 0, 0, 0), p(head, 0, -9, 0),
                p(rArm, 0, 0, 0), p(rFore, 0, 0, 0), p(rWr, 0, 0, 0), p(rWr, 0, 9, 0),
                p(lArm, 0, 0, 0), p(lFore, 0, 0, 0), p(lWr, 0, 0, 0), p(lWr, 0, 9, 0),
                p(rHip, 0, 0, 0), p(rKnee, 0, 0, 0), p(rAnk, 0, 2, 0),
                p(lHip, 0, 0, 0), p(lKnee, 0, 0, 0), p(lAnk, 0, 2, 0),
                p(head, 0, -4.5, -4.0), p(head, 0, 0, -6.0) /* chin/jaw front */};
        StringBuilder sb = new StringBuilder(String.format("%s t=%.1f mouth=%.2f", name, t, o.mouth));
        for (double[] q : pts) sb.append(String.format(" %.2f,%.2f,%.2f", q[0], q[1], q[2]));
        out.println(sb);
    }

    public static void main(String[] a) {
        boolean shake = a.length > 0 && a[0].equals("1");
        java.io.PrintStream out = System.out;
        for (int t : new int[]{0, 4, 8, 12, 15, 20, 25, 29}) frame("TRANSFORM", BerserkState.TRANSFORM, t, 0, 0, shake, 0, 0, out);
        for (float ph : new float[]{0, 0.8f, 1.6f, 2.4f, 3.14f, 3.9f, 4.7f, 5.5f}) frame("CHASE", BerserkState.CHASE, 20, 0.5f, ph, shake, 5, 0, out);
        for (float ph : new float[]{0, 0.8f, 1.6f, 2.4f, 3.14f, 3.9f, 4.7f, 5.5f}) frame("FERAL", BerserkState.FERAL_SPRINT, 20, 0.6f, ph, shake, 5, 0, out);
        for (int t : new int[]{0, 4, 8, 10, 12, 14, 16}) frame("PUNCH", BerserkState.HEAVY_PUNCH, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 5, 10, 14, 16, 17, 18, 22}) frame("SMASH", BerserkState.DOUBLE_SMASH, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 4, 8, 11, 13, 15, 17, 20}) frame("SWING", BerserkState.RAGE_SWING, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 4, 8, 10, 14, 20, 25, 29, 33}) frame("GRAB", BerserkState.GRAB_SLAM, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 8, 14, 19, 21, 22, 24, 30}) frame("POUND", BerserkState.GROUND_POUND, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 5, 9, 11, 13, 15, 17, 22}) frame("LUNGE", BerserkState.RAGE_LUNGE, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 3, 6, 15, 24, 28}) frame("ROAR", BerserkState.RAGE_ROAR, t, 0, 0, shake, 0, 0, out);
        for (int t : new int[]{0, 6, 20, 39}) frame("STARE", BerserkState.STARE, t, 0, 0, shake, 3, 0, out);
        for (int t : new int[]{0, 6, 12}) frame("RECOVER", BerserkState.RECOVERY, t, 0, 0, shake, 3, 0, out);
        for (float c : new float[]{1.0f, 2.0f, 3.0f}) frame("CHASE_CROUCH" + c, BerserkState.CHASE, 20, 0.3f, 1.0f, shake, 5, c, out);
    }
}
