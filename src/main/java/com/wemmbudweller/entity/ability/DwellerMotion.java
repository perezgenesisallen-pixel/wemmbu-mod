package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerRig.Node;

/**
 * All of the Dweller's procedural animation as pure maths (no Minecraft classes, so it can be unit-tested
 * outside the game). The client model copies the {@link Out} angles onto its parts every frame, and the
 * server uses the same function to find where the flail head really is for hit effects.
 *
 * Highlights: stop-motion giant strides with the pelvis snapped to the ground through forward kinematics,
 * a spine that curves forward, a head that moves independently of the torso, fingers that stay curled
 * around the handle, and a chain whose links hang under gravity, trail behind the hand's velocity and
 * fold up instead of clipping through the floor.
 */
public final class DwellerMotion {
    private DwellerMotion() {}

    /** Everything the animation needs to know about the entity. Angles are in degrees where noted. */
    public static final class In {
        public float limbSwing, limbAmount, age, headYawDeg, headPitchDeg;
        public boolean hunting, watching, stalking, glitch, twitch, grounded = true;
        public int id;
        public AttackType type = AttackType.FORWARD;
        /** attack time in ticks (with partial tick) or -1 */
        public float atk = -1.0F;
        public boolean missed;
        /** {@link Weapon}: flail / diamond spear / netherite spear. */
        public int weapon = Weapon.FLAIL;
        /** The spear move being performed (its body timeline is {@link #type}), or null. */
        public SpearMove spearMove;
        /** 0 = spear in hand, 1 = thrown (hand empty), 2 = being recalled (hand reaching). */
        public int away;
        public boolean frenzy;
        /** Posture depth: 0 = standing, 1 = crouch, 2 = deep crouch, 3 = crawl (continuous; see {@link CrouchPose}). */
        public float crouch;
        /** 0 while lowering, 1 while rising (smoothed by the caller): decides which body part leads. */
        public float rise;
        /** 0..1: he has just noticed a low ceiling and is looking up at it before he lowers himself. */
        public float notice;
        /** Berserker Fury Mode: {@link com.wemmbudweller.entity.berserk.BerserkState} id (0 = normal Dweller). */
        public int berserk;
        /** ticks since the Berserker state began (partial tick included) */
        public float bt = -1.0F;
        /** radians of the run cycle, advanced by the distance actually covered; and the speed in blocks per tick (smoothed) */
        public float runPhase, runSpeed;
        /** the 25% roll: the head shakes violently */
        public boolean headShake;
        /** parameters of the previous Berserker state to blend from (or null), and how far the blend is (0..1) */
        public float[] blendFrom;
        public float blendT = 1.0F;
        /**
         * Animation variant layer ({@link com.wemmbudweller.entity.anim.VariantPose}): the variant id (0 = none), ticks since it started
         * (partial tick included), a per-activation seed, the head aim in radians relative to the body (toward the nearest player / the
         * attacker), and the variant that was just replaced, which fades out (its weight goes 1 to 0 over a few ticks).
         */
        public int variant, variantSeed, variantPrev, variantPrevSeed;
        public float variantT, variantAim, variantPrevT, variantPrevW;
        /**
         * Fishing rod ability ({@link RodPose}): the phase (0 = none), ticks into it (partial tick included), and the phase that was just left,
         * which is blended out (rodBlend 0 to 1). Only used while {@link #weapon} is {@link Weapon#ROD}.
         */
        public int rodPhase, rodPrevPhase;
        public float rodT, rodPrevT, rodBlend = 1.0F;
    }

    /** Output angles (radians) and offsets for every part. */
    public static final class Out {
        public float rootY;
        public float pelX, pelY, pelZ, waistX, waistY, waistZ, chestX, chestY, chestZ;
        public float neckAX, neckAY, neckAZ, neckBX, neckBY, neckBZ, headX, headY, headZ, jawX;
        public float rHipX, rHipY, rHipZ, rKneeX, rAnkleX, lHipX, lHipY, lHipZ, lKneeX, lAnkleX;
        public float rArmX, rArmY, rArmZ, rElbowX, rWristX, rWristZ, rHandY;
        public float lArmX, lArmY, lArmZ, lElbowX, lWristX, lWristZ, lHandY;
        public final float[] rFingA = new float[4], rFingB = new float[4], lFingA = new float[4], lFingB = new float[4];
        public float rThumbA, rThumbB, lThumbA, lThumbB;
        public float h2Z;
        public final float[] linkX = new float[DwellerRig.LINKS], linkZ = new float[DwellerRig.LINKS];
        public float ballX, ballZ;
        public float ragA, ragB, cape;
        public float ext, weight, fold;
        // results of the forward kinematics (model px)
        public final double[] ballCenter = new double[3];
        public final double[] handleEnd = new double[3];
        /** spear: unit tip direction, grip point, tip and butt (model px) */
        public final double[] spearDir = new double[3], spearGrip = new double[3], spearTip = new double[3], spearButt = new double[3];
        public float wristBend;
        /** crouched weapon arm target {shoulder pitch in body space, yaw, elbow, roll}, used by the spear arm as its carry pose */
        public final double[] crouchArm = new double[4];
        public boolean crouchArmSet;
        /** Berserker: screaming mouth stretch (0 closed .. 1 wide .. 1.35 extreme), rage expression 0..1, tremor strength, and the pose parameters (client keeps them to blend states) */
        public float mouth, rage, shake;
        /** Berserker: how much of the full jaw/mouth stretch fits in front of the chest for this head pose, 0..1 (see BerserkFace) */
        public float mouthReach = 1.0F, jawReach = 1.0F;
        public final float[] bp = new float[BerserkPose.N];
    }

    private static final float DEG = (float) (Math.PI / 180.0);

    private static float hash(int n) {
        float s = (float) Math.sin(n * 12.9898F) * 43758.547F;
        return (s - (float) Math.floor(s)) * 2.0F - 1.0F;
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private static float lerp(float f, float a, float b) { return a + f * (b - a); }

    private static float sin(float v) { return (float) Math.sin(v); }

    private static float cos(float v) { return (float) Math.cos(v); }

    // ---------------------------------------------------------------------------------- main entry
    public static void compute(In in, Out o) {
        o.crouchArmSet = false;
        // an idle variant may freeze the small idle motion for a while (the age the base pose is evaluated at), then let it run again
        float realAge = in.age;
        in.age = com.wemmbudweller.entity.anim.VariantPose.bodyAge(in);
        body(in, in.atk, o);
        in.age = realAge;
        if (in.weapon == Weapon.ROD && in.rodPhase != 0) RodPose.applyBody(in, o);   // the rod ability: lean, braced legs, hand on the reel
        com.wemmbudweller.entity.anim.VariantPose.apply(in, o);     // idle / walk / chase / hurt variants (additive; nothing while berserk, attacking or crouched)
        boolean berserk = in.berserk != 0;
        o.mouth = 0.0F; o.rage = 0.0F; o.shake = 0.0F; o.mouthReach = 1.0F; o.jawReach = 1.0F;
        if (berserk) BerserkPose.apply(in, o);     // replaces the standing pose; crouching below still blends on top of it
        boolean low = in.crouch > 0.001F;
        if (low) CrouchPose.pose(in, o);
        if (in.weapon != Weapon.FLAIL) spearArm(in, o);
        // the legs decide how far the whole model is lowered / raised so a foot always touches the floor
        o.rootY = 0.0F;
        if (in.grounded || low) {     // a bent-over body keeps its feet on the floor even on the tick the entity reports "airborne" (steps, slabs)
            Fk f = fk(o);
            o.rootY = clamp((float) (DwellerRig.GROUND - f.lowestFoot), -10.0F, low ? 30.0F : 7.0F);
        }
        if (low) {
            CrouchPose.floor(in, o);
            if (in.weapon != Weapon.FLAIL && in.away == 0) {
                // keep the shaft between the floor and the ceiling by raising or lowering the carrying arm
                for (int i = 0; i < 16; i++) {
                    Fk f = fk(o);
                    Node wn = f.weapon;
                    double[] tip = wn.point(0, SpearPose.tip(in.weapon), 0), butt = wn.point(0, SpearPose.butt(in.weapon), 0);
                    double top = DwellerRig.GROUND - CrouchPose.height(in.crouch) * 16.0 + 1.0;
                    double lowBy = Math.max(butt[1] - (DwellerRig.GROUND - 0.8), wn.p[1] - (DwellerRig.GROUND - 1.5));
                    double highBy = top - tip[1];
                    if (lowBy > 0) o.crouchArm[0] -= Math.max(0.004, Math.min(0.06, lowBy * 0.03));
                    else if (highBy > 0) o.crouchArm[0] += Math.max(0.004, Math.min(0.06, highBy * 0.03));
                    else break;
                    spearArm(in, o);
                }
            }
        }
        if (berserk) BerserkPose.finish(in, o);       // run bounce, tremor, head shake, hands kept out of the floor (no weapon is shown)
        else if (in.crouch <= 0.001F) keepHandsOffGround(in, o);   // crouched poses are kept off the floor by CrouchPose.floor
        if (berserk) return;
        if (in.weapon != Weapon.FLAIL) spearGeometry(in, o);
        else chain(in, o);
    }

    /** Server helper: model-space spear geometry (grip, tip) for a spear move at tick t. */
    public static Out spearPose(float age, int id, SpearMove move, int weapon, float t, float amount) { return spearPose(age, id, move, weapon, t, amount, 0.0F); }

    public static Out spearPose(float age, int id, SpearMove move, int weapon, float t, float amount, float crouch) {
        In in = new In();
        in.crouch = crouch;
        in.hunting = true;
        in.age = age;
        in.id = id;
        in.type = move == null ? AttackType.FORWARD : move.body;
        in.atk = t;
        in.limbAmount = amount;
        in.weapon = weapon;
        in.spearMove = move;
        Out o = new Out();
        compute(in, o);
        return o;
    }

    /** Server / renderer helper: model-space geometry of the held fishing rod (grip = spearGrip, rod tip = spearTip) in {@code phase} at {@code t} ticks. */
    public static Out rodPose(float age, int id, int phase, float t, float crouch) {
        In in = new In();
        in.crouch = crouch;
        in.hunting = true;
        in.age = age;
        in.id = id;
        in.weapon = Weapon.ROD;
        in.rodPhase = phase;
        in.rodT = t;
        Out o = new Out();
        compute(in, o);
        return o;
    }

    /** Server helper: model-space position (px) of the flail head centre for an attack at tick t. */
    public static double[] flailHeadModel(float age, int id, AttackType type, float t, boolean missed, float amount) { return flailHeadModel(age, id, type, t, missed, amount, 0.0F); }

    public static double[] flailHeadModel(float age, int id, AttackType type, float t, boolean missed, float amount, float crouch) {
        In in = new In();
        in.crouch = crouch;
        in.hunting = true;
        in.age = age;
        in.id = id;
        in.type = type;
        in.atk = t;
        in.missed = missed;
        in.limbAmount = amount;
        Out o = new Out();
        compute(in, o);
        return o.ballCenter.clone();
    }

    // ---------------------------------------------------------------------------------- body pose
    static void body(In in, float atk, Out o) {
        float age = in.age;
        float amt = clamp(in.limbAmount, 0.0F, 1.0F);
        boolean hunt = in.hunting;
        AttackType type = in.type == null ? AttackType.FORWARD : in.type;
        FlailPose.Pose ap = FlailPose.sample(type, atk, in.missed);
        float w = ap.weight();
        float ext = ap.ext() * w;
        o.ext = ext;
        o.weight = w;
        boolean attacking = atk >= 0.0F;
        int id = in.id;

        // ---- legs: quantised stop-motion stride, very long steps
        float stride = (float) (Math.floor(in.limbSwing * (hunt ? 1.1F : 0.7F) * 3.0F) / 3.0F);
        float ph = stride * 0.95F;
        float amp = (hunt ? 0.66F : 0.5F) * amt * (attacking && !type.planted ? 1.25F : 1.0F);
        float s = sin(ph), c = cos(ph);
        float fwdR = Math.max(0.0F, -c), fwdL = Math.max(0.0F, c);
        float kneeK = (hunt ? 1.55F : 1.15F) * amt;
        float crook = 0.10F;   // knees are never straight
        float rHip = amp * s - 0.06F, lHip = -amp * s - 0.02F;
        float rKnee = crook + kneeK * fwdR, lKnee = crook + 0.05F + kneeK * fwdL;
        float brace = attacking && type.planted ? w : 0.0F;
        float lunge = 0.45F + clamp(ap.lean(), 0.0F, 0.8F) * 0.5F;
        rHip = lerp(brace, rHip, -0.62F * lunge);
        lHip = lerp(brace, lHip, 0.50F * lunge);
        rKnee = lerp(brace, rKnee, 0.55F * lunge + 0.1F);
        lKnee = lerp(brace, lKnee, 0.35F * lunge + 0.1F);
        o.rHipX = rHip;
        o.lHipX = lHip;
        o.rKneeX = rKnee;
        o.lKneeX = lKnee;
        o.rAnkleX = -(rHip + rKnee) * 0.85F + 0.1F * fwdR;
        o.lAnkleX = -(lHip + lKnee) * 0.85F + 0.1F * fwdL;
        o.rHipZ = 0.07F + 0.04F * amt * s;
        o.lHipZ = -0.05F - 0.04F * amt * s;
        o.rHipY = -0.10F;     // splayed, pigeon-toed on one side
        o.lHipY = 0.05F;

        // ---- spine: forward-curving hunch, sway, glitch jitter
        float lean = 0.10F + amt * (hunt ? 0.28F : 0.14F) + ap.lean();
        float tn = hash(id * 13 + (int) (age * 1.5F));
        float jitter = in.glitch ? tn * 0.12F : 0.0F;
        o.pelX = 0.05F + 0.12F * ap.lean();
        o.pelZ = sin(age * 0.05F) * 0.035F + amt * 0.06F * s;
        o.pelY = -ap.twist() * 0.25F + amt * 0.10F * s;
        o.waistX = 0.26F * lean + 0.04F;
        o.waistY = ap.twist() * 0.35F + jitter * 0.5F - amt * 0.08F * s;
        o.waistZ = -0.02F + sin(age * 0.045F + 1.3F) * 0.025F;
        o.chestX = 0.32F * lean + 0.13F;
        o.chestY = ap.twist() * 0.55F + jitter + sin(age * 0.03F) * 0.04F;
        o.chestZ = 0.06F + sin(age * 0.07F) * 0.03F;      // uneven shoulders
        o.neckAX = 0.18F * lean + 0.20F;
        o.neckBX = 0.06F + 0.08F * lean;
        o.neckAY = 0.0F;
        o.neckBY = 0.0F;
        o.neckAZ = 0.05F + sin(age * 0.04F) * 0.04F;
        o.neckBZ = 0.04F;
        float spineSum = o.pelX + o.waistX + o.chestX + o.neckAX + o.neckBX;

        // ---- head: independent of the torso
        int seg = (int) (age / 24.0F) + id * 31;
        float snap = hash(seg * 7 + 3) > 0.55F ? hash(seg) * 0.7F : 0.0F;
        snap *= clamp((age % 24.0F) / 2.0F, 0.0F, 1.0F);
        int lookSeg = (int) (age / 36.0F) + id * 17;
        float look = 0.0F;
        if ((in.watching || in.stalking) && hash(lookSeg * 5 + 1) > 0.15F) {
            float local = age % 36.0F;
            look = hash(lookSeg) * 1.05F * clamp(local / 1.5F, 0.0F, 1.0F) * (1.0F - clamp((local - 28.0F) / 8.0F, 0.0F, 1.0F));
        }
        float tw = in.twitch ? 1.0F : 0.0F;
        float yaw = clamp(in.headYawDeg * DEG, -1.5F, 1.5F);
        o.headX = in.headPitchDeg * DEG - spineSum * 0.62F + 0.10F + ap.head();
        o.headY = yaw + look + tw * hash(id + (int) (age * 2.0F)) * 0.5F;
        o.headZ = 0.17F + sin(age * 0.04F) * 0.08F + snap + tw * tn * 0.8F;
        if (in.watching) o.headZ *= 0.4F;
        if (in.stalking && !hunt) o.headX += 0.22F;         // lowered head while stalking

        // ---- jaw
        float j = 0.05F + 0.04F * sin(age * 0.11F);
        if (in.watching) j = 0.12F;
        if (hunt) j = 0.55F + 0.35F * Math.abs(sin(age * 0.9F));
        if (attacking) j = 0.95F;
        o.jawX = j + tw * 0.3F;

        // ---- left arm: long, dragging, uneven
        float armSwing = sin(ph + 0.6F) * amt;
        o.lArmX = 0.06F + armSwing * (hunt ? 0.5F : 0.32F) + sin(age * 0.05F + 1.0F) * 0.04F + ap.la() * w;
        o.lArmZ = -0.16F - sin(age * 0.04F) * 0.03F;
        o.lArmY = -0.05F;
        o.lElbowX = -0.28F - amt * 0.25F + sin(age * 0.07F) * 0.05F;
        o.lWristX = 0.12F;
        o.lWristZ = hunt ? sin(age * 1.1F) * 0.12F : sin(age * 0.2F) * 0.03F;
        o.lHandY = -0.45F;
        for (int i = 0; i < 4; i++) {
            float tr = hunt ? 0.22F : 0.08F;
            o.lFingA[i] = -(0.30F + 0.10F * i) + sin(age * 0.11F + i * 0.8F) * tr;
            o.lFingB[i] = -(0.45F + 0.08F * i) + sin(age * 0.13F + i * 1.1F) * tr;
        }
        o.lThumbA = -0.5F;
        o.lThumbB = -0.3F;

        // ---- right arm: the weapon arm. The pose curves come from FlailPose (shared with the server).
        float restShoulder = -0.22F + sin(age * 0.05F) * 0.03F - (hunt ? 0.12F : 0.0F) + sin(ph) * 0.18F * amt;
        float restElbow = -0.55F - (hunt ? 0.15F : 0.0F);
        // FlailPose.sp is the arm pitch in body space, so the forward lean of the spine is subtracted
        float spinePitch = o.pelX + o.waistX + o.chestX;
        o.rArmX = lerp(w, restShoulder, ap.sp() - spinePitch);
        o.rArmY = ap.sy() * w;
        o.rArmZ = lerp(ext, 0.09F, -0.16F);   // the arm crosses toward the centre line while the flail is thrown
        o.rElbowX = lerp(w, restElbow, ap.el());
        o.rWristX = 0.35F + 1.2F * ext;
        o.rWristZ = 0.0F;
        o.rHandY = (float) (Math.PI / 2.0);
        float tight = attacking ? 0.07F : 0.0F;
        for (int i = 0; i < 4; i++) {
            o.rFingA[i] = -1.25F - tight + sin(age * 0.2F + i) * 0.02F;
            o.rFingB[i] = -1.35F - tight;
        }
        o.rThumbA = -1.45F;
        o.rThumbB = -0.5F;
        o.h2Z = 0.32F;     // the crooked handle

        // ---- cloth
        o.ragA = -lean * 0.5F + sin(age * 0.09F) * 0.08F + s * 0.3F * amt;
        o.ragB = -lean * 0.5F + sin(age * 0.11F + 2.0F) * 0.1F - s * 0.25F * amt;
        o.cape = lean * 0.3F + sin(age * 0.08F) * 0.1F + amt * 0.55F;

        // the extra channels of the added attack variants (roll, knees, left arm, two-handed grip); nothing for the original attacks
        if (attacking && type.extras) AttackExtras.apply(in, atk, type, o);
    }

    // ---------------------------------------------------------------------------------- spear
    /** Replaces the flail arm: the spear arm keyframes, the grip solved through the wrist, fingers wrapped round the shaft. */
    private static void spearArm(In in, Out o) {
        float amt = clamp(in.limbAmount, 0.0F, 1.0F);
        boolean rod = in.weapon == Weapon.ROD;
        double[] a = rod ? RodPose.arm(in) : SpearPose.arm(in.spearMove, in.atk, in.age, in.frenzy, o.crouchArmSet ? o.crouchArm : null);
        boolean held = in.away == 0;
        if (!held) {
            double[] rest = in.away == 2 ? SpearPose.A_REACH : SpearPose.A_LOOSE;
            // the follow-through of a throw blends into the empty-hand pose over a few ticks
            double f = in.spearMove != null && in.atk >= 0 && in.away == 1 ? Math.max(0.0, 1.0 - (in.atk - in.spearMove.impact()) / 10.0) : 0.0;
            if (in.away == 2) f = 0.0;
            a = new double[]{rest[0] + (a[0] - rest[0]) * f, rest[1] + (a[1] - rest[1]) * f, rest[2] + (a[2] - rest[2]) * f, rest[3] + (a[3] - rest[3]) * f};
        }
        float spinePitch = o.pelX + o.waistX + o.chestX;
        o.rArmX = (float) a[0] - spinePitch;
        o.rArmY = (float) a[1];
        o.rArmZ = (float) a[3];
        o.rElbowX = (float) a[2];
        o.h2Z = 0.0F;
        if (held) {
            double[] dir = rod ? RodPose.dir(in) : SpearPose.dir(in.spearMove, in.atk, in.age, amt, in.frenzy, in.crouch);
            System.arraycopy(dir, 0, o.spearDir, 0, 3);
            o.rHandY = (float) (Math.PI / 2.0);
            double[] w = SpearPose.wrist(foreRotation(o), dir);
            o.rWristX = (float) w[0];
            o.rWristZ = (float) w[1];
            o.wristBend = (float) w[0];
            float tight = in.atk >= 0.0F || (rod && in.rodPhase >= RodPose.HOOKED && in.rodPhase <= RodPose.REEL) ? 0.07F : 0.0F;
            for (int i = 0; i < 4; i++) {
                o.rFingA[i] = -1.25F - tight;
                o.rFingB[i] = -1.35F - tight;
            }
            o.rThumbA = -1.45F;
            o.rThumbB = -0.5F;
        } else {
            boolean reach = in.away == 2;
            o.rHandY = (float) (Math.PI / 2.0);
            o.rWristX = reach ? 0.15F : 0.3F;
            o.rWristZ = 0.0F;
            for (int i = 0; i < 4; i++) {
                o.rFingA[i] = reach ? -0.10F - 0.05F * i + sin(in.age * 0.5F + i) * 0.05F : -0.55F - 0.07F * i;
                o.rFingB[i] = reach ? -0.15F : -0.70F - 0.05F * i;
            }
            o.rThumbA = reach ? -0.2F : -0.6F;
            o.rThumbB = reach ? -0.1F : -0.3F;
        }
    }

    static double[] foreRotation(Out o) {
        Node root = Node.root(0.0);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        Node arm = chest.child(DwellerRig.R_ARM, o.rArmX, o.rArmY, o.rArmZ);
        Node fore = arm.child(DwellerRig.ELBOW, o.rElbowX, 0, 0);
        return fore.r;
    }

    /** Grip point, tip and butt of the held spear (model px) for the server (thrown-spear origin, hit shape) and the tests. */
    private static void spearGeometry(In in, Out o) {
        Fk f = fk(o);
        Node w = f.weapon;
        System.arraycopy(w.p, 0, o.spearGrip, 0, 3);
        double[] tip = w.point(0, SpearPose.tip(in.weapon), 0);
        double[] butt = w.point(0, SpearPose.butt(in.weapon), 0);
        System.arraycopy(tip, 0, o.spearTip, 0, 3);
        System.arraycopy(butt, 0, o.spearButt, 0, 3);
        double[] d = apply(w, 0, 1, 0);
        System.arraycopy(d, 0, o.spearDir, 0, 3);
        System.arraycopy(tip, 0, o.ballCenter, 0, 3);    // the server's "weapon head" position
    }

    // ---------------------------------------------------------------------------------- kinematics
    /** Forward-kinematics results the animation needs. */
    static final class Fk {
        double lowestFoot;
        Node h2, weapon;
        double[] leftTipLow = new double[3];
    }

    static Fk fk(Out o) {
        Fk f = new Fk();
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        // legs hang from the root level (not the pelvis) like the model
        double low = -1e9;
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            Node hip = root.child(r ? DwellerRig.R_HIP : DwellerRig.L_HIP, r ? o.rHipX : o.lHipX, r ? o.rHipY : o.lHipY, r ? o.rHipZ : o.lHipZ);
            Node knee = hip.child(DwellerRig.KNEE, r ? o.rKneeX : o.lKneeX, 0, 0);
            Node ankle = knee.child(DwellerRig.ANKLE, r ? o.rAnkleX : o.lAnkleX, 0, 0);
            for (double fx : new double[]{-1.5, 1.5})
                for (double fz : new double[]{-5.0, 2.0})
                    low = Math.max(low, ankle.point(fx, 2.0, fz)[1]);
        }
        f.lowestFoot = low;

        // left hand: lowest fingertip
        Node lArm = chest.child(DwellerRig.L_ARM, o.lArmX, o.lArmY, o.lArmZ);
        Node lFore = lArm.child(DwellerRig.ELBOW, o.lElbowX, 0, 0);
        Node lWrist = lFore.child(DwellerRig.WRIST, o.lWristX, 0, o.lWristZ);
        Node lHand = lWrist.child(new double[]{0, 0, 0}, 0, o.lHandY, 0);
        double tipY = -1e9;
        for (int i = 0; i < 4; i++) {
            Node a = lHand.child(new double[]{DwellerRig.FINGER_X[i], DwellerRig.PALM_BOTTOM, 0}, o.lFingA[i], 0, 0);
            Node b = a.child(new double[]{0, DwellerRig.FINGER_A, 0}, o.lFingB[i], 0, 0);
            double[] tip = b.point(0, DwellerRig.FINGER_B, 0);
            if (tip[1] > tipY) {
                tipY = tip[1];
                f.leftTipLow = tip;
            }
        }

        // right arm down to handle 2
        Node rArm = chest.child(DwellerRig.R_ARM, o.rArmX, o.rArmY, o.rArmZ);
        Node rFore = rArm.child(DwellerRig.ELBOW, o.rElbowX, 0, 0);
        Node rWrist = rFore.child(DwellerRig.WRIST, o.rWristX, 0, o.rWristZ);
        Node rHand = rWrist.child(new double[]{0, 0, 0}, 0, o.rHandY, 0);
        Node weapon = rHand.child(DwellerRig.WEAPON_HAND, 0, 0, -Math.PI / 2.0);
        f.weapon = weapon;
        f.h2 = weapon.child(DwellerRig.HANDLE_2, 0, 0, o.h2Z);
        return f;
    }

    /** When the fingers would drag through the floor, the arm lifts a little (long arms, low stance). */
    private static void keepHandsOffGround(In in, Out o) {
        for (int i = 0; i < 6; i++) {
            Fk f = fk(o);
            if (f.leftTipLow[1] <= DwellerRig.GROUND - 0.6) return;
            o.lArmX -= 0.07F;
            o.lElbowX -= 0.05F;
        }
    }

    // ---------------------------------------------------------------------------------- flail chain
    private static void chain(In in, Out o) {
        Fk f = fk(o);
        Node h2 = f.h2;
        double[] end = h2.point(0, 6, 0);
        System.arraycopy(end, 0, o.handleEnd, 0, 3);

        // velocity of the handle end over the last two ticks gives the chain its momentum / follow-through
        double[] vel = {0, 0, 0};
        if (in.atk >= 0.0F && in.atk >= 2.0F) {
            Out prev = new Out();
            body(in, in.atk - 2.0F, prev);
            if (in.crouch > 0.001F) CrouchPose.pose(in, prev);      // the same crouched body two ticks ago, or the chain would see a huge fake velocity
            prev.rootY = o.rootY;
            double[] pe = fk(prev).h2.point(0, 6, 0);
            for (int i = 0; i < 3; i++) vel[i] = (end[i] - pe[i]) / 2.0;
        }
        float amt = clamp(in.limbAmount, 0.0F, 1.0F);

        // fold the chain up just enough that the ball clears the floor; found by bisection so the amount of
        // fold changes smoothly from tick to tick (a stepped search made the chain pop while he stood up)
        o.fold = 0.0F;
        buildLinks(in, o, h2, vel, amt, 0.0F);
        if (in.grounded && o.ballCenter[1] + DwellerRig.BALL_RADIUS > DwellerRig.GROUND - 0.4) {
            float lo = 0.0F, hi = 2.7F;
            buildLinks(in, o, h2, vel, amt, hi);
            if (o.ballCenter[1] + DwellerRig.BALL_RADIUS > DwellerRig.GROUND - 0.4) { o.fold = hi; return; }
            for (int i = 0; i < 8; i++) {
                float mid = (lo + hi) * 0.5F;
                buildLinks(in, o, h2, vel, amt, mid);
                if (o.ballCenter[1] + DwellerRig.BALL_RADIUS <= DwellerRig.GROUND - 0.4) hi = mid; else lo = mid;
            }
            o.fold = hi;
            buildLinks(in, o, h2, vel, amt, hi);
        }
    }

    private static void buildLinks(In in, Out o, Node h2, double[] vel, float amt, float fold) {
        float age = in.age;
        double ext = o.ext;
        Node parent = h2;
        int n = DwellerRig.LINKS;
        for (int i = 0; i < n; i++) {
            double[] d = apply(parent, 0, 1, 0);
            double tx = d[0] * ext, ty = d[1] * ext + (1.0 - ext), tz = d[2] * ext;
            double k = 0.035 * (i + 1);
            tx -= vel[0] * k;
            ty -= vel[1] * k;
            tz -= vel[2] * k;
            double slack = 1.0 - ext;
            tx += Math.sin(age * 0.15 + i * 0.9) * 0.06 * slack * (i + 1) / n * 2.0;
            tz += (0.45 * amt + Math.sin(age * 0.11 + i) * 0.05) * slack * (i + 1) / n;
            ty -= fold * (i + 1.0) / n * 1.6;
            double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (len < 1e-6) { tx = 0; ty = 1; tz = 0; len = 1; }
            tx /= len;
            ty /= len;
            tz /= len;
            if (in.crouch > 0.001F) {
                // crouched: the chain falls to the floor and trails behind along it instead of hanging through it
                // (blended in with the depth so it never pops when he starts to crouch or finishes standing up)
                double sx = tx, sy = ty, sz = tz;
                double posY = parent.point(i == 0 ? DwellerRig.LINK_0[0] : DwellerRig.LINK_N[0], i == 0 ? DwellerRig.LINK_0[1] : DwellerRig.LINK_N[1], 0)[1];
                boolean lastLink = i == n - 1;
                double segLen = lastLink ? 6.0 : 3.5, minH = lastLink ? 3.95 : 1.2;
                double maxTy = Math.max(-1.0, (DwellerRig.GROUND - minH - posY) / segLen);
                if (ty > maxTy) {
                    ty = maxTy;
                    double hx = tx * 0.3, hz = tz * 0.3 + 1.0, hl = Math.sqrt(hx * hx + hz * hz);
                    double hm = Math.sqrt(Math.max(0.0, 1.0 - ty * ty));
                    tx = hx / hl * hm;
                    tz = hz / hl * hm;
                }
                double cl = Math.min(1.0, in.crouch / 0.5);
                cl = cl * cl * (3.0 - 2.0 * cl);
                tx = sx + (tx - sx) * cl;
                ty = sy + (ty - sy) * cl;
                tz = sz + (tz - sz) * cl;
                double nl = Math.sqrt(tx * tx + ty * ty + tz * tz);
                if (nl > 1e-6) { tx /= nl; ty /= nl; tz /= nl; }
            }
            double[] v = DwellerRig.applyInv(parent.r, tx, ty, tz);
            double vz = Math.max(-1.0, Math.min(1.0, v[2]));
            float ax = (float) Math.asin(vz);
            float az = (float) Math.atan2(-v[0], v[1]);
            o.linkX[i] = ax;
            o.linkZ[i] = az;
            parent = parent.child(i == 0 ? DwellerRig.LINK_0 : DwellerRig.LINK_N, ax, 0, az);
        }
        // the head of the flail wobbles slightly
        o.ballX = sin(age * 0.2F) * 0.1F * (float) (1.0 - ext);
        o.ballZ = 0.0F;
        Node ball = parent.child(DwellerRig.BALL, o.ballX, 0, o.ballZ);
        double[] cen = ball.point(0, DwellerRig.BALL_CENTER, 0);
        System.arraycopy(cen, 0, o.ballCenter, 0, 3);
    }

    /** Direction of a node's local +y axis in model space. */
    private static double[] apply(Node n, double x, double y, double z) { return DwellerRig.apply(n.r, x, y, z); }
}
