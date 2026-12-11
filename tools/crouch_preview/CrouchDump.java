import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;

/**
 * Prints stick-figure joints (model px) of the Dweller for a list of posture depths (lowering and rising), with the hit box height
 * for that depth; drawn by crouch_sheet.py. Usage: CrouchDump <weapon 0|1|2> > dump.txt
 */
public class CrouchDump {
    static double[] p(Node n, double x, double y, double z) { return n.point(x, y, z); }

    public static void main(String[] a) {
        int weapon = a.length > 0 ? Integer.parseInt(a[0]) : 0;
        float[][] seq = {{0, 0}, {0.3f, 0}, {0.6f, 0}, {1, 0}, {1.4f, 0}, {1.8f, 0}, {2, 0}, {2.4f, 0}, {2.7f, 0}, {3, 0},
                {2.4f, 1}, {1.6f, 1}, {1.0f, 1}, {0.6f, 1}, {0.25f, 1}};
        for (float[] s : seq) {
            DwellerMotion.In in = new DwellerMotion.In();
            in.crouch = s[0]; in.rise = s[1]; in.hunting = true; in.age = 37.3f; in.id = 5; in.weapon = weapon;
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
                    p(rArm, 0, 0, 0), p(rFore, 0, 0, 0), p(rWr, 0, 0, 0),
                    p(lArm, 0, 0, 0), p(lFore, 0, 0, 0), p(lWr, 0, 0, 0),
                    p(rHip, 0, 0, 0), p(rKnee, 0, 0, 0), p(rAnk, 0, 2, 0),
                    p(lHip, 0, 0, 0), p(lKnee, 0, 0, 0), p(lAnk, 0, 2, 0),
                    weapon == 0 ? o.handleEnd : o.spearGrip, weapon == 0 ? o.ballCenter : o.spearTip, weapon == 0 ? o.ballCenter : o.spearButt};
            StringBuilder sb = new StringBuilder(String.format("D=%.2f %s hit=%.2f", s[0], s[1] > 0 ? "rising" : "lowering", CrouchPose.height(s[0])));
            for (double[] q : pts) sb.append(String.format(" %.2f,%.2f,%.2f", q[0], q[1], q[2]));
            System.out.println(sb);
        }
    }
}
