package com.wemmbudweller.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** Searches for positions: standable ground, hidden spots, open watch spots and peripheral-vision spots. */
public final class DwellerSpots {
    private DwellerSpots() {}

    /** Finds ground at (x,z) close to nearY where an entity of the given size fits. */
    public static Optional<Vec3> findStandable(ServerLevel level, EntityDimensions dims, double x, double z, double nearY) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        if (!level.hasChunkAt(new BlockPos(bx, (int) nearY, bz))) return Optional.empty();
        int top = Mth.floor(nearY) + 8;
        int bottom = Math.max(level.getMinBuildHeight() + 1, Mth.floor(nearY) - 12);
        for (int y = top; y >= bottom; y--) {
            BlockPos below = new BlockPos(bx, y - 1, bz);
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) continue;
            AABB box = dims.makeBoundingBox(bx + 0.5, y, bz + 0.5);
            if (level.noCollision(box) && !level.containsAnyLiquid(box)) {
                return Optional.of(new Vec3(bx + 0.5, y, bz + 0.5));
            }
        }
        return Optional.empty();
    }

    /** True if a block stops sight between the player's eyes and the point. */
    public static boolean isBlocked(ServerLevel level, Player player, Vec3 point) {
        return level.clip(new ClipContext(player.getEyePosition(), point, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS;
    }

    /** Visible from the player's eyes (head and chest both unobstructed). */
    public static boolean isExposed(ServerLevel level, Player player, Vec3 feet, double height) {
        return !isBlocked(level, player, feet.add(0, height * 0.9, 0)) && !isBlocked(level, player, feet.add(0, height * 0.5, 0));
    }

    /** Hidden: feet and chest are both blocked from the player (the head may still poke out). */
    public static boolean isHidden(ServerLevel level, Player player, Vec3 feet, double height) {
        return isBlocked(level, player, feet.add(0, 0.6, 0)) && isBlocked(level, player, feet.add(0, height * 0.5, 0));
    }

    public static Optional<Vec3> findHiddenSpot(ServerLevel level, EntityDimensions dims, Vec3 from, Player player,
                                                double minD, double maxD, int tries) {
        RandomSource r = level.random;
        Vec3 best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < tries; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double d = Mth.lerp(r.nextDouble(), minD, maxD);
            Optional<Vec3> s = findStandable(level, dims, player.getX() + Math.cos(ang) * d, player.getZ() + Math.sin(ang) * d, player.getY());
            if (s.isEmpty()) continue;
            Vec3 p = s.get();
            if (!isHidden(level, player, p, dims.height)) continue;
            double score = p.distanceTo(from) + r.nextDouble() * 6;
            if (score < bestScore) { bestScore = score; best = p; }
        }
        return Optional.ofNullable(best);
    }

    /** An open, visible spot at long range for the WATCHING state. */
    public static Optional<Vec3> findWatchSpot(ServerLevel level, EntityDimensions dims, Vec3 from, Player player,
                                               double minD, double maxD, int tries) {
        RandomSource r = level.random;
        Vec3 best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < tries; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double d = Mth.lerp(r.nextDouble(), minD, maxD);
            Optional<Vec3> s = findStandable(level, dims, player.getX() + Math.cos(ang) * d, player.getZ() + Math.sin(ang) * d, player.getY());
            if (s.isEmpty()) continue;
            Vec3 p = s.get();
            if (!isExposed(level, player, p, dims.height)) continue;
            double score = p.distanceTo(from) + r.nextDouble() * 6;
            if (score < bestScore) { bestScore = score; best = p; }
        }
        return Optional.ofNullable(best);
    }

    /** A spot 55-100 degrees to the side of where the player is looking, in sight. */
    public static Optional<Vec3> findPeripheralSpot(ServerLevel level, EntityDimensions dims, Player player,
                                                    double minD, double maxD, int tries) {
        RandomSource r = level.random;
        double baseYaw = Math.toRadians(player.getYRot());
        for (int i = 0; i < tries; i++) {
            double side = r.nextBoolean() ? 1 : -1;
            double off = Math.toRadians(55 + r.nextDouble() * 45) * side;
            double yaw = baseYaw + off;
            double d = Mth.lerp(r.nextDouble(), minD, maxD);
            // Minecraft yaw 0 faces +Z, direction = (-sin, cos)
            double x = player.getX() - Math.sin(yaw) * d;
            double z = player.getZ() + Math.cos(yaw) * d;
            Optional<Vec3> s = findStandable(level, dims, x, z, player.getY());
            if (s.isPresent() && isExposed(level, player, s.get(), dims.height)) return s;
        }
        return Optional.empty();
    }

    /** Random standable spot in a ring around a point that the player cannot currently see. */
    public static Optional<Vec3> findUnseenSpot(ServerLevel level, EntityDimensions dims, Player player, Vec3 center,
                                                double minD, double maxD, int tries) {
        RandomSource r = level.random;
        for (int i = 0; i < tries; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double d = Mth.lerp(r.nextDouble(), minD, maxD);
            Optional<Vec3> s = findStandable(level, dims, center.x + Math.cos(ang) * d, center.z + Math.sin(ang) * d, center.y);
            if (s.isPresent() && !isExposed(level, player, s.get(), dims.height)) return s;
        }
        return Optional.empty();
    }
}
