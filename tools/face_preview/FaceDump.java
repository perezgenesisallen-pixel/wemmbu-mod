import com.wemmbudweller.client.face.*;
import java.io.*;
import java.util.*;

public class FaceDump {
    static final long ID = 4242;
    static final double BASE = 100000.0;

    interface Sc { void at(int k, FaceMotion.In in); }

    static PrintWriter out;

    static void run(String name, Sc sc, int[] frames, int warm) {
        FaceMotion fm = new FaceMotion();
        FaceGeometry geo = new FaceGeometry();
        int last = frames[frames.length - 1];
        int fi = 0;
        for (int k = -warm; k <= last; k++) {
            FaceMotion.In in = new FaceMotion.In();
            in.id = ID; in.now = BASE + k; in.playerNear = true; in.gazeYawDeg = 18; in.gazePitchDeg = -4;
            sc.at(k, in);
            FaceMotion.Face f = fm.update(in);
            if (k == frames[fi]) {
                geo.build(f, in.now, ID, false);
                out.println("FRAME " + name + " k=" + k + String.format(Locale.ROOT, " grin=%.2f open=%.2f corrupt=%.2f glow=%.2f black=%.2f var=%d dist=%.2f blinkR=%.2f blinkL=%.2f gl=%.2f dark=%.2f rage=%.2f red=%.2f mouth=%.2f jd=%.2f jw=%.2f", f.grin, f.open, f.corrupt, f.glow, f.black, f.variant, f.distort, f.blinkR, f.blinkL, f.glitch, f.darken, f.rage, f.red, f.mouthStretch, f.jawDrop, f.jawWidth));
                for (int i = 0; i < geo.n; i++)
                    out.println(String.format(Locale.ROOT, "R %d %.3f %.3f %.3f %.3f %.3f %.3f %.3f %.3f %.5f %.5f %.5f %.5f", geo.kind[i], geo.x0[i], geo.y0[i], geo.x1[i], geo.y1[i], geo.cr[i], geo.cg[i], geo.cb[i], geo.ca[i], geo.u0[i], geo.v0[i], geo.u1[i], geo.v1[i]));
                out.println("END");
                fi++;
                if (fi >= frames.length) break;
            }
        }
    }

    public static void main(String[] a) throws Exception {
        out = new PrintWriter(new FileWriter(a[0]));
        // idle (hiding)
        run("idle", (k, in) -> { in.state = FaceMotion.HIDING; in.sinceState = 500 + k; }, new int[]{0, 40}, 200);
        // stalking
        run("stalking", (k, in) -> { in.state = FaceMotion.STALKING; in.sinceState = 400 + k; }, new int[]{0, 60}, 300);
        // watching: grin slowly widening (since state start)
        run("watching", (k, in) -> { in.state = FaceMotion.WATCHING; in.sinceState = k; }, new int[]{0, 300, 600, 900, 1200}, 5);
        // hunting awakening
        run("hunting", (k, in) -> { in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = k; in.sinceHunt = k; }, new int[]{5, 40, 70, 100, 140, 300, 1200}, 0);
        // attacking: forward swing at tick 10, impact 13
        run("attack", (k, in) -> { in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = 500 + k; in.sinceHunt = 500 + k;
            in.swings = new int[]{10}; in.impacts = new int[]{13}; in.atk = (k >= 0 && k < 31) ? k : -1; }, new int[]{-1, 6, 12, 18, 30, 50, 120}, 300);
        // despawn fade
        run("despawn", (k, in) -> { in.state = FaceMotion.STALKING; in.sinceState = 800 + k; in.fade = Math.min(1f, k / 60f); }, new int[]{0, 30, 60}, 300);
        // find a blackout, a blink and a glitch in world time
        {
            FaceMotion fm = new FaceMotion();
            int kb = -1, kv = -1, kk = -1;
            for (int k = 0; k < 60000 && (kb < 0 || kk < 0); k++) {
                FaceMotion.In in = new FaceMotion.In(); in.id = ID; in.now = BASE + k; in.state = FaceMotion.WATCHING; in.sinceState = 300 + k % 900;
                FaceMotion.Face f = fm.update(in);
                if (kb < 0 && f.black > 0.99F) kb = k;
                if (kk < 0 && f.blinkR > 0.95F && f.blinkL > 0.95F) kk = k;
            }
            System.out.println("blackout at k=" + kb + " blink at k=" + kk);
            final int B = kb, K = kk;
            run("blackout", (k, in) -> { in.state = FaceMotion.WATCHING; in.sinceState = 300 + (B + k) % 900; in.now = BASE + B + k; }, new int[]{-30, -8, 0, 20, 45, 120}, 600);
            run("blink", (k, in) -> { in.state = FaceMotion.WATCHING; in.sinceState = 300; in.now = BASE + K + k; }, new int[]{-6, -2, 0, 2, 6}, 100);
            run("glitch", (k, in) -> { in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = 900; in.sinceHunt = 900; in.glitch = true; }, new int[]{0, 2, 4}, 100);
        }
        berserk();
        out.close();
    }

    // ---- Berserker Fury Mode: the rage face, red eyes (50% roll) and the screaming mouth over the course of the 1.5 s scream and the chase
    static float mouthOfTransform(int t) {
        float sec = t / 20.0F;
        float loud = com.wemmbudweller.entity.berserk.BerserkScream.smoothLoudness(sec);
        float peak = (float) Math.exp(-Math.pow((sec - com.wemmbudweller.entity.berserk.BerserkScream.PEAK_SECONDS) / 0.18F, 2.0));
        return Math.max(0.0F, Math.min(1.35F, 0.10F + 1.0F * loud + 0.30F * peak));
    }

    static void berserk() {
        for (boolean red : new boolean[]{false, true}) {
            String tag = red ? "berserk_red" : "berserk";
            // normal hunting face first (k < 0), then the scream starts at k = 0
            run(tag + "_scream", (k, in) -> {
                in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = 900 + k; in.sinceHunt = 900 + k;
                if (k >= 0) { in.rage = 1.0F; in.mouth = k < 30 ? mouthOfTransform(k) : 1.0F; in.redEyes = red; }
            }, new int[]{-1, 2, 6, 10, 14, 18, 24, 29, 45}, 300);
        }
        // the other mouth sizes in the red-eyed face (full width run, extreme roar, stare slit, recovery pant, no clearance left for the jaw)
        float[] mouths = {0.12F, 0.55F, 1.0F, 1.35F};
        for (int i = 0; i < mouths.length; i++) {
            final float m = mouths[i];
            run("berserk_mouth" + m, (k, in) -> {
                in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = 900 + k; in.sinceHunt = 900 + k;
                in.rage = 1.0F; in.mouth = m; in.redEyes = true;
            }, new int[]{60}, 0);
        }
        run("berserk_reach0.4", (k, in) -> {
            in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = 900 + k; in.sinceHunt = 900 + k;
            in.rage = 1.0F; in.mouth = 1.35F; in.redEyes = false; in.mouthReach = 0.4F; in.jawReach = 0.4F;
        }, new int[]{60}, 0);
        // the mode ends: the normal face comes back
        run("berserk_end", (k, in) -> {
            in.state = FaceMotion.HUNTING; in.hunting = true; in.sinceState = 900 + k; in.sinceHunt = 900 + k;
            if (k < 0) { in.rage = 1.0F; in.mouth = 1.0F; in.redEyes = true; }
        }, new int[]{-1, 3, 8, 14, 24, 40, 70}, 200);
    }
}
