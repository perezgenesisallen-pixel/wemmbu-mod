import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;

/** Prints stick-figure joint positions (model px) of the Dweller holding a spear for a list of poses; drawn by pose_sheet.py. */
public class PoseDump {
    static double[] p(Node n, double[] off) { return n.point(off[0], off[1], off[2]); }

    public static void main(String[] a) {
        String[][] poses = {
                {"DIAMOND_THRUST", "-1", "0"}, {"DIAMOND_THRUST", "7", "0.3"}, {"DIAMOND_THRUST", "13", "0.3"},
                {"DIAMOND_DASH", "10", "0.9"}, {"NETHERITE_IMPALE", "-1", "0"}, {"NETHERITE_IMPALE", "17", "0"},
                {"NETHERITE_IMPALE", "25", "0"}, {"DIAMOND_THROW", "8", "0"}, {"NETHERITE_THROW", "13", "0"}, {"SHADOW_DASH", "8", "1"},
        };
        for (String[] ps : poses) {
            SpearMove m = SpearMove.valueOf(ps[0]);
            float t = Float.parseFloat(ps[1]);
            float amt = Float.parseFloat(ps[2]);
            DwellerMotion.Out o = DwellerMotion.spearPose(37.3f, 5, t < 0 ? null : m, m.weapon, t, amt);
            Node root = Node.root(o.rootY);
            Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
            Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
            Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
            Node neckA = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
            Node neckB = neckA.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
            Node head = neckB.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
            Node rArm = chest.child(DwellerRig.R_ARM, o.rArmX, o.rArmY, o.rArmZ);
            Node rFore = rArm.child(DwellerRig.ELBOW, o.rElbowX, 0, 0);
            Node rWrist = rFore.child(DwellerRig.WRIST, o.rWristX, 0, o.rWristZ);
            Node lArm = chest.child(DwellerRig.L_ARM, o.lArmX, o.lArmY, o.lArmZ);
            Node lFore = lArm.child(DwellerRig.ELBOW, o.lElbowX, 0, 0);
            Node lWrist = lFore.child(DwellerRig.WRIST, o.lWristX, 0, o.lWristZ);
            Node rHip = root.child(DwellerRig.R_HIP, o.rHipX, o.rHipY, o.rHipZ);
            Node rKnee = rHip.child(DwellerRig.KNEE, o.rKneeX, 0, 0);
            Node rAnk = rKnee.child(DwellerRig.ANKLE, o.rAnkleX, 0, 0);
            Node lHip = root.child(DwellerRig.L_HIP, o.lHipX, o.lHipY, o.lHipZ);
            Node lKnee = lHip.child(DwellerRig.KNEE, o.lKneeX, 0, 0);
            Node lAnk = lKnee.child(DwellerRig.ANKLE, o.lAnkleX, 0, 0);
            double[][] pts = {
                    p(pel, new double[]{0, 0, 0}), p(chest, new double[]{0, 0, 0}), p(neckA, new double[]{0, 0, 0}), p(head, new double[]{0, 0, 0}), p(head, new double[]{0, -9, 0}),
                    p(rArm, new double[]{0, 0, 0}), p(rFore, new double[]{0, 0, 0}), p(rWrist, new double[]{0, 0, 0}),
                    p(lArm, new double[]{0, 0, 0}), p(lFore, new double[]{0, 0, 0}), p(lWrist, new double[]{0, 0, 0}),
                    p(rHip, new double[]{0, 0, 0}), p(rKnee, new double[]{0, 0, 0}), p(rAnk, new double[]{0, 2, 0}),
                    p(lHip, new double[]{0, 0, 0}), p(lKnee, new double[]{0, 0, 0}), p(lAnk, new double[]{0, 2, 0}),
                    o.spearGrip, o.spearTip, o.spearButt};
            StringBuilder sb = new StringBuilder(ps[0] + " t=" + ps[1] + " amt=" + ps[2] + " bend=" + Math.round(Math.toDegrees(o.wristBend)));
            for (double[] q : pts) sb.append(String.format(" %.2f,%.2f,%.2f", q[0], q[1], q[2]));
            System.out.println(sb);
        }
    }
}
