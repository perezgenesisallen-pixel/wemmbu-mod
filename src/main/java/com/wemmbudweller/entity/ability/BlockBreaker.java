package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

/** While hunting, smashes soft blocks (low hardness) that stand between him and his target. */
public final class BlockBreaker {
    private BlockBreaker() {}

    public static void tick(ServerLevel level, WemmbuDwellerEntity mob, LivingEntity target) {
        if (!WemmbuConfig.BLOCK_BREAKING_ENABLED.get() || mob.tickCount % 6 != 0) return;
        if (mob.getDeltaMovement().horizontalDistanceSqr() > 0.004) return;   // only when he is actually held up
        if (!ForgeEventFactory.getMobGriefingEvent(level, mob)) return;
        Vec3 to = target.position().subtract(mob.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        if (flat < 1.0) return;
        Vec3 dir = new Vec3(to.x / flat, 0, to.z / flat);
        double maxHardness = WemmbuConfig.BLOCK_BREAK_HARDNESS.get();
        for (int step = 1; step <= 2; step++) {
            for (int dy = 0; dy < 3; dy++) {
                BlockPos pos = BlockPos.containing(mob.getX() + dir.x * (0.7 + step * 0.6), mob.getY() + dy, mob.getZ() + dir.z * (0.7 + step * 0.6));
                BlockState st = level.getBlockState(pos);
                if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                float h = st.getDestroySpeed(level, pos);
                if (h < 0 || h > maxHardness) continue;
                level.destroyBlock(pos, true, mob);
            }
        }
    }
}
