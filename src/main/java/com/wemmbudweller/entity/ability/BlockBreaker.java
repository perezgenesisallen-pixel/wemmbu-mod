package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * While hunting, he only now and then smashes the one soft block column that really holds him up. He has to stand
 * (never crouching or crawling), be stuck for a few seconds, and then rest for a long while before he can do it again.
 */
public final class BlockBreaker {
    private BlockBreaker() {}

    /** Ticks he must stand held up in front of something before he smashes it. */
    private static final int STUCK_TICKS = 50;
    /** The opening he leaves is this many blocks high, so he can walk through it standing up. */
    private static final int ROWS = 4;

    private static final class State {
        int stuck;
        long nextAt;
    }
    private static final Map<Object, State> STATES = new WeakHashMap<>();

    public static void tick(ServerLevel level, WemmbuDwellerEntity mob, LivingEntity target) {
        if (!WemmbuConfig.BLOCK_BREAKING_ENABLED.get()) return;
        State s = STATES.computeIfAbsent(mob, k -> new State());
        boolean held = mob.getDeltaMovement().horizontalDistanceSqr() <= 0.004 && mob.posture().isStanding() && mob.onGround();
        if (!held) {
            s.stuck = Math.max(0, s.stuck - 2);   // any real movement quickly forgets that he was stuck
            return;
        }
        if (++s.stuck < STUCK_TICKS || level.getGameTime() < s.nextAt) return;
        if (!ForgeEventFactory.getMobGriefingEvent(level, mob)) return;

        Vec3 to = target.position().subtract(mob.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        if (flat < 2.0) return;
        Vec3 dir = new Vec3(to.x / flat, 0, to.z / flat);
        double maxHardness = WemmbuConfig.BLOCK_BREAK_HARDNESS.get();

        // the first column in front of him that really blocks him; if anything in it is too hard to smash he leaves it alone
        for (int step = 1; step <= 2; step++) {
            double cx = mob.getX() + dir.x * (0.7 + step * 0.6), cz = mob.getZ() + dir.z * (0.7 + step * 0.6);
            List<BlockPos> solid = new ArrayList<>();
            boolean ok = true, blocksBody = false;
            for (int dy = 0; dy < ROWS && ok; dy++) {
                BlockPos pos = BlockPos.containing(cx, mob.getY() + dy, cz);
                BlockState st = level.getBlockState(pos);
                if (st.isAir() || !st.getFluidState().isEmpty() || st.getCollisionShape(level, pos).isEmpty()) continue;
                float h = st.getDestroySpeed(level, pos);
                if (h < 0 || h > maxHardness) ok = false;
                else { solid.add(pos); if (dy < 2) blocksBody = true; }
            }
            if (!ok) return;
            if (!blocksBody) continue;   // nothing at body height: he is not held up by this column
            for (BlockPos pos : solid) level.destroyBlock(pos, true, mob);
            s.stuck = 0;
            int cd = WemmbuConfig.BLOCK_BREAK_COOLDOWN.get() * 20;
            s.nextAt = level.getGameTime() + cd + mob.getRandom().nextInt(cd / 2 + 1);
            return;
        }
    }
}
