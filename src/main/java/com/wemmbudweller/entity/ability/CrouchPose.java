package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerMotion.In;
import com.wemmbudweller.entity.ability.DwellerMotion.Out;

/**
 * The posture system's pure maths (no Minecraft classes, so it is unit-tested outside the game).
 *
 * Posture is one continuous number, the <i>depth</i> D: 0 = standing, 1 = crouch, 2 = deep crouch, 3 = crawl. The
 * entity's hit box height, speed and every bone angle are functions of D. The skeleton is NOT scaled: each
 * stage of D is a different set of joint angles (knees fold, hips drop, the spine curves forward, the neck
 * bends, the long arms reach for the floor) and the body parts take turns: when lowering the head leads, then
 * the neck, back, knees and arms follow; when rising the head leads again and the knees unfold last.
 *
 * {@link DwellerMotion} calls {@link #pose} after the standing pose and {@link #floor} once the legs have put
 * the feet on the ground.
 */
public final class CrouchPose {
    private CrouchPose() {}

    /** Hit box height in blocks for D = 0, 1, 2, 3 (the model is about 3.75 blocks tall). */
    public static final float[] HEIGHT = {3.9F, 2.6F, 1.7F, 0.95F};
    /** Movement speed multiplier for D = 0..3. */
    public static final float[] SPEED = {1.0F, 0.72F, 0.52F, 0.36F};
    /** Clear height (blocks) a space must offer for each posture, with a little margin so he never scrapes. */
    public static final float[] NEEDS = {3.95F, 2.65F, 1.75F, 1.0F};
    public static final float MAX_D = 3.0F;

    /**
     * Hit box height (blocks) for a posture depth. The values in between the postures come from measuring the
     * animation offline (the highest point of any bone over both transition directions and all gait phases, plus half
     * a pixel), so the hit box always contains the body; at D = 0, 1, 2, 3 it equals {@link #HEIGHT}.
     */
    private static final float[] HIT = {3.90F, 3.85F, 3.80F, 3.66F, 3.39F, 3.09F, 2.92F, 2.76F, 2.60F, 2.49F, 2.48F, 2.35F, 2.15F, 2.04F, 1.92F, 1.81F, 1.70F, 1.61F,
            1.58F, 1.46F, 1.33F, 1.23F, 1.14F, 1.04F, 0.95F};

    public static float height(float d) {
        float x = Math.max(0.0F, Math.min(MAX_D, d)) * 8.0F;
        int i = Math.min((int) x, HIT.length - 2);
        return HIT[i] + (HIT[i + 1] - HIT[i]) * (x - i);
    }

    public static float speed(float d) { return interp(SPEED, d); }

    private static float interp(float[] t, float d) {
        d = Math.max(0.0F, Math.min(MAX_D, d));
        int i = Math.min((int) d, 2);
        return t[i] + (t[i + 1] - t[i]) * (d - i);
    }

    /** The lowest posture tier (0..3) that fits under a ceiling this many blocks above the floor. */
    public static int tierFor(double clearance) {
        for (int i = 0; i < 3; i++) if (clearance >= NEEDS[i]) return i;
        return 3;
    }

    // ------------------------------------------------------------------------------------------ pose tables
    // channels
    private static final int PEL = 0, WAIST = 1, CHEST = 2, NA = 3, NB = 4, HEAD = 5, HIP = 6, KNEE = 7, ANK = 8, CHZ = 9,
            LARM = 10, LELB = 11, LARMZ = 12, RARM = 13, RELB = 14, RARMZ = 15, SPLAY = 16, N = 17;

    //                         pel    waist  chest  nA     nB     head   hip    knee   ank    chZ    lArm   lElb   lArmZ  rArm   rElb   rArmZ  splay
    public static final float[][] T = {
            null,
            {0.20F, 0.46F, 0.51F, 0.40F, 0.30F, 0.50F, -0.95F, 1.80F, 0.10F, 0.10F, -0.30F, -0.35F, -0.18F, -0.15F, -0.75F, 0.09F, 0.10F},
            {0.35F, 0.63F, 0.63F, 0.35F, 0.25F, 0.40F, -1.35F, 2.45F, 0.05F, 0.12F, -0.75F, -0.45F, -0.30F, -0.60F, -0.70F, 0.02F, 0.22F},
            {0.66F, 0.75F, 0.74F, 0.18F, 0.20F, 0.12F, -1.57F, 2.69F, 0.25F, 0.14F, -1.35F, -0.37F, -0.42F, -0.79F, -0.09F, -0.06F, 0.34F},
    };

    /** gait gains per tier: leg swing, knee lift (chasing), arm swing, + the same when only walking */
    private static final float[][] GAIT = {
            {0.66F, 1.55F, 0.50F},
            {0.40F, 0.70F, 0.30F},
            {0.46F, 0.60F, 0.30F},
            {0.50F, 0.50F, 0.15F},
    };

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private static float lerp(float f, float a, float b) { return a + f * (b - a); }

    private static float smooth(float x) { x = clamp(x, 0.0F, 1.0F); return x * x * (3.0F - 2.0F * x); }

    /** progress of a body part inside one posture step: starts at {@code on} and takes 60% of the step */
    private static float prog(float f, float on) { return smooth((f - on) / 0.6F); }

    private static float sin(float v) { return (float) Math.sin(v); }

    private static float cos(float v) { return (float) Math.cos(v); }

    /** Gait offsets of a posture tier: {hipR, hipL, kneeR, kneeL, lArm, rArm, twist} */
    private static float[] gait(In in, int tier, float s, float c, float amt) {
        boolean hunt = in.hunting;
        float[] g = GAIT[tier];
        float amp = g[0] * amt * (hunt ? 1.0F : 0.7F);
        float lift = g[1] * amt * (hunt ? 1.0F : 0.7F);
        float arm = g[2] * amt * (hunt ? 1.0F : 0.75F);
        float fwdR = Math.max(0.0F, -c), fwdL = Math.max(0.0F, c);
        return new float[]{amp * s, -amp * s, lift * fwdR, lift * fwdL, arm * s, -arm * s, 0.18F * amt * s};
    }

    /** Fills the torso, neck, head, legs, left arm and the weapon arm's crouch target. {@code o} holds the standing pose on entry. */
    static void pose(In in, Out o) {
        float d = clamp(in.crouch, 0.0F, MAX_D);
        int k = Math.max(0, Math.min(2, (int) Math.ceil(d) - 1));
        float f = clamp(d - k, 0.0F, 1.0F);
        float rise = clamp(in.rise, 0.0F, 1.0F);
        // who moves when: lowering = head, neck, back, knees, arms; rising = head, neck, back, arms, knees
        float pHead = prog(f, lerp(rise, 0.00F, 0.40F));
        float pNeck = prog(f, lerp(rise, 0.06F, 0.34F));
        float pBack = prog(f, lerp(rise, 0.16F, 0.22F));
        float pLeg = prog(f, lerp(rise, 0.28F, 0.00F));
        float pArm = prog(f, lerp(rise, 0.34F, 0.12F));
        float amt = clamp(in.limbAmount, 0.0F, 1.0F);
        float age = in.age;
        float standSpine = o.pelX + o.waistX + o.chestX;

        // the stride phase is the same quantised stop-motion one the standing pose uses
        float stride = (float) (Math.floor(in.limbSwing * (in.hunting ? 1.1F : 0.7F) * 3.0F) / 3.0F);
        float ph = stride * 0.95F;
        float s = sin(ph), c = cos(ph);
        float[] gA = k == 0 ? null : gait(in, k, s, c, amt);
        float[] gB = gait(in, k + 1, s, c, amt);

        // strain while the body is being forced down or up: small, nervous jolts
        float strain = sin((float) Math.PI * f);
        float jolt = sin(age * 2.1F) * 0.03F * strain;

        // ---- spine (pelvis, waist, chest)
        o.pelX = mix(k, T, PEL, pBack, o.pelX);
        o.waistX = mix(k, T, WAIST, pBack, o.waistX);
        o.chestX = mix(k, T, CHEST, pBack, o.chestX);
        // breathing and the uneven shoulders keep going while he is bent over
        float breath = sin(age * 0.13F) * 0.035F * pBack;
        o.chestX += breath;
        o.waistX += breath * 0.5F;
        o.chestZ = mix(k, T, CHZ, pBack, o.chestZ) + (sin(age * 0.05F) * 0.05F + jolt * 1.5F) * pBack;
        o.pelZ += sin(age * 0.11F) * 0.02F * pBack;
        o.chestY += gB[6] * pBack * 0.8F;      // the shoulders swing against the hips like an animal crawling
        o.waistY += gB[6] * pBack * 0.5F;

        // ---- neck
        o.neckAX = mix(k, T, NA, pNeck, o.neckAX);
        o.neckBX = mix(k, T, NB, pNeck, o.neckBX);
        o.neckAZ += sin(age * 0.07F + 0.5F) * 0.05F * pNeck;

        // ---- head: tracks the player (body() put the yaw / pitch in), but sits lower and tilts forward
        float spineA = k == 0 ? 0.0F : T[k][PEL] + T[k][WAIST] + T[k][CHEST] + T[k][NA] + T[k][NB];
        float spineB = T[k + 1][PEL] + T[k + 1][WAIST] + T[k + 1][CHEST] + T[k + 1][NA] + T[k + 1][NB];
        float track = in.headPitchDeg * 0.0174533F * 0.5F;
        float headB = T[k + 1][HEAD] - spineB + track;
        float headA = k == 0 ? o.headX : T[k][HEAD] - spineA + track;
        // in between the head follows its own progress, while the spine above already moved a bit
        o.headX = lerp(pHead, headA, headB) - in.notice * 0.55F;
        o.headX += sin(age * 0.09F + 2.0F) * 0.03F * pHead + jolt;
        o.headZ += sin(age * 0.06F) * 0.06F * pHead;

        // ---- legs
        float rHipA = k == 0 ? o.rHipX : T[k][HIP] + gA[0], lHipA = k == 0 ? o.lHipX : T[k][HIP] + gA[1];
        float rKneeA = k == 0 ? o.rKneeX : T[k][KNEE] + gA[2], lKneeA = k == 0 ? o.lKneeX : T[k][KNEE] + gA[3];
        float rHipB = T[k + 1][HIP] + gB[0], lHipB = T[k + 1][HIP] + gB[1];
        float rKneeB = T[k + 1][KNEE] + gB[2], lKneeB = T[k + 1][KNEE] + gB[3];
        o.rHipX = lerp(pLeg, rHipA, rHipB);
        o.lHipX = lerp(pLeg, lHipA, lHipB);
        o.rKneeX = lerp(pLeg, rKneeA, rKneeB) + jolt * 2.0F;
        o.lKneeX = lerp(pLeg, lKneeA, lKneeB) - jolt * 2.0F;
        // flat feet: the ankle cancels the thigh and shin angles
        o.rAnkleX = -(o.rHipX + o.rKneeX) + lerp(pLeg, 0.0F, T[k + 1][ANK]);
        o.lAnkleX = -(o.lHipX + o.lKneeX) + lerp(pLeg, 0.0F, T[k + 1][ANK]);
        float splay = lerp(pLeg, 0.0F, T[k + 1][SPLAY]);
        o.rHipZ += splay;
        o.lHipZ -= splay;

        // ---- left arm (free hand): hangs forward towards the floor, swings against the legs while moving
        float spinePitch = o.pelX + o.waistX + o.chestX;
        float lArmB = T[k + 1][LARM] + gB[4];
        float lElbB = T[k + 1][LELB];
        float lZB = T[k + 1][LARMZ];
        float sway = sin(age * 0.05F + 1.0F) * 0.05F + sin(age * 0.17F) * 0.02F;
        if (k == 0) {
            o.lArmX = lerp(pArm, o.lArmX, lArmB - spinePitch) + sway * pArm;
            o.lElbowX = lerp(pArm, o.lElbowX, lElbB);
            o.lArmZ = lerp(pArm, o.lArmZ, lZB);
        } else {
            o.lArmX = lerp(pArm, T[k][LARM] + gA[4], lArmB) - spinePitch + sway;
            o.lElbowX = lerp(pArm, T[k][LELB], lElbB);
            o.lArmZ = lerp(pArm, T[k][LARMZ], lZB);
        }

        // ---- weapon arm
        float rB = T[k + 1][RARM] + gB[5];
        float eB = T[k + 1][RELB];
        float zB = T[k + 1][RARMZ];
        float rA = k == 0 ? 0.0F : T[k][RARM] + gA[5];
        float eA = k == 0 ? 0.0F : T[k][RELB];
        float zA = k == 0 ? 0.0F : T[k][RARMZ];
        if (in.weapon == Weapon.FLAIL) {
            float w = o.weight;   // an attack keeps its own arm keyframes
            float pitch = k == 0 ? lerp(pArm, o.rArmX + standSpine, rB) : lerp(pArm, rA, rB);
            float elbow = k == 0 ? lerp(pArm, o.rElbowX, eB) : lerp(pArm, eA, eB);
            float roll = k == 0 ? lerp(pArm, o.rArmZ, zB) : lerp(pArm, zA, zB);
            o.rArmX = lerp(w, pitch - spinePitch, o.rArmX);
            o.rElbowX = lerp(w, elbow, o.rElbowX);
            o.rArmZ = lerp(w, roll, o.rArmZ);
            o.crouchArmSet = false;
            // the handle is held out forward and low so the chain can trail along the floor instead of through it
            double[] hd = {0.04, lerp(clamp(d / 3.0F, 0.0F, 1.0F), 0.40F, -0.04F), -0.90};
            double hl = Math.sqrt(hd[0] * hd[0] + hd[1] * hd[1] + hd[2] * hd[2]);
            hd[0] /= hl; hd[1] /= hl; hd[2] /= hl;
            double[] wr = SpearPose.wrist(DwellerMotion.foreRotation(o), hd);
            float keep = (k == 0 ? pArm : 1.0F) * (1.0F - w);
            o.rWristX = lerp(keep, o.rWristX, (float) wr[0]);
            o.rWristZ = lerp(keep, o.rWristZ, (float) wr[1]);
        } else {
            double[] st = SpearPose.A_CARRY;
            float pitch = k == 0 ? lerp(pArm, (float) st[0], rB) : lerp(pArm, rA, rB);
            float elbow = k == 0 ? lerp(pArm, (float) st[2], eB) : lerp(pArm, eA, eB);
            float roll = k == 0 ? lerp(pArm, (float) st[3], zB) : lerp(pArm, zA, zB);
            o.crouchArm[0] = pitch;
            o.crouchArm[1] = 0.0;
            o.crouchArm[2] = elbow;
            o.crouchArm[3] = roll;
            o.crouchArmSet = true;
        }

        // ---- cloth hangs straight down instead of following the bent spine into the floor
        // (weighted by the overall depth, not by one step, so it never restarts when D passes a whole number)
        float cloth = smooth(Math.min(d, 1.0F));
        float tilt = o.pelX;
        o.ragA = lerp(cloth, o.ragA, Math.min(o.ragA, -tilt * 1.05F));
        o.ragB = lerp(cloth, o.ragB, Math.min(o.ragB, -tilt * 1.05F));
        o.cape = lerp(cloth, o.cape, -(o.pelX + o.waistX) * 0.15F);
    }

    private static float mix(int k, float[][] t, int ch, float p, float standing) {
        return lerp(p, k == 0 ? standing : t[k][ch], t[k + 1][ch]);
    }

    /** Lowest and highest point (px above the floor) of one arm, hand and fingers; the model must already have its rootY. */
    static double[] armExtent(Out o, boolean right) {
        DwellerRig.Node root = DwellerRig.Node.root(o.rootY);
        DwellerRig.Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        DwellerRig.Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        DwellerRig.Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        DwellerRig.Node arm = chest.child(right ? DwellerRig.R_ARM : DwellerRig.L_ARM, right ? o.rArmX : o.lArmX, right ? o.rArmY : o.lArmY, right ? o.rArmZ : o.lArmZ);
        DwellerRig.Node fore = arm.child(DwellerRig.ELBOW, right ? o.rElbowX : o.lElbowX, 0, 0);
        DwellerRig.Node wr = fore.child(DwellerRig.WRIST, right ? o.rWristX : o.lWristX, 0, right ? o.rWristZ : o.lWristZ);
        DwellerRig.Node hand = wr.child(new double[]{0, 0, 0}, 0, right ? o.rHandY : o.lHandY, 0);
        double lo = 1e9, hi = -1e9;
        double[][] boxes = {{-1, 0, -1, 2, 11, 2, 0}, {-1, 0, -1, 2, 12, 2, 1}, {-2, 0, -1, 4, 3, 2, 2}};
        DwellerRig.Node[] nodes = {arm, fore, hand};
        for (double[] b : boxes) {
            DwellerRig.Node n = nodes[(int) b[6]];
            for (int c = 0; c < 8; c++) {
                double[] pt = n.point(b[0] + ((c & 1) != 0 ? b[3] : 0), b[1] + ((c & 2) != 0 ? b[4] : 0), b[2] + ((c & 4) != 0 ? b[5] : 0));
                double h = DwellerRig.GROUND - pt[1];
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        }
        for (int i = 0; i < 4; i++) {
            DwellerRig.Node a = hand.child(new double[]{DwellerRig.FINGER_X[i], DwellerRig.PALM_BOTTOM, 0}, (right ? o.rFingA : o.lFingA)[i], 0, 0);
            DwellerRig.Node b = a.child(new double[]{0, DwellerRig.FINGER_A, 0}, (right ? o.rFingB : o.lFingB)[i], 0, 0);
            double[][] pts = {a.point(0, 0, 0), b.point(0, 0, 0), b.point(0, DwellerRig.FINGER_B, 0)};
            for (double[] pt : pts) {
                double h = DwellerRig.GROUND - pt[1];
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        }
        return new double[]{lo, hi};
    }

    /** Lowest height of the knees / shins / thighs and of the head and neck (px above the floor). */
    private static double[] bodyLow(Out o) {
        DwellerRig.Node root = DwellerRig.Node.root(o.rootY);
        double leg = 1e9;
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            DwellerRig.Node hip = root.child(r ? DwellerRig.R_HIP : DwellerRig.L_HIP, r ? o.rHipX : o.lHipX, r ? o.rHipY : o.lHipY, r ? o.rHipZ : o.lHipZ);
            DwellerRig.Node knee = hip.child(DwellerRig.KNEE, r ? o.rKneeX : o.lKneeX, 0, 0);
            double[][] bx = {{-1.5, 0, -1, 3, 12, 2, 0}, {-1, 0, -1, 2, 13, 2, 1}, {-1.5, -1.5, -2.5, 3, 3, 2, 1}};
            for (double[] b : bx) {
                DwellerRig.Node n = b[6] == 0 ? hip : knee;
                for (int c = 0; c < 8; c++)
                    leg = Math.min(leg, DwellerRig.GROUND - n.point(b[0] + ((c & 1) != 0 ? b[3] : 0), b[1] + ((c & 2) != 0 ? b[4] : 0), b[2] + ((c & 4) != 0 ? b[5] : 0))[1]);
            }
        }
        DwellerRig.Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        DwellerRig.Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        DwellerRig.Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        DwellerRig.Node na = chest.child(DwellerRig.NECK_A, o.neckAX, o.neckAY, o.neckAZ);
        DwellerRig.Node nb = na.child(DwellerRig.NECK_B, o.neckBX, o.neckBY, o.neckBZ);
        DwellerRig.Node head = nb.child(DwellerRig.HEAD, o.headX, o.headY, o.headZ);
        double hd = 1e9;
        for (int c = 0; c < 8; c++)
            hd = Math.min(hd, DwellerRig.GROUND - head.point(-4.5 + ((c & 1) != 0 ? 9 : 0), -9.5 + ((c & 2) != 0 ? 10 : 0), -4.5 + ((c & 4) != 0 ? 9 : 0))[1]);
        return new double[]{leg, hd};
    }

    /** The head must not sink into the floor: lift it a little instead (knees may rest on the floor, as when crawling). */
    private static void settleBody(In in, Out o) {
        for (int i = 0; i < 12; i++) {
            double[] low = bodyLow(o);
            boolean fix = false;
            if (low[1] < -0.3) {
                float st = (float) Math.max(0.004, Math.min(0.06, (-0.3 - low[1]) * 0.03));
                o.neckAX -= st;
                o.headX -= st * 0.6F;
                fix = true;
            }
            if (!fix) return;
        }
    }

    /** The posture's nominal hit box height in px (see {@link #HEIGHT}). */
    private static double nominalPx(In in) {
        float d = clamp(in.crouch, 0.0F, MAX_D);
        return interp(HEIGHT, d) * 16.0;
    }

    /**
     * After the legs have settled the model on the floor: every hand keeps a little above the floor and below the
     * ceiling (the arm is raised or lowered until it fits), so crawling hands never sink into the ground or poke into the roof.
     */
    static void floor(In in, Out o) {
        settleBody(in, o);
        double cap = nominalPx(in) - 0.8;
        for (int side = 0; side < 2; side++) {
            boolean right = side == 1;
            if (right && (in.weapon != Weapon.FLAIL || o.weight > 0.01F)) continue;
            // the correction is proportional to how far the hand is in the floor / roof, so it moves smoothly from frame to frame
            for (int i = 0; i < 24; i++) {
                double[] e = armExtent(o, right);
                if (right) {
                    // the flail's handle belongs to this arm: its far end must clear the floor and the roof too
                    DwellerMotion.Fk fk = DwellerMotion.fk(o);
                    double[] end = fk.h2.point(0, 6, 0), grip = fk.weapon.p;
                    double he = DwellerRig.GROUND - end[1], gh = DwellerRig.GROUND - grip[1];
                    e[0] = Math.min(e[0], Math.min(he, gh - 1.5) - 0.6);
                    e[1] = Math.max(e[1], Math.max(he, gh));
                }
                float step;
                if (e[0] < 0.4) step = -(float) Math.max(0.004, Math.min(0.08, (0.4 - e[0]) * 0.03));       // raise: the hand is in the floor
                else if (e[1] > cap && in.crouch > 1.0F) step = (float) Math.max(0.004, Math.min(0.08, (e[1] - cap) * 0.03));   // lower: in the roof
                else break;
                if (right) { o.rArmX += step; o.rElbowX += step * 0.5F; }
                else { o.lArmX += step; o.lElbowX += step * 0.5F; }
            }
        }
    }
}
