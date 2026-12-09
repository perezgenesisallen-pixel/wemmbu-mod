package com.wemmbudweller.entity.ai;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** View-cone and line-of-sight helpers between a player and an entity. */
public final class PlayerSight {
    public static final double COS_FOCUS = 0.93;      // about 21 degrees: "looking right at it"
    public static final double COS_VIEW = 0.80;       // about 37 degrees: "in the central view"

    private PlayerSight() {}

    /** Cosine of the angle between the player's view vector and the direction to the target point. */
    public static double viewCos(Player p, Vec3 point) {
        Vec3 look = p.getViewVector(1.0F).normalize();
        Vec3 to = point.subtract(p.getEyePosition()).normalize();
        return look.dot(to);
    }

    public static boolean canSee(Player p, Entity e) {
        return p.hasLineOfSight(e);
    }

    public static boolean inView(Player p, Entity e, double cosThreshold) {
        Vec3 aim = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.8, e.getZ());
        return viewCos(p, aim) > cosThreshold && p.hasLineOfSight(e);
    }
}
