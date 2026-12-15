package com.wemmbudweller.entity.ability;

import com.wemmbudweller.entity.ability.DwellerMotion.In;
import com.wemmbudweller.entity.ability.DwellerMotion.Out;
import com.wemmbudweller.entity.ability.DwellerRig.Node;
import com.wemmbudweller.entity.berserk.BerserkMove;
import com.wemmbudweller.entity.berserk.BerserkScream;
import com.wemmbudweller.entity.berserk.BerserkState;

/**
 * The Berserker animations as pure maths (no Minecraft classes, tested offline together with {@link DwellerMotion}).
 *
 * Every Berserker state is described as a small set of high level parameters (spine lean and twist, head pitch relative to the
 * world, arm pitch / spread / elbow, stance, fists, mouth) that is a function of the time since the state began. {@link #apply} turns
 * the parameters into the skeleton's joint angles, so the same few numbers drive all the joints consistently, and blending from
 * the pose of the previous state is just a linear blend of the parameters (the client model keeps the last parameter set).
 *
 * Conventions (same as the model): +y is down, forward is -z; positive x-rotation of a spine part leans it forward; an arm's world pitch is 0
 * hanging down, -pi/2 pointing forward and -pi straight up (the shoulder angle in the rig is that minus the spine lean).
 */
public final class BerserkPose {
    private BerserkPose() {}

    private static final float DEG = (float) (Math.PI / 180.0);
    private static final float PI = (float) Math.PI;

    // parameter indices
    static final int LEAN = 0, TWIST = 1, ROLL = 2, HPITCH = 3, HYAW = 4, HROLL = 5, NECK = 6, RP = 7, RS = 8, RE = 9, LP = 10, LS = 11, LE = 12,
            HIPR = 13, HIPL = 14, KNR = 15, KNL = 16, SPLAY = 17, RUNAMP = 18, RUNKNEE = 19, FIST = 20, MOUTH = 21, RAGE = 22, SHAKE = 23,
            BOB = 24, STEPR = 25, STEPL = 26;
    /** number of parameters (size of the snapshot the client model keeps for blending) */
    public static final int N = 27;

    /** Ticks a new state blends in over (from the parameters of the previous state). */
    public static float blendTicks(int state) {
        BerserkState s = BerserkState.byId(state);
        return switch (s) {
            case CHASE -> 9.0F;
            case RECOVERY -> 6.0F;
            case TRANSFORM -> 1.0F;
            case FERAL_SPRINT, STARE -> 8.0F;
            default -> 4.0F;
        };
    }

    // ---------------------------------------------------------------------------------------- helpers
    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private static float ease(float x) { x = clamp(x, 0.0F, 1.0F); return x * x * (3.0F - 2.0F * x); }

    /** 0 before a, 1 after b, smooth in between */
    private static float seg(float t, float a, float b) { return ease((t - a) / (b - a)); }

    private static float mix(float a, float b, float f) { return a + (b - a) * f; }

    private static float sin(float v) { return (float) Math.sin(v); }

    private static float cos(float v) { return (float) Math.cos(v); }

    private static float hash(int n) {
        float s = (float) Math.sin(n * 12.9898F) * 43758.547F;
        return (s - (float) Math.floor(s)) * 2.0F - 1.0F;
    }

    /** smooth value noise in [-1, 1]: a new random target every unit of x, eased in between */
    private static float noise(float x, int seed) {
        int i = (int) Math.floor(x);
        float f = ease(x - i);
        return mix(hash(i * 7 + seed), hash((i + 1) * 7 + seed), f);
    }

    // ---------------------------------------------------------------------------------------- parameter sets
    private static void defaults(float[] v) {
        java.util.Arrays.fill(v, 0.0F);
        v[LEAN] = 0.6F;
        v[NECK] = 0.5F;
        v[RP] = 0.08F; v[RS] = 0.10F; v[RE] = -0.25F;
        v[LP] = 0.08F; v[LS] = 0.10F; v[LE] = -0.25F;
        v[HIPR] = -0.10F; v[HIPL] = -0.06F; v[KNR] = 0.35F; v[KNL] = 0.38F; v[SPLAY] = 0.10F;
        v[MOUTH] = 0.8F; v[RAGE] = 1.0F;
    }

    /** The parameter set of the state at {@code t} ticks. */
    static void params(In in, float[] v) {
        defaults(v);
        BerserkState st = BerserkState.byId(in.berserk);
        float t = Math.max(0.0F, in.bt);
        switch (st) {
            case TRANSFORM -> transform(in, t, v);
            case CHASE -> chase(in, v);
            case FERAL_SPRINT -> feral(in, v);
            case HEAVY_PUNCH -> punch(in, t, v);
            case DOUBLE_SMASH -> smash(in, t, v);
            case RAGE_SWING -> swing(in, t, v);
            case GRAB_SLAM -> grab(in, t, v);
            case GROUND_POUND -> pound(in, t, v);
            case RAGE_LUNGE -> lunge(in, t, v);
            case RAGE_ROAR -> roar(in, t, v);
            case STARE -> stare(in, t, v);
            default -> recovery(in, t, v);
        }
    }

    private static float trackPitch(In in) { return clamp(in.headPitchDeg * DEG, -0.55F, 0.55F); }

    private static float trackYaw(In in, float lim) { return clamp(in.headYawDeg * DEG, -lim, lim); }

    // ---- Skyward Scream: exactly 30 ticks, every curve follows the loudness of the audio file
    private static void transform(In in, float t, float[] v) {
        float raise = ease(t / (BerserkScream.PEAK_SECONDS * 20.0F));
        float arch = ease((t - 1.5F) / 15.0F);
        float tense = ease(t / 2.5F);
        float loud = BerserkScream.smoothLoudness(t / 20.0F);
        float peak = (float) Math.exp(-Math.pow((t / 20.0F - BerserkScream.PEAK_SECONDS) / 0.18F, 2.0));
        v[LEAN] = mix(0.22F, -0.68F, arch);
        v[HPITCH] = mix(0.05F, -1.50F, raise);
        v[HYAW] = trackYaw(in, 1.0F) * (1.0F - raise);
        v[NECK] = 0.55F;
        v[RP] = v[LP] = mix(0.20F, -0.42F, arch);
        v[RS] = v[LS] = mix(0.10F, 0.72F, arch);
        v[RE] = v[LE] = mix(-1.05F, -0.55F, arch);
        v[FIST] = 1.0F;
        v[HIPR] = -0.06F - 0.16F * tense;
        v[HIPL] = -0.02F - 0.12F * tense;
        v[KNR] = 0.22F + 0.28F * tense;
        v[KNL] = 0.22F + 0.28F * tense;
        v[SPLAY] = 0.10F + 0.12F * tense;
        v[MOUTH] = clamp(0.10F + 1.0F * loud + 0.30F * peak, 0.0F, 1.35F);
        v[SHAKE] = (float) Math.pow(loud, 1.4) * (0.55F + 0.45F * tense);
    }

    // ---- Berserker Chase: SCP-096 inspired run, both arms straight forward, torso leaning hard into the run
    private static void chase(In in, float[] v) {
        float sp = clamp(in.runSpeed / 0.45F, 0.0F, 1.2F);
        float ph = in.runPhase;
        v[LEAN] = 0.66F + 0.40F * sp;
        v[TWIST] = 0.16F * sin(ph) * sp;
        v[ROLL] = 0.05F * sin(ph * 2.0F) * sp;
        v[HPITCH] = trackPitch(in) - 0.06F;
        v[HYAW] = trackYaw(in, 2.9F);
        v[NECK] = 0.5F;
        v[RP] = -1.50F + 0.07F * sin(ph * 2.0F + 0.3F) * sp;
        v[LP] = -1.50F + 0.07F * sin(ph * 2.0F + 2.0F) * sp;
        v[RS] = v[LS] = 0.07F;
        v[RE] = -0.07F; v[LE] = -0.07F;
        v[HIPR] = -0.12F; v[HIPL] = -0.06F;
        v[KNR] = 0.38F; v[KNL] = 0.42F;
        v[RUNAMP] = 0.22F + 0.85F * sp;
        v[RUNKNEE] = 0.15F + 1.60F * sp;
        v[FIST] = 0.0F;
        v[MOUTH] = 1.0F;
        v[BOB] = sp;
        v[SHAKE] = 0.10F;
    }

    // ---- Feral Sprint: low, four-limbed
    private static void feral(In in, float[] v) {
        float sp = clamp(in.runSpeed / 0.5F, 0.0F, 1.2F);
        float ph = in.runPhase;
        v[LEAN] = 1.36F;
        v[TWIST] = 0.24F * sin(ph) * sp;
        v[ROLL] = 0.07F * sin(ph * 2.0F) * sp;
        v[HPITCH] = clamp(trackPitch(in), -0.5F, 0.3F) - 0.62F;
        v[HYAW] = trackYaw(in, 2.9F);
        v[NECK] = 0.55F;
        v[RP] = -0.62F + 0.72F * sin(ph) * (0.35F + 0.65F * sp);
        v[LP] = -0.62F - 0.72F * sin(ph) * (0.35F + 0.65F * sp);
        v[RE] = -0.25F - 0.30F * Math.max(0.0F, sin(ph + 0.9F));
        v[LE] = -0.25F - 0.30F * Math.max(0.0F, -sin(ph + 0.9F));
        v[RS] = v[LS] = 0.10F;
        v[HIPR] = -0.80F; v[HIPL] = -0.74F;
        v[KNR] = 1.35F; v[KNL] = 1.40F;
        v[RUNAMP] = 0.50F + 0.30F * sp;
        v[RUNKNEE] = 0.55F + 0.55F * sp;
        v[SPLAY] = 0.16F;
        v[FIST] = 0.45F;
        v[MOUTH] = 1.0F;
        v[BOB] = sp * 1.3F;
        v[SHAKE] = 0.14F;
    }

    // ---- Heavy Punch (16 ticks, fist lands on tick 12)
    private static void punch(In in, float t, float[] v) {
        float wind = seg(t, 0, BerserkMove.PUNCH_WIND);
        float strike = seg(t, BerserkMove.PUNCH_WIND, BerserkMove.PUNCH_HIT);
        float follow = seg(t, 13, 16);
        v[TWIST] = mix(mix(0.0F, 1.05F, wind), -0.55F, strike);
        v[TWIST] = mix(v[TWIST], -0.20F, follow);
        v[LEAN] = mix(mix(mix(0.66F, 0.80F, wind), 1.02F, strike), 0.85F, follow);
        v[RP] = mix(mix(-1.50F, 0.15F, wind), -1.55F, strike);
        v[RE] = mix(mix(-0.07F, -1.95F, wind), -0.05F, strike);
        v[RS] = mix(mix(0.07F, 0.16F, wind), 0.02F, strike);
        v[LP] = mix(mix(-1.50F, -1.15F, wind), -0.55F, strike);
        v[LE] = mix(mix(-0.07F, -1.75F, wind), -1.25F, strike);
        v[LS] = 0.10F;
        v[FIST] = ease(t / 3.0F);
        v[HIPR] = mix(mix(-0.12F, 0.55F, wind), -0.10F, strike);
        v[HIPL] = mix(mix(-0.06F, -0.55F, wind), -0.80F, strike);
        v[KNR] = mix(0.40F, 0.62F, wind);
        v[KNL] = mix(0.42F, 0.78F, wind);
        v[SPLAY] = 0.18F;
        v[HPITCH] = trackPitch(in) + 0.05F;
        v[HYAW] = trackYaw(in, 2.9F);
        v[MOUTH] = 1.0F;
        v[SHAKE] = 0.12F + 0.25F * strike * (1.0F - follow);
    }

    // ---- Double-Arm Smash (26 ticks, impact on tick 18)
    private static void smash(In in, float t, float[] v) {
        float raise = seg(t, 0, BerserkMove.SMASH_RAISE);
        float slam = seg(t, BerserkMove.SMASH_SLAM, BerserkMove.SMASH_HIT);
        float rec = seg(t, 21, 26);
        float quiver = (t > 12 && t < BerserkMove.SMASH_SLAM) ? sin(t * 5.0F) * 0.04F : 0.0F;
        v[LEAN] = mix(mix(mix(0.66F, -0.30F, raise), 1.18F, slam), 0.75F, rec);
        v[RP] = v[LP] = mix(mix(mix(-1.50F, -2.95F, raise), -0.42F, slam), -1.15F, rec) + quiver;
        v[RE] = v[LE] = mix(mix(-0.07F, -0.35F, raise), -0.06F, slam);
        v[RS] = v[LS] = mix(mix(0.07F, 0.20F, raise), 0.03F, slam);
        v[FIST] = ease(t / 4.0F);
        v[HPITCH] = mix(mix(trackPitch(in), -0.75F, raise), 0.40F, slam);
        v[HYAW] = trackYaw(in, 2.9F) * (1.0F - raise * 0.5F);
        v[HIPR] = mix(mix(-0.12F, -0.05F, raise), -0.62F, slam);
        v[HIPL] = mix(mix(-0.06F, -0.05F, raise), -0.55F, slam);
        v[KNR] = v[KNL] = mix(mix(0.38F, 0.30F, raise), 0.95F, slam);
        v[SPLAY] = 0.20F;
        v[MOUTH] = 1.1F;
        v[SHAKE] = 0.12F + 0.35F * raise * (1.0F - slam) + 0.3F * slam * (1.0F - rec);
    }

    // ---- Rage Swing (22 ticks, arms sweep across 1.5 rad to his right .. 1.5 rad to his left, damage window 11..17)
    private static void swing(In in, float t, float[] v) {
        float wind = seg(t, 0, BerserkMove.SWING_WIND);
        float sweep = seg(t, BerserkMove.SWING_WIND, BerserkMove.SWING_END);
        float rel = seg(t, 18, 22);
        float ang = t < BerserkMove.SWING_WIND ? BerserkMove.SWING_SPAN * wind : BerserkMove.swingAngle(t);
        ang = mix(ang, -0.35F, rel);
        v[TWIST] = ang / 0.75F;
        v[LEAN] = mix(mix(0.66F, 0.92F, wind), 0.80F, rel);
        v[RP] = v[LP] = -1.50F;
        v[RE] = v[LE] = mix(mix(-0.07F, -0.65F, wind), -0.05F, sweep);
        v[RS] = v[LS] = mix(0.07F, 0.14F, sweep);
        v[FIST] = 0.55F;
        v[HIPR] = -0.40F; v[HIPL] = -0.30F;
        v[KNR] = v[KNL] = 0.72F;
        v[SPLAY] = mix(0.12F, 0.34F, wind);
        v[HPITCH] = trackPitch(in) + 0.05F;
        v[HYAW] = trackYaw(in, 2.9F);
        v[MOUTH] = 1.0F;
        v[SHAKE] = 0.15F + 0.3F * sweep * (1.0F - rel);
    }

    // ---- Grab / Body Slam (38 ticks: lunge and reach, the hands close on tick 9, lift, slam on tick 29)
    // The keyframes were fitted offline (tools/berserk_preview/GrabFit) so that on tick 9 the hands are at the victim's chest in front of him,
    // at the top of the lift the victim is held in front of and above the head without touching him, and no forearm goes through the head or chest.
    // BerserkHold tabulates the point between the palms of this very pose: the server holds the victim there.
    private static void grab(In in, float t, float[] v) {
        float reach = seg(t, 0, BerserkMove.GRAB_REACH);
        float close = seg(t, BerserkMove.GRAB_CHECK, BerserkMove.GRAB_CHECK + 2);
        float lift = seg(t, BerserkMove.GRAB_CHECK, BerserkMove.GRAB_LIFT_END);
        float slam = seg(t, BerserkMove.GRAB_SLAM_START, BerserkMove.GRAB_HIT);
        float rec = seg(t, 32, 38);
        float strain = (t > BerserkMove.GRAB_LIFT_END && t < BerserkMove.GRAB_SLAM_START) ? sin(t * 4.0F) * 0.05F : 0.0F;
        float lunge = reach * (1.0F - lift) * (1.0F - slam);     // deep lunging stance while he reaches, standing up as he lifts
        v[LEAN] = mix(mix(mix(mix(0.66F, 1.15F, reach), -0.20F, lift), 1.15F, slam), 0.75F, rec);
        v[RP] = v[LP] = mix(mix(mix(mix(-1.50F, -1.15F, reach), -2.25F, lift), -0.48F, slam), -1.2F, rec) + strain;
        v[RS] = v[LS] = mix(mix(mix(0.07F, 0.30F, reach), 0.06F, close), 0.12F, lift) * (1.0F - slam * 0.6F);
        v[RE] = v[LE] = mix(mix(mix(-0.05F, 0.0F, reach), -0.12F, close), 0.0F, lift) * (1.0F - slam * 0.8F);
        v[FIST] = mix(0.05F, 0.85F, close) * (1.0F - rec);
        v[HIPR] = mix(0.35F, -0.20F, slam) * (1.0F - rec) - 0.12F * rec + 0.30F * lunge;
        v[HIPL] = mix(-0.62F, -0.30F, slam) * (1.0F - rec) - 0.06F * rec - 0.45F * lunge;
        v[KNR] = mix(0.55F, 0.80F, slam) + 0.50F * lunge;
        v[KNL] = mix(0.75F, 0.85F, slam) + 0.70F * lunge;
        v[SPLAY] = 0.20F;
        v[HPITCH] = mix(mix(mix(trackPitch(in) + 0.1F, -0.85F, lift), 0.45F, slam), 0.0F, rec);
        v[HYAW] = trackYaw(in, 2.9F) * (1.0F - lift);
        v[MOUTH] = 1.15F;
        v[SHAKE] = 0.14F + 0.35F * lift * (1.0F - slam);
    }

    // ---- Ground Pound (34 ticks, impact on tick 22)
    private static void pound(In in, float t, float[] v) {
        float raise = seg(t, 0, BerserkMove.POUND_RAISE);
        float slam = seg(t, BerserkMove.POUND_RAISE, BerserkMove.POUND_HIT);
        float rec = seg(t, 27, 34);
        float hop = seg(t, 12, 19) * (1.0F - slam);
        v[LEAN] = mix(mix(mix(0.66F, -0.52F, raise), 1.28F, slam), 0.75F, rec);
        v[RP] = v[LP] = mix(mix(mix(-1.50F, -3.05F, raise), -0.38F, slam), -1.1F, rec);
        v[RE] = v[LE] = mix(mix(-0.07F, -0.12F, raise), -0.05F, slam);
        v[RS] = v[LS] = mix(mix(0.07F, 0.16F, raise), 0.03F, slam);
        v[FIST] = ease(t / 5.0F);
        v[HPITCH] = mix(mix(trackPitch(in), -1.10F, raise), 0.5F, slam);
        v[HYAW] = trackYaw(in, 2.9F) * (1.0F - raise * 0.6F);
        v[HIPR] = mix(mix(-0.12F, -0.95F, hop), -0.70F, slam);
        v[HIPL] = mix(mix(-0.06F, -0.80F, hop), -0.62F, slam);
        v[KNR] = mix(mix(0.40F, 1.25F, hop), 1.00F, slam);
        v[KNL] = mix(mix(0.42F, 1.20F, hop), 1.00F, slam);
        v[SPLAY] = 0.22F;
        v[MOUTH] = 1.25F;
        v[SHAKE] = 0.15F + 0.45F * raise * (1.0F - slam) + 0.35F * slam * (1.0F - rec);
    }

    // ---- Rage Lunge (24 ticks, forward burst on ticks 11..17)
    private static void lunge(In in, float t, float[] v) {
        float crouch = seg(t, 0, BerserkMove.LUNGE_CROUCH);
        float go = seg(t, BerserkMove.LUNGE_CROUCH, BerserkMove.LUNGE_CROUCH + 4);
        float rec = seg(t, 17, 24);
        v[LEAN] = mix(mix(mix(0.66F, 1.15F, crouch), 1.38F, go), 0.80F, rec);
        v[RP] = v[LP] = mix(mix(mix(-1.50F, 0.55F, crouch), -1.46F, go), -1.30F, rec);
        v[RE] = v[LE] = mix(mix(-0.07F, -0.45F, crouch), -0.05F, go);
        v[RS] = v[LS] = mix(0.07F, 0.16F, go);
        v[FIST] = 0.30F * go;
        v[HIPR] = mix(mix(mix(-0.12F, -1.00F, crouch), 0.85F, go), -0.12F, rec);
        v[HIPL] = mix(mix(mix(-0.06F, -1.00F, crouch), -1.10F, go), -0.06F, rec);
        v[KNR] = mix(mix(mix(0.38F, 1.80F, crouch), 0.15F, go), 0.40F, rec);
        v[KNL] = mix(mix(mix(0.42F, 1.80F, crouch), 0.85F, go), 0.42F, rec);
        v[SPLAY] = 0.16F;
        v[HPITCH] = trackPitch(in) - 0.15F * go;
        v[HYAW] = trackYaw(in, 2.9F);
        v[MOUTH] = 1.1F;
        v[SHAKE] = 0.2F + 0.2F * go * (1.0F - rec);
    }

    // ---- Rage Roar (30 ticks): a second, shorter roar at the sky
    private static void roar(In in, float t, float[] v) {
        float raise = seg(t, 0, 5) * (1.0F - seg(t, 25, 30));
        v[LEAN] = mix(0.60F, -0.46F, raise);
        v[HPITCH] = mix(trackPitch(in), -1.32F, raise);
        v[HYAW] = trackYaw(in, 2.9F) * (1.0F - raise);
        v[RP] = v[LP] = mix(-1.5F, -1.85F, raise);
        v[RS] = v[LS] = mix(0.07F, 0.62F, raise);
        v[RE] = v[LE] = mix(-0.07F, -0.42F, raise);
        v[FIST] = raise;
        v[HIPR] = -0.14F; v[HIPL] = -0.10F;
        v[KNR] = v[KNL] = 0.40F + 0.15F * raise;
        v[SPLAY] = 0.10F + 0.14F * raise;
        v[MOUTH] = 0.2F + 1.15F * raise;
        v[SHAKE] = 0.65F * raise;
    }

    // ---- Unsettling Stare (40 ticks): stands still, head cocked, locked on the player
    private static void stare(In in, float t, float[] v) {
        float f = seg(t, 0, 6);
        v[LEAN] = mix(0.66F, 0.28F, f) + 0.20F * seg(t, 6, 38);
        v[HPITCH] = trackPitch(in) + 0.05F;
        v[HYAW] = trackYaw(in, 2.9F);
        v[HROLL] = 0.5F * f + sin(t * 3.7F) * 0.025F;
        v[RP] = mix(-1.50F, 0.05F, f);
        v[LP] = mix(-1.50F, 0.10F, f);
        v[RE] = mix(-0.07F, -0.18F, f);
        v[LE] = mix(-0.07F, -0.22F, f);
        v[RS] = v[LS] = mix(0.07F, 0.14F, f);
        v[FIST] = 0.8F * f;
        v[KNR] = v[KNL] = 0.28F;
        v[HIPR] = -0.08F; v[HIPL] = -0.05F;
        v[MOUTH] = 0.12F;
        v[SHAKE] = 0.05F;
    }

    // ---- Recovery: arms hang, chest heaves
    private static void recovery(In in, float t, float[] v) {
        float pant = sin(t * 0.95F);
        v[LEAN] = 0.62F + 0.05F * pant;
        v[RP] = 0.12F + 0.03F * pant; v[LP] = 0.14F + 0.03F * pant;
        v[RE] = -0.30F; v[LE] = -0.32F;
        v[RS] = v[LS] = 0.12F;
        v[FIST] = 0.35F;
        v[HPITCH] = trackPitch(in) + 0.35F;
        v[HYAW] = trackYaw(in, 2.9F);
        v[HIPR] = -0.10F; v[HIPL] = -0.06F;
        v[KNR] = 0.42F; v[KNL] = 0.45F;
        v[SPLAY] = 0.18F;
        v[MOUTH] = 0.55F + 0.30F * Math.abs(pant);
        v[SHAKE] = 0.10F;
    }

    // ---------------------------------------------------------------------------------------- applying it
    /**
     * Writes the Berserker pose of {@code in.berserk} at {@code in.bt} into {@code o} (replacing the standing pose from {@code body()}),
     * blended from {@code in.blendFrom} over {@code in.blendT} if the client provides the parameters of the previous state.
     * The legs' height is decided afterwards by {@link DwellerMotion#compute}, and the hands by {@link #finish}.
     */
    static void apply(In in, Out o) {
        float[] v = o.bp;
        params(in, v);
        if (in.blendFrom != null && in.blendT < 1.0F) {
            float f = ease(in.blendT);
            for (int i = 0; i < N; i++) v[i] = in.blendFrom[i] + (v[i] - in.blendFrom[i]) * f;
        }
        solve(in, v, o);
    }

    private static void solve(In in, float[] v, Out o) {
        float age = in.age;
        // ---- spine
        float lean = v[LEAN];
        o.pelX = lean * 0.22F;
        o.waistX = lean * 0.34F;
        o.chestX = lean * 0.44F;
        float tw = v[TWIST];
        o.pelY = -0.15F * tw;
        o.waistY = 0.35F * tw;
        o.chestY = 0.55F * tw;
        o.pelZ = v[ROLL] * 0.3F;
        o.waistZ = v[ROLL] * 0.3F - 0.02F;
        o.chestZ = v[ROLL] * 0.4F + 0.05F;
        float spine = o.pelX + o.waistX + o.chestX;
        // ---- neck and head: v[HPITCH] is the head's pitch in the world, v[HYAW] its yaw relative to the legs
        float total = v[HPITCH] - spine;
        float share = v[NECK];
        o.neckAX = total * 0.5F * share;
        o.neckBX = total * 0.5F * share;
        o.headX = total * (1.0F - share) + 0.0F;
        float chestYaw = o.pelY + o.waistY + o.chestY;
        float hy = clamp(v[HYAW] - chestYaw, -3.0F, 3.0F);
        o.neckAY = hy * 0.30F;
        o.neckBY = hy * 0.30F;
        o.headY = hy * 0.40F;
        o.neckAZ = v[HROLL] * 0.3F + 0.03F;
        o.neckBZ = v[HROLL] * 0.3F;
        o.headZ = v[HROLL] * 0.4F + 0.05F;

        // ---- arms: world pitch -> shoulder angle, outward spread resolved for the arm's current pitch
        float ra = v[RP] - spine, la = v[LP] - spine;
        o.rArmX = ra;
        o.lArmX = la;
        float rs = v[RS], ls = v[LS];
        o.rArmY = -rs * sin(ra);
        o.rArmZ = rs * cos(ra);
        o.lArmY = ls * sin(la);
        o.lArmZ = -ls * cos(la);
        o.rElbowX = v[RE];
        o.lElbowX = v[LE];
        o.rWristX = 0.08F; o.lWristX = 0.08F;
        o.rWristZ = 0.0F; o.lWristZ = 0.0F;
        o.rHandY = -1.25F;      // palms face inwards, like a grab
        o.lHandY = 1.25F;
        float fist = v[FIST];
        for (int i = 0; i < 4; i++) {
            float tremor = sin(age * 0.9F + i * 1.7F) * 0.03F * (1.0F - fist * 0.6F);
            o.rFingA[i] = mix(-0.20F - 0.06F * i, -1.25F, fist) + tremor;
            o.rFingB[i] = mix(-0.28F - 0.03F * i, -1.35F, fist) + tremor;
            o.lFingA[i] = mix(-0.20F - 0.06F * i, -1.25F, fist) - tremor;
            o.lFingB[i] = mix(-0.28F - 0.03F * i, -1.35F, fist) - tremor;
        }
        o.rThumbA = mix(-0.25F, -1.45F, fist); o.rThumbB = mix(-0.10F, -0.5F, fist);
        o.lThumbA = o.rThumbA; o.lThumbB = o.rThumbB;

        // ---- legs: a base stance plus the run cycle (hips swing against each other, knees lift on the forward swing)
        float ph = in.runPhase;
        float s = sin(ph), c = cos(ph);
        float amp = v[RUNAMP];
        float fwdR = Math.max(0.0F, -c), fwdL = Math.max(0.0F, c);
        o.rHipX = v[HIPR] + amp * s;
        o.lHipX = v[HIPL] - amp * s;
        o.rKneeX = v[KNR] + v[RUNKNEE] * fwdR;
        o.lKneeX = v[KNL] + v[RUNKNEE] * fwdL;
        o.rAnkleX = -(o.rHipX + o.rKneeX) * 0.85F + 0.12F * fwdR;
        o.lAnkleX = -(o.lHipX + o.lKneeX) * 0.85F + 0.12F * fwdL;
        o.rHipZ = 0.07F + v[SPLAY] * 0.5F;
        o.lHipZ = -0.05F - v[SPLAY] * 0.5F;
        o.rHipY = -0.10F;
        o.lHipY = 0.05F;
        // ---- face drivers
        o.mouth = v[MOUTH];
        o.rage = v[RAGE];
        o.jawX = 0.05F + 0.55F * Math.min(1.3F, v[MOUTH]);
        // ---- cloth streams back with the lean
        o.ragA = -lean * 0.4F + sin(age * 0.5F) * 0.08F;
        o.ragB = -lean * 0.4F + sin(age * 0.5F + 2.0F) * 0.08F;
        o.cape = 0.2F + lean * 0.5F + sin(age * 0.4F) * 0.1F;
        o.shake = v[SHAKE];
    }

    // ---------------------------------------------------------------------------------------- after the feet were snapped to the floor
    /**
     * Last step: the body bounce of the run, the tremor of the scream, the violent head shake (if this one has it) and the hands kept out of
     * the floor. Called after {@code rootY} was computed from the feet.
     */
    static void finish(In in, Out o) {
        float age = in.age;
        float shk = o.shake;
        BerserkState st = BerserkState.byId(in.berserk);
        // body bounce while running: up in the flight phase of the stride, never below the floor
        if (st.isRunning() && in.grounded) {
            float bob = o.bp[BOB];
            o.rootY -= bob * (0.4F + 1.25F * Math.abs(sin(in.runPhase)));
        }
        // trembling of the whole body, strongest with the loudest part of the scream
        if (shk > 0.001F) {
            float a = shk * 0.06F;
            o.chestX += a * sin(age * 5.9F);
            o.chestZ += a * sin(age * 4.3F + 1.0F);
            o.waistX += a * 0.6F * sin(age * 6.7F + 2.0F);
            o.rArmX += a * 0.9F * sin(age * 6.1F + 0.5F);
            o.lArmX += a * 0.9F * sin(age * 5.3F + 1.7F);
            o.rootY += shk * 0.35F * sin(age * 4.1F);
        }
        // the violent head shake (25% roll on activation): smooth random targets every ~2 ticks plus sudden jerks, added on top of the tracking angles
        if (in.headShake) {
            float k = 0.45F + 0.55F * Math.max(shk, 0.35F);
            if (st == BerserkState.TRANSFORM || st.isRunning()) k = 1.0F;
            float x = age * 0.5F;
            float jerkT = age / 13.0F + hash(in.id) * 5.0F;
            float jerkPhase = jerkT - (float) Math.floor(jerkT);
            float jerk = (float) Math.exp(-jerkPhase * 9.0F) * hash((int) Math.floor(jerkT) * 3 + in.id);
            float dx = (0.28F * noise(x, 11 + in.id) + 0.18F * jerk) * k;
            float dy = (0.80F * noise(x * 0.9F, 29 + in.id) + 0.55F * jerk) * k;
            float dz = (0.50F * noise(x * 1.1F, 47 + in.id) - 0.30F * jerk) * k;
            o.headX = clamp(o.headX + dx, -1.9F, 1.1F);
            o.headY = clamp(o.headY + dy, -2.4F, 2.4F);
            o.headZ = clamp(o.headZ + dz, -1.0F, 1.0F);
            o.neckAY += dy * 0.35F;
            o.neckBZ += dz * 0.3F;
            o.neckBX += dx * 0.3F;
        }
        limitHands(o);
        BerserkFace.limitHead(o);              // the head never sinks into the chest, whatever the pose and the shake ask for
        BerserkFace.reach(o);                  // last, so it sees the final head and neck angles (how far the jaw and the mouth may stretch)
    }

    /** The lowest fingertip of each hand (model px, +y down): {right, left}. */
    private static double[] lowestTips(Out o) {
        Node root = Node.root(o.rootY);
        Node pel = root.child(DwellerRig.PELVIS, o.pelX, o.pelY, o.pelZ);
        Node waist = pel.child(DwellerRig.WAIST, o.waistX, o.waistY, o.waistZ);
        Node chest = waist.child(DwellerRig.CHEST, o.chestX, o.chestY, o.chestZ);
        double[] res = new double[2];
        for (int side = 0; side < 2; side++) {
            boolean r = side == 0;
            Node arm = chest.child(r ? DwellerRig.R_ARM : DwellerRig.L_ARM, r ? o.rArmX : o.lArmX, r ? o.rArmY : o.lArmY, r ? o.rArmZ : o.lArmZ);
            Node fore = arm.child(DwellerRig.ELBOW, r ? o.rElbowX : o.lElbowX, 0, 0);
            Node wrist = fore.child(DwellerRig.WRIST, r ? o.rWristX : o.lWristX, 0, r ? o.rWristZ : o.lWristZ);
            Node hand = wrist.child(new double[]{0, 0, 0}, 0, r ? o.rHandY : o.lHandY, 0);
            double low = hand.point(0, DwellerRig.PALM_BOTTOM, 0)[1];
            for (int i = 0; i < 4; i++) {
                Node a = hand.child(new double[]{DwellerRig.FINGER_X[i], DwellerRig.PALM_BOTTOM, 0}, r ? o.rFingA[i] : o.lFingA[i], 0, 0);
                Node b = a.child(new double[]{0, DwellerRig.FINGER_A, 0}, r ? o.rFingB[i] : o.lFingB[i], 0, 0);
                low = Math.max(low, b.point(0, DwellerRig.FINGER_B, 0)[1]);
            }
            res[side] = low;
        }
        return res;
    }

    /** Hands never dig into the floor: if a fingertip would, the elbow bends (shortening the arm) and the shoulder lifts it. */
    private static void limitHands(Out o) {
        for (int i = 0; i < 18; i++) {
            double[] low = lowestTips(o);
            boolean any = false;
            if (low[0] > DwellerRig.GROUND - 0.2) { o.rElbowX -= 0.07F; o.rArmX -= 0.025F; any = true; }
            if (low[1] > DwellerRig.GROUND - 0.2) { o.lElbowX -= 0.07F; o.lArmX -= 0.025F; any = true; }
            if (!any) return;
        }
    }
}
