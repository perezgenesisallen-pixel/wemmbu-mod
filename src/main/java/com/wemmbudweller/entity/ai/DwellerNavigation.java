package com.wemmbudweller.entity.ai;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Ground navigation for a creature that can fold itself into low spaces. The vanilla path finder asks for a column of
 * free blocks as tall as the mob's hit box (four blocks for the standing Dweller), so it would never route him through
 * a tunnel. This one only asks for one free block of height and leaves the rest to the posture controller, which
 * lowers him before he enters the gap (and keeps him from entering one he does not fit).
 */
public class DwellerNavigation extends GroundPathNavigation {
    public DwellerNavigation(Mob mob, Level level) { super(mob, level); }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new LowHeadroomEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    private static final class LowHeadroomEvaluator extends WalkNodeEvaluator {
        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            this.entityHeight = 1;
        }
    }
}
