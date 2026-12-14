import com.wemmbudweller.entity.ability.*;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.*;

import java.util.Random;

/**
 * Offline check of the Berserker mouth: for every state, many times, run phases and with the head shake on and off, how much of the full jaw/mouth stretch
 * fits in front of the chest ({@link BerserkFace#reach}), and an independent brute-force check that with that reach neither the jaw nor the painted mouth
 * (random points on/in them) touches the torso or the shoulder plates. Also checks the head box itself against the chest.
 * Usage: FaceClearance      (plain javac, no Minecraft needed)
 */
public class FaceClearance {
    static final Random R = new Random(12345);

    /** independent copy of the obstacle list (chest-local px): torso, both shoulder plates, upper back, spine knot; m > 0 grows them, m < 0 shrinks them */
    static boolean inChest(double[] p, double m) {
        double x = p[0], y = p[1], z = p[2];
        if (x > -3 - m && x < 3 + m && y > -9 - m && y < 0 + m && z > -1.5 - m && z < 1.5 + m) return true;
        if (x > -6 - m && x < -2 + m && y > -9 - m && y < -7 + m && z > -2 - m && z < 2 + m) return true;
        if (x > 1 - m && x < 6 + m && y > -10 - m && y < -8 + m && z > -2 - m && z < 2 + m) return true;
        if (x > -2 - m && x < 2 + m && y > -8 - m && y < -4 + m && z > 1.5 - m && z < 3.5 + m) return true;     // protruding upper back
        return x > 0 - m && x < 1 + m && y > -8.5 - m && y < -6.5 + m && z > 3.5 - m && z < 4.5 + m;           // spine knot
    }

    /** how deep a point is inside the obstacles (px), 0 when outside */
    static double depth(double[] p) {
        double[][] b = {{-3, -9, -1.5, 3, 0, 1.5}, {-6, -9, -2, -2, -7, 2}, {1, -10, -2, 6, -8, 2}, {-2, -8, 1.5, 2, -4, 3.5}, {0, -8.5, 3.5, 1, -6.5, 4.5}};
        double best = 0;
        for (double[] q : b) {
            double d = Math.min(Math.min(Math.min(p[0] - q[0], q[3] - p[0]), Math.min(p[1] - q[1], q[4] - p[1])), Math.min(p[2] - q[2], q[5] - p[2]));
            best = Math.max(best, d);
        }
        return best;
    }

    static DwellerMotion.Out pose(BerserkState st, float t, float speed, float phase, boolean shake, float pitchDeg, int id) {
        DwellerMotion.In in = new DwellerMotion.In();
        in.berserk = st.id; in.bt = t; in.hunting = true; in.age = 100.0f + t * 1.0f + phase * 3.7f; in.id = id;
        in.runPhase = phase; in.runSpeed = speed; in.headShake = shake; in.headPitchDeg = pitchDeg; in.crouch = 0;
        in.limbSwing = 2.0f; in.limbAmount = 0.5f; in.grounded = true;
        DwellerMotion.Out o = new DwellerMotion.Out();
        DwellerMotion.compute(in, o);
        return o;
    }

    public static void main(String[] a) {
        int bad = 0, jbad = 0, headBad = 0;
        double worstHead = 0, worstJaw = 0, worstMouth = 0;
        System.out.println("state          shake  samples  mouth reach min/mean/%full   jaw reach min/mean   head-box hits");
        for (boolean shake : new boolean[]{false, true}) {
            for (BerserkState st : BerserkState.values()) {
                if (st == BerserkState.NONE) continue;
                int n = 0, full = 0, hh = 0;
                double min = 2, sum = 0, jmin = 2, jsum = 0;
                int dur = Math.max(1, st.duration > 0 ? st.duration : 40);
                for (int ti = 0; ti < Math.min(dur, 60); ti++) {
                    for (int ph = 0; ph < 8; ph++) {
                        for (int idv = 0; idv < (shake ? 6 : 1); idv++) {
                            float pitch = (ph % 3 - 1) * 12.0f;     // looking up / level / down at the target
                            DwellerMotion.Out o = pose(st, ti + 0.5f * (ph & 1), 0.3f + 0.1f * ph, ph * 0.8f, shake, pitch, 3 + idv * 17);
                            float r = o.mouthReach;
                            n++; sum += r; min = Math.min(min, r);
                            if (r >= 0.999f) full++;
                            jsum += o.jawReach; jmin = Math.min(jmin, o.jawReach);
                            // chain to the head
                            Node chest = Node.root(0);
                            Node na = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
                            Node nb = na.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
                            Node head = nb.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
                            // head box + crown layer: dense random sample of the volume
                            boolean headHit = false;
                            double hd = 0;
                            for (int k = 0; k < 1500; k++) {
                                double[] p = head.point(-4.5 + 9 * R.nextDouble(), -9.5 + 10 * R.nextDouble(), -4.5 + 9 * R.nextDouble());
                                hd = Math.max(hd, depth(p));
                            }
                            worstHead = Math.max(worstHead, hd);
                            if (hd > 0.5) hh++;
                            // brute-force check of the painted mouth at the reached stretch
                            double halfW = BerserkFace.halfWidth(o.mouthReach), top = BerserkFace.MOUTH_TOP, bottom = top + BerserkFace.mouthLength(o.mouthReach);
                            for (int k = 0; k < 300; k++) {
                                double[] p = head.point((R.nextDouble() * 2 - 1) * halfW, top + (bottom - top) * R.nextDouble(), BerserkFace.FACE_Z);
                                double dd = depth(p);
                                worstMouth = Math.max(worstMouth, dd);
                                if (dd > 0.5) { bad++; break; }
                            }
                            // ... and of the jaw (dropped, narrowed, tilted) at its own reach
                            float js = o.jawReach;
                            double drop = BerserkFace.jawDrop(js), tilt = BerserkFace.jawTilt(js), cs = Math.cos(tilt), sn = Math.sin(tilt), jx = 3.0 * BerserkFace.jawWidth(js);
                            for (int k = 0; k < 600; k++) {
                                double x = (R.nextDouble() * 2 - 1) * jx, ly = 3.0 * R.nextDouble(), lz = -6.0 * R.nextDouble();
                                double y = BerserkFace.JAW_PIVOT_Y + drop + ly * cs - lz * sn, z = BerserkFace.JAW_PIVOT_Z + ly * sn + lz * cs;
                                double dd = depth(head.point(x, y, z));
                                worstJaw = Math.max(worstJaw, dd);
                                if (dd > 0.5) { jbad++; break; }
                            }
                        }
                    }
                }
                headBad += hh;
                System.out.printf("%-14s %-5s %7d   %.2f / %.2f / %3.0f%%          %.2f / %.2f          %d%n", st, shake, n, min, sum / n, 100.0 * full / n, jmin, jsum / n, hh);
            }
        }
        System.out.println("poses deeper than 0.5 px: painted mouth " + bad + ", jaw " + jbad);
        System.out.println("poses where the head box sinks deeper than 0.5 px into the chest: " + headBad);
        System.out.printf("deepest penetration found (px): head %.2f, jaw %.2f, painted mouth %.2f%n", worstHead, worstJaw, worstMouth);
    }
}
