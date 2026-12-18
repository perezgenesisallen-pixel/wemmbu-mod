package com.wemmbudweller.entity.anim;

import com.wemmbudweller.entity.ability.DwellerMotion.In;
import com.wemmbudweller.entity.ability.DwellerMotion.Out;

/**
 * The poses of the {@link AnimVariant}s: additive deltas on top of the standing pose that {@code DwellerMotion.body} computes (same maths on
 * the client model and on the server). Each variant is a function of the time since it started (t, ticks), a per-activation seed, the head aim
 * and the gait phase; the weight is the variant's envelope times "not crouched". Nothing is added while berserk, attacking or crouched,
 * and the pose of the variant that was just replaced is faded out so a switch never pops.
 * Bones touched (real part names): pelvis, waist, chest, neck_a, neck_b, head, jaw, right/left arm, forearm, wrist, right/left leg, shin, foot.
 */
public final class VariantPose {
    private VariantPose() {}

    private static float sm(float x) { x = x < 0 ? 0 : Math.min(x, 1); return x * x * (3 - 2 * x); }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private static float sin(double v) { return (float) Math.sin(v); }

    private static float cos(double v) { return (float) Math.cos(v); }

    /** deterministic noise in -1..1 */
    private static float hash(int n) {
        float s = (float) Math.sin(n * 12.9898F + 0.37F) * 43758.547F;
        return (s - (float) Math.floor(s)) * 2.0F - 1.0F;
    }

    /** smooth rise at t0 over {@code rise}, hold, smooth fall starting at t1 over {@code fall} */
    private static float pulse(float t, float t0, float rise, float t1, float fall) { return sm((t - t0) / rise) * (1.0F - sm((t - t1) / fall)); }

    /** a decaying oscillation starting at t0 */
    private static float shake(float t, float t0, float dur, float freq) {
        float u = (t - t0) / dur;
        if (u < 0.0F || u >= 1.0F) return 0.0F;
        float d = 1.0F - u;
        return sin((t - t0) * freq) * d * d;
    }

    /** a sudden hit: fast rise, exponential-ish decay */
    private static float imp(float t, float tau) { return t <= 0.0F ? 0.0F : (1.0F - (float) Math.exp(-t * 1.5F)) * (float) Math.exp(-t / tau); }

    /** stepped, mostly-sudden transitions between targets: times[i] is when the move to vals[i] starts (3 ticks long), plus a slow drift */
    private static float steps(float t, float[] times, float[] vals) {
        float v = 0.0F;
        for (int i = 0; i < times.length; i++) {
            float prev = i == 0 ? 0.0F : vals[i - 1];
            float f = sm((t - times[i]) / 3.0F);
            v = prev + (vals[i] - prev) * f;
            if (t < times[i] + 3.0F) break;
        }
        return v;
    }

    // ---------------------------------------------------------------------------------- entry points
    /** The age the base pose is evaluated at: the "stand completely still" idle freezes the small idle motion, then lets it run again. */
    public static float bodyAge(In in) {
        if (in.variant == AnimVariant.IDLE_STILL_SNAP.id && in.berserk == 0 && in.atk < 0.0F) {
            float t = in.variantT;
            float off = Math.min(t, 70.0F) * (1.0F - sm((t - 100.0F) / 18.0F));
            return in.age - off;
        }
        return in.age;
    }

    public static float weightFor(In in) {
        if (in.berserk != 0 || in.atk >= 0.0F || in.weapon == com.wemmbudweller.entity.ability.Weapon.ROD) return 0.0F;   // (the rod ability has its own poses)
        return 1.0F - clamp(in.crouch * 4.0F, 0.0F, 1.0F);
    }

    public static void apply(In in, Out o) {
        float base = weightFor(in);
        if (base <= 0.0F) return;
        float aimNow = in.variantAim;
        boolean any = false;
        AnimVariant cur = AnimVariant.byId(in.variant);
        if (cur != AnimVariant.NONE) {
            float w = cur.envelope(in.variantT) * base;
            if (w > 0.0F) { shape(cur, in, o, w, in.variantT, in.variantSeed, aimNow); any = true; }
        }
        AnimVariant prev = AnimVariant.byId(in.variantPrev);
        if (prev != AnimVariant.NONE && in.variantPrevW > 0.0F) {
            float w = prev.envelope(in.variantPrevT) * in.variantPrevW * base;
            if (w > 0.0F) { shape(prev, in, o, w, in.variantPrevT, in.variantPrevSeed, aimNow); any = true; }
        }
        if (!any) return;
        o.headX = clamp(o.headX, -0.9F, 1.35F);
        o.headY = clamp(o.headY, -1.55F, 1.55F);
        o.headZ = clamp(o.headZ, -1.0F, 1.0F);
        o.neckAZ = clamp(o.neckAZ, -0.7F, 0.7F);
        o.chestZ = clamp(o.chestZ, -0.7F, 0.7F);
        o.chestY = clamp(o.chestY, -1.0F, 1.0F);
        o.rKneeX = Math.max(0.0F, o.rKneeX);
        o.lKneeX = Math.max(0.0F, o.lKneeX);
    }

    // ---------------------------------------------------------------------------------- helpers
    private static void legs(Out o, float rHip, float rKnee, float lHip, float lKnee) {
        o.rHipX += rHip;
        o.rKneeX += rKnee;
        o.lHipX += lHip;
        o.lKneeX += lKnee;
        o.rAnkleX -= (rHip + rKnee) * 0.85F;
        o.lAnkleX -= (lHip + lKnee) * 0.85F;
    }

    private static float stridePhase(In in, boolean hunt) { return (float) (Math.floor(in.limbSwing * (hunt ? 1.1F : 0.7F) * 3.0F) / 3.0F) * 0.95F; }

    private static void shape(AnimVariant v, In in, Out o, float w, float t, int seed, float aim) {
        float amt = clamp(in.limbAmount, 0.0F, 1.0F);
        float sg = (seed & 1) == 0 ? 1.0F : -1.0F;
        switch (v) {
            case IDLE_TILT_BREATHE -> {
                // the head tips to one side while the chest breathes in stair-steps and out in one rush
                float p = (t % 46.0F) / 46.0F;
                float br = p < 0.62F ? (float) Math.floor(p / 0.62F * 4.0F) / 4.0F * 0.75F + sm(p / 0.62F * 4.0F % 1.0F) * 0.25F : 1.0F - sm((p - 0.62F) / 0.12F);
                float tilt = sm(t / 14.0F);
                o.headZ += w * 0.52F * sg;
                o.headY += w * 0.16F * sg * tilt;
                o.neckAZ += w * 0.16F * sg;
                o.chestX -= w * 0.11F * br;
                o.neckAX += w * 0.06F * br;
                o.rArmZ += w * 0.07F * br;
                o.lArmZ -= w * 0.07F * br;
                o.jawX += w * (0.12F * br + 0.05F);
                o.waistX -= w * 0.04F * br;
            }
            case IDLE_LOOK_AROUND -> {
                float yaw = steps(t, new float[]{12, 58, 98, 134}, new float[]{0.95F * sg, -1.2F * sg, 0.55F * sg, 0.0F});
                float drift = sin(t * 0.05F) * 0.06F;
                o.headY += w * (yaw + drift);
                o.chestY += w * yaw * 0.22F;
                o.headX += w * (0.06F + 0.12F * sin(t * 0.09F + 1.0F));
                o.headZ += w * 0.18F * sin(yaw * 1.3F);
                o.neckAZ += w * 0.05F * yaw;
            }
            case IDLE_SHOULDER_TWITCH -> {
                // the body does not move; only a shoulder jumps now and then
                float a = shake(t, 18, 20, 1.6F), b = shake(t, 52, 22, 1.5F), c = shake(t, 80, 16, 1.9F) + shake(t, 90, 14, 2.1F);
                o.rArmZ += w * (0.34F * a + 0.30F * c);
                o.chestZ += w * (0.08F * a + 0.07F * c - 0.08F * b);
                o.lArmZ -= w * 0.32F * b;
                o.neckAZ += w * (0.05F * a - 0.05F * b);
                o.headZ += w * (-0.06F * a + 0.06F * b);
                o.rArmX += w * 0.10F * a;
                o.lArmX += w * 0.10F * b;
            }
            case IDLE_NECK_BEND -> {
                // the neck slowly folds forward, and keeps creeping
                float creep = clamp(t / 170.0F, 0.0F, 1.0F) * 0.12F;
                o.neckAX += w * (0.52F + creep);
                o.neckBX += w * 0.22F;
                o.headX += w * 0.20F;
                o.chestX += w * 0.08F;
                o.headZ += w * 0.10F * sg;
                o.jawX += w * 0.12F;
            }
            case IDLE_STILL_SNAP -> {
                // (the base pose is frozen by bodyAge); after a long stillness the head and a shoulder jerk at once
                float tw = shake(t, 70, 16, 2.0F);
                float jolt = imp(t - 70.0F, 5.0F);
                o.headY += w * (0.55F * tw + 0.35F * jolt * sg);
                o.headZ += w * (0.45F * jolt * sg - 0.25F * tw);
                o.chestZ += w * 0.10F * jolt * sg;
                o.rArmZ += w * 0.30F * jolt;
                o.jawX += w * 0.30F * jolt;
                o.neckAZ += w * 0.12F * tw;
            }
            case IDLE_TRACK_PLAYER -> {
                // the head turns toward the nearest player in jerky steps and stays on them
                float prog = t < 14 ? 0.0F : t < 40 ? 0.30F * sm((t - 14) / 3.0F) : t < 70 ? 0.30F + 0.40F * sm((t - 40) / 3.0F) : 0.70F + 0.30F * sm((t - 70) / 4.0F);
                float baseYaw = clamp(in.headYawDeg * (float) (Math.PI / 180.0), -1.5F, 1.5F);
                float target = clamp(aim, -1.35F, 1.35F);
                float d = (target - baseYaw) * prog;
                o.headY += w * d;
                o.chestY += w * target * 0.18F * prog;
                o.headX += w * (-0.10F * prog);
                o.headZ += w * 0.12F * sin(t * 0.7F) * prog;
            }
            case WALK_TALL -> {
                // too tall: spine straight, legs long and stiff, the head held high, arms hanging
                float ph = stridePhase(in, false), s = sin(ph), a = w * amt;
                o.chestX -= a * 0.24F;
                o.waistX -= a * 0.11F;
                o.pelX -= a * 0.06F;
                o.neckAX -= a * 0.20F;
                o.headX -= a * 0.12F;
                legs(o, a * 0.20F * s, -a * 0.08F + a * 0.22F * Math.max(0.0F, -cos(ph)), -a * 0.20F * s, -a * 0.08F + a * 0.22F * Math.max(0.0F, cos(ph)));
                o.lArmX -= a * sin(ph + 0.6F) * 0.18F;
                o.rArmX += a * 0.10F;
                o.lArmZ -= a * 0.06F;
                o.headZ -= a * 0.12F;
            }
            case WALK_CROOKED -> {
                // an S-curve through the spine, one arm up and one dragging, the legs uneven
                float ph = stridePhase(in, false), s = sin(ph), a = w * amt;
                o.pelZ += a * (0.12F * s + 0.10F);
                o.waistZ += a * 0.14F;
                o.chestZ -= a * 0.26F;
                o.neckAZ += a * 0.20F;
                o.headZ += a * 0.28F;
                o.rArmX += a * (0.45F * sin(ph + 0.3F) - 0.15F);
                o.rArmZ += a * 0.34F;
                o.rElbowX -= a * 0.15F;
                o.lArmX -= a * 0.30F;
                o.lElbowX -= a * 0.30F;
                o.lArmZ += a * 0.10F;
                legs(o, a * 0.10F, 0.0F, 0.0F, a * (0.10F + 0.22F * Math.max(0.0F, -s)));
                o.waistY += a * 0.12F * s;
            }
            case WALK_STALK_LEAN -> {
                // slow, deliberate, leaning forward, head raised and eyes up
                float ph = stridePhase(in, false), s = sin(ph), a = w * amt;
                o.chestX += a * 0.30F;
                o.waistX += a * 0.14F;
                o.neckAX += a * 0.10F;
                o.headX -= a * 0.30F;
                o.lArmX += a * 0.25F;
                o.rArmX -= a * 0.08F;
                o.jawX += a * 0.10F;
                legs(o, -a * 0.12F * s, a * 0.15F, a * 0.12F * s, a * 0.15F);
                o.chestY += a * 0.06F * s;
            }
            case WALK_HEAD_TWITCH -> {
                // every second or so the head jerks (when and which way are fixed by the seed, so every client sees the same)
                int n = (int) Math.floor(t / 34.0F);
                float lt = t - n * 34.0F;
                float on = hash(seed * 31 + n * 7 + 1) > -0.25F ? 1.0F : 0.0F;
                float side = hash(seed * 17 + n * 5 + 2) > 0.0F ? 1.0F : -1.0F;
                float tw = shake(lt, 10, 10, 1.9F) * on * (0.55F + 0.45F * Math.abs(hash(seed + n * 3)));
                o.headY += w * 0.65F * tw * side;
                o.headZ += w * 0.50F * tw * side;
                o.neckAZ += w * 0.10F * tw * side;
                o.chestZ += w * 0.04F * tw * side;
                o.rArmZ += w * amt * 0.12F * tw;
                float ph = stridePhase(in, false);
                o.lArmX += w * amt * 0.10F * sin(ph + 0.6F);
            }
            case WALK_HEAVY -> {
                // every footfall lands with weight: the body dips, the shoulders sway the other way
                float ph = stridePhase(in, false), s = sin(ph), a = w * amt;
                float thump = (float) Math.pow(0.5F + 0.5F * cos(2.0F * ph), 3.0);
                o.pelZ += a * 0.14F * s;
                o.chestZ -= a * 0.20F * s;
                o.waistY += a * 0.16F * s;
                o.chestX += a * (0.07F + 0.10F * thump);
                o.headX += a * 0.10F * thump;
                o.neckAZ += a * 0.08F * s;
                o.rArmZ += a * 0.10F * thump;
                o.lArmZ -= a * 0.10F * thump;
                o.lArmX += a * 0.18F * s;
                o.rArmX -= a * 0.12F * s;
                legs(o, 0.0F, a * 0.14F * thump, 0.0F, a * 0.14F * thump);
            }
            case CHASE_SPRINT -> {
                // a stretched, distorted sprint
                float ph = stridePhase(in, true), s = sin(ph), a = w * amt;
                o.chestX += a * 0.26F;
                o.waistX += a * 0.10F;
                o.headX -= a * 0.14F;
                legs(o, a * 0.26F * s, a * 0.30F * Math.max(0.0F, -cos(ph)), -a * 0.26F * s, a * 0.30F * Math.max(0.0F, cos(ph)));
                o.chestZ += a * 0.22F * sin(ph * 2.0F + 0.4F);
                o.neckAZ += a * 0.16F * sin(ph * 2.0F + 1.6F);
                o.headZ += a * 0.26F * sin(ph + 1.7F) + a * 0.06F * hash((int) (in.age * 2.0F) + seed);
                o.waistY += a * 0.20F * sin(ph);
                o.lArmX += a * 0.55F;
                o.rArmX += a * 0.25F;
                o.lElbowX -= a * 0.30F;
            }
            case CHASE_ARM_SWING -> {
                // arms thrown about wildly, out of step with the legs
                float ph = stridePhase(in, true), s = sin(ph), a = w * amt;
                o.lArmX += a * 1.10F * sin(ph + 0.6F);
                o.rArmX += a * 0.75F * s;
                o.rArmZ += a * (0.30F + 0.15F * sin(ph * 2.0F));
                o.lArmZ -= a * (0.40F + 0.15F * cos(ph * 2.0F));
                o.lElbowX -= a * 0.55F * sin(ph + 0.6F) * sin(ph + 0.6F);
                o.rElbowX -= a * 0.30F * cos(ph);
                o.lWristZ += a * 0.55F * sin(in.age * 1.1F);
                o.chestY -= a * 0.18F * sin(ph + 0.6F);
                o.chestZ += a * 0.08F * s;
            }
            case CHASE_LEAN_AGGRO -> {
                // hunched far over, the head thrust forward and weaving
                float ph = stridePhase(in, true), s = sin(ph), a = w * amt;
                o.chestX += a * 0.40F;
                o.waistX += a * 0.18F;
                o.neckAX += a * 0.25F;
                o.headX += a * 0.18F * (0.5F + 0.5F * sin(ph * 2.0F));
                o.headY += a * 0.26F * s;
                o.neckAZ += a * 0.10F * s;
                o.jawX += a * 0.30F;
                o.lArmX += a * 0.35F;
                legs(o, 0.0F, a * 0.12F, 0.0F, a * 0.12F);
            }
            case CHASE_BURST -> {
                // sudden acceleration: a short coil backwards, then everything snaps forward
                float coil = pulse(t, 0, 5, 6, 3);
                float launch = sm((t - 5.0F) / 4.0F) * (1.0F - sm((t - 22.0F) / 16.0F));
                float ph = stridePhase(in, true), s = sin(ph);
                float a = amt * 0.4F + 0.6F;
                o.chestX += w * (-0.18F * coil + 0.48F * launch) * a;
                o.waistX += w * (-0.06F * coil + 0.20F * launch) * a;
                o.neckAX += w * (-0.10F * coil + 0.20F * launch) * a;
                o.headX += w * (-0.22F * coil - 0.10F * launch) * a;
                o.lArmX += w * (0.30F * coil + 0.65F * launch) * a;
                o.rArmX += w * (0.20F * coil + 0.35F * launch) * a;
                legs(o, w * launch * amt * 0.22F * s, w * (0.40F * coil + 0.25F * launch * Math.max(0.0F, -cos(ph))) * a,
                        -w * launch * amt * 0.22F * s, w * (0.40F * coil + 0.25F * launch * Math.max(0.0F, cos(ph))) * a);
                o.jawX += w * 0.35F * launch;
            }
            case CHASE_TILT -> {
                // for a moment the head hangs sideways, eyes still on the target
                float p = pulse(t, 3, 4, 22, 6);
                o.headZ += w * 0.75F * sg * p;
                o.headY += w * 0.20F * sg * p;
                o.neckAZ += w * 0.20F * sg * p;
                o.chestZ += w * 0.08F * sg * p;
                o.headX -= w * 0.08F * p;
            }
            case HURT_RECOIL -> {
                // small backward recoil: head and chest jerk back, the arms fly up
                float k = imp(t, 7.0F) * 1.8F;
                o.pelX -= w * 0.12F * k;
                o.waistX -= w * 0.10F * k;
                o.chestX -= w * 0.22F * k;
                o.headX -= w * 0.30F * k;
                o.lArmX += w * 0.35F * k;
                o.rArmX += w * 0.20F * k;
                o.rArmZ += w * 0.10F * k;
                o.lArmZ -= w * 0.10F * k;
                legs(o, w * 0.10F * k, w * 0.12F * k, w * 0.08F * k, w * 0.12F * k);
                o.jawX += w * 0.25F * k;
            }
            case HURT_SHOULDER -> {
                // a violent twitch of the shoulder on the side that was hit
                float tw = shake(t, 0, 28, 1.5F);
                float side = aim >= 0.0F ? 1.0F : -1.0F;
                if (side > 0) o.rArmZ += w * 0.60F * tw; else o.lArmZ -= w * 0.60F * tw;
                o.chestZ += w * 0.22F * tw * side;
                o.neckAZ -= w * 0.10F * tw * side;
                o.headZ -= w * 0.14F * tw * side;
                o.chestY += w * 0.12F * tw * side;
                o.rArmX += w * 0.15F * tw;
                o.lArmX += w * 0.15F * tw;
            }
            case HURT_HEAD_SNAP -> {
                // the head whips round toward whatever hit him and stays there, then slowly returns
                float baseYaw = clamp(in.headYawDeg * (float) (Math.PI / 180.0), -1.5F, 1.5F);
                float target = clamp(aim, -1.45F, 1.45F);
                float f = sm(t / 3.0F) * (1.0F - sm((t - 20.0F) / 12.0F));
                o.headY += w * (target - baseYaw) * f;
                o.chestY += w * target * 0.22F * f;
                o.headX -= w * 0.12F * imp(t, 8.0F) * 1.8F;
                o.headZ += w * 0.20F * sg * imp(t, 8.0F) * 1.8F;
                o.jawX += w * 0.25F * f;
            }
            case HURT_STAGGER -> {
                // a short stumble: one foot steps back, the arms go out for balance, the body wobbles
                float st = imp(t, 11.0F) * 1.6F;
                float wob = sin(t * 0.55F) * (1.0F - sm(t / 34.0F));
                legs(o, w * 0.45F * st, w * 0.30F * st, -w * 0.25F * st, w * 0.20F * st);
                o.chestX -= w * 0.20F * st;
                o.pelZ += w * 0.18F * wob;
                o.chestZ -= w * 0.16F * wob;
                o.rArmZ += w * 0.50F * st;
                o.lArmZ -= w * 0.50F * st;
                o.headX -= w * 0.15F * st;
                o.headZ += w * 0.12F * wob;
            }
            case HURT_LEAN -> {
                // the body bends sideways at the waist in a way a body should not, head curving the other way
                float side = aim >= 0.0F ? 1.0F : -1.0F;
                float L = sm(t / 8.0F) * (1.0F - sm((t - 30.0F) / 12.0F));
                o.pelZ += w * 0.28F * side * L;
                o.waistZ += w * 0.34F * side * L;
                o.chestZ += w * 0.44F * side * L;
                o.neckAZ -= w * 0.30F * side * L;
                o.headZ -= w * 0.30F * side * L;
                o.rArmZ += w * 0.18F * L;
                o.lArmZ -= w * 0.18F * L;
                legs(o, 0.0F, w * 0.10F * L, 0.0F, w * 0.10F * L);
            }
            case HURT_HEAD_SHAKE -> {
                // an angry shake of the head, the shoulders hunched, jaw open
                float d = 1.0F - sm(t / 36.0F);
                float osc = sin(t * 1.7F);
                o.headY += w * 0.60F * osc * d;
                o.headZ += w * 0.22F * sin(t * 1.7F + 1.0F) * d;
                o.chestY += w * 0.12F * sin(t * 1.7F + 0.8F) * d;
                o.jawX += w * 0.30F;
                o.rArmZ += w * 0.14F;
                o.lArmZ -= w * 0.14F;
                o.neckAX += w * 0.08F;
            }
            case REACT_ALERT -> {
                // he notices something: the head whips toward it, the shoulders rise, the body tips forward and trembles
                float baseYaw = clamp(in.headYawDeg * (float) (Math.PI / 180.0), -1.5F, 1.5F);
                float target = clamp(aim, -1.45F, 1.45F);
                float f = sm(t / 4.0F) * (1.0F - sm((t - 26.0F) / 10.0F));
                float L = sm(t / 9.0F) * (1.0F - sm((t - 28.0F) / 10.0F));
                float tr = shake(t, 0, 34, 1.9F);
                o.headY += w * (target - baseYaw) * f;
                o.chestY += w * target * 0.18F * f;
                o.chestX += w * 0.20F * L;
                o.waistX += w * 0.10F * L;
                o.neckAX += w * 0.14F * L;
                o.headX += w * 0.08F * L;
                o.headZ += w * 0.16F * sg * L + w * 0.08F * tr;
                o.rArmZ += w * 0.22F * L;
                o.lArmZ -= w * 0.22F * L;
                o.rArmX += w * 0.10F * tr;
                o.jawX += w * 0.30F * L;
                legs(o, w * 0.08F * L, w * 0.14F * L, w * 0.06F * L, w * 0.12F * L);
            }
            case REACT_RAGE -> {
                // he rears back, arms flung wide, head shaking, jaw wide, then tips violently forward into the lunge
                float baseYaw = clamp(in.headYawDeg * (float) (Math.PI / 180.0), -1.5F, 1.5F);
                float target = clamp(aim, -1.45F, 1.45F);
                float f = sm(t / 3.0F) * (1.0F - sm((t - 30.0F) / 10.0F));
                float rear = pulse(t, 0.0F, 9.0F, 22.0F, 9.0F);
                float lunge = pulse(t, 21.0F, 7.0F, 35.0F, 10.0F);
                float osc = sin(t * 2.1F);
                o.headY += w * ((target - baseYaw) * f + 0.45F * osc * rear);
                o.chestY += w * (target * 0.2F * f + 0.10F * sin(t * 2.1F + 0.7F) * rear);
                o.pelX -= w * 0.10F * rear;
                o.waistX -= w * 0.14F * rear;
                o.chestX -= w * 0.30F * rear;
                o.headX -= w * 0.34F * rear;
                o.rArmX += w * 0.50F * rear;
                o.lArmX += w * 0.50F * rear;
                o.rArmZ += w * (0.55F * rear + 0.10F * sin(t * 3.2F) * rear);
                o.lArmZ -= w * (0.55F * rear + 0.10F * sin(t * 3.2F + 1.0F) * rear);
                o.jawX += w * (0.50F * rear + 0.25F * lunge);
                o.chestX += w * 0.42F * lunge;
                o.waistX += w * 0.16F * lunge;
                o.headX += w * 0.28F * lunge;
                o.neckAX += w * 0.12F * lunge;
                legs(o, w * 0.28F * lunge, w * 0.30F * lunge, -w * 0.18F * lunge, w * 0.20F * lunge);
            }
            default -> { }
        }
    }
}
