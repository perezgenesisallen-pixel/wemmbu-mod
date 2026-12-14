package com.wemmbudweller.client.face;

import com.wemmbudweller.entity.DwellerAnimatable;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.ability.AttackType;
import com.wemmbudweller.entity.ability.DwellerMotion;
import com.wemmbudweller.entity.berserk.BerserkFlags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client-side owner of one {@link FaceMotion} per Dweller. The model's setupAnim updates it once per frame (so the
 * jaw can follow the mouth) and the face render layer then reads the same result. Everything it needs is synced from the
 * server (AI state + the world time it began, hunt start, attack tick, despawn fade), so every player sees the same face.
 */
public final class FaceCache {
    private static final class Slot {
        final FaceMotion motion = new FaceMotion();
        final FaceMotion.In in = new FaceMotion.In();
    }

    private static final Map<Object, Slot> SLOTS = new WeakHashMap<>();
    private static final double GAZE_RANGE = 28.0;

    private FaceCache() {}

    private static Slot slot(Object e) { return SLOTS.computeIfAbsent(e, k -> new Slot()); }

    /** The face as computed for the latest frame (null if none was computed yet). */
    public static FaceMotion.Face current(Object e) {
        Slot s = SLOTS.get(e);
        return s == null ? null : s.motion.current();
    }

    /** The world time (ticks incl. partial tick) the current face was computed for. */
    public static double nowOf(Object e) {
        Slot s = SLOTS.get(e);
        return s == null ? 0.0 : s.in.now;
    }

    public static <T extends Mob & DwellerAnimatable> FaceMotion.Face update(T e, float age, DwellerMotion.Out o) {
        Slot s = slot(e);
        FaceMotion.In in = s.in;
        float partial = age - e.tickCount;
        double now = e.level().getGameTime() + partial;
        DwellerState st = e.getDwellerState();
        in.id = e.getId();
        in.now = now;
        in.state = st.id();
        in.sinceState = now - e.getStateSince();
        in.hunting = e.isHuntingMode();
        in.sinceHunt = in.hunting && e.getHuntSince() >= 0 ? now - e.getHuntSince() : -1.0;
        in.glitch = e.getGlitchTicks() > 0;
        in.twitch = e.getTwitchTicks() > 0;
        in.missed = e.isAttackMissed();
        int atk = e.getAttackTick();
        in.atk = atk >= 0 ? atk + partial : -1.0F;
        AttackType type = e.getAttackType();
        in.impacts = type.impacts;
        in.swings = type.swingTicks;
        float fade = 0.0F;
        if (e.getFadeSince() >= 0) fade = Mth.clamp((float) (now - e.getFadeSince()) / 60.0F, 0.0F, 1.0F);
        if (e.deathTime > 0) fade = Math.max(fade, Mth.clamp((e.deathTime + partial) / 16.0F, 0.0F, 1.0F));
        in.fade = fade;

        // Berserker Fury Mode: the rage expression, the screaming mouth (stretch and chest clearance come from the pose) and the red-eye roll
        in.rage = o.rage;
        in.mouth = o.mouth;
        in.mouthReach = o.mouthReach;
        in.jawReach = o.jawReach;
        in.redEyes = BerserkFlags.has(e.getBerserkFlags(), BerserkFlags.RED_EYES);

        // eyes follow the nearest player (client-local; everything else is deterministic from synced data)
        Player p = e.level().getNearestPlayer(e, GAZE_RANGE);
        in.playerNear = p != null;
        if (p != null) {
            Vec3 eye = e.getEyePosition(partial);
            Vec3 to = p.getEyePosition(partial).subtract(eye);
            double horiz = Math.sqrt(to.x * to.x + to.z * to.z);
            float yawToPlayer = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
            float pitchToPlayer = (float) (-Mth.atan2(to.y, horiz) * Mth.RAD_TO_DEG);
            float headYaw = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) + (o.pelY + o.waistY + o.chestY + o.neckAY + o.neckBY + o.headY) * Mth.RAD_TO_DEG;
            float headPitch = (o.pelX + o.waistX + o.chestX + o.neckAX + o.neckBX + o.headX) * Mth.RAD_TO_DEG;
            in.gazeYawDeg = Mth.wrapDegrees(yawToPlayer - headYaw);
            in.gazePitchDeg = pitchToPlayer - headPitch;
        } else {
            in.gazeYawDeg = 0.0F;
            in.gazePitchDeg = 0.0F;
        }
        return s.motion.update(in);
    }
}
