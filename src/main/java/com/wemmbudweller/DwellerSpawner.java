package com.wemmbudweller;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Natural spawning: every interval (default 1 minute) each survival player gets one roll, 10% by day and 25% at night.
 * A success places one Dweller 24-40 blocks away on open ground, unless one is already within 128 blocks.
 */
public final class DwellerSpawner {
    private DwellerSpawner() {}

    public static void tick(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD || !WemmbuConfig.NATURAL_SPAWNING.get()) return;
        if (level.getGameTime() % WemmbuConfig.SPAWN_INTERVAL_TICKS.get() != 0) return;
        double chance = level.isNight() ? WemmbuConfig.SPAWN_CHANCE_NIGHT.get() : WemmbuConfig.SPAWN_CHANCE_DAY.get();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || (p.isCreative() && !WemmbuConfig.TARGET_CREATIVE_PLAYERS.get())) continue;
            if (level.random.nextDouble() >= chance) continue;
            if (!level.getEntitiesOfClass(WemmbuDwellerEntity.class, p.getBoundingBox().inflate(128)).isEmpty()) continue;
            trySpawn(level, p);
        }
    }

    private static void trySpawn(ServerLevel level, ServerPlayer p) {
        for (int attempt = 0; attempt < 12; attempt++) {
            double ang = level.random.nextDouble() * Math.PI * 2;
            double dist = 24 + level.random.nextDouble() * 16;
            int x = (int) Math.floor(p.getX() + Math.cos(ang) * dist), z = (int) Math.floor(p.getZ() + Math.sin(ang) * dist);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.getFluidState(pos.below()).isEmpty() || !level.getBlockState(pos.below()).isSolid()) continue;
            WemmbuDwellerEntity d = ModEntities.WEMMBU_DWELLER.get().create(level);
            if (d == null) return;
            d.moveTo(x + 0.5, y, z + 0.5, level.random.nextFloat() * 360F, 0F);
            AABB box = d.getBoundingBox();
            if (!level.noCollision(d, box) || level.containsAnyLiquid(box)) { d.discard(); continue; }
            d.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
            level.addFreshEntity(d);
            return;
        }
    }
}
