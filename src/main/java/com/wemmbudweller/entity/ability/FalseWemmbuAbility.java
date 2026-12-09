package com.wemmbudweller.entity.ability;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.FalseWemmbuEntity;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ai.DwellerSpots;
import com.wemmbudweller.network.GlitchPulsePacket;
import com.wemmbudweller.network.ModNetwork;
import com.wemmbudweller.registry.ModEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Periodically places a decoy silhouette in the open where only the target can see it. */
public final class FalseWemmbuAbility {
    private int cooldown = 600;

    public void tick(ServerLevel level, WemmbuDwellerEntity owner, ServerPlayer target, boolean hunting) {
        if (cooldown > 0) { cooldown--; return; }
        resetCooldown(level);
        if (!WemmbuConfig.FALSE_WEMMBU_ENABLED.get() || hunting) return;
        spawnFor(level, owner, target);
    }

    public void resetCooldown(ServerLevel level) {
        int lo = WemmbuConfig.FALSE_WEMMBU_MIN_INTERVAL.get(), hi = Math.max(lo, WemmbuConfig.FALSE_WEMMBU_MAX_INTERVAL.get());
        cooldown = Mth.randomBetweenInclusive(level.random, lo, hi);
    }

    /** @return true if a decoy was created. */
    public boolean spawnFor(ServerLevel level, WemmbuDwellerEntity owner, ServerPlayer target) {
        return spawnFor(level, owner, target, WemmbuConfig.DOPPELGANGER_ENABLED.get() && level.random.nextDouble() < WemmbuConfig.DOPPELGANGER_CHANCE.get());
    }

    /** @param doppelganger true to spawn a copy of the player instead of a Wemmbu silhouette */
    public boolean spawnFor(ServerLevel level, WemmbuDwellerEntity owner, ServerPlayer target, boolean doppelganger) {
        EntityType<? extends FalseWemmbuEntity> type = doppelganger ? ModEntities.DOPPELGANGER.get() : ModEntities.FALSE_WEMMBU.get();
        boolean already = !level.getEntitiesOfClass(FalseWemmbuEntity.class, target.getBoundingBox().inflate(80),
                f -> target.getUUID().equals(f.getTargetUUID())).isEmpty();
        if (already) return false;
        Optional<Vec3> spot = DwellerSpots.findWatchSpot(level, type.getDimensions(), target.position(), target, 14, 30, 12);
        if (spot.isEmpty()) return false;
        FalseWemmbuEntity f = type.create(level);
        if (f == null) return false;
        Vec3 p = spot.get();
        f.moveTo(p.x, p.y, p.z, 0, 0);
        f.setTargetUUID(target.getUUID());
        f.setLifetime(300 + level.random.nextInt(300));
        level.addFreshEntity(f);
        ModNetwork.sendTo(target, new GlitchPulsePacket(6, 0.4F));
        return true;
    }
}
