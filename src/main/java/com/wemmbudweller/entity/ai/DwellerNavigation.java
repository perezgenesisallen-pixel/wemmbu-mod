package com.wemmbudweller.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Ground navigation for a creature that can fold itself into low spaces. The vanilla path finder asks for a column of
 * free blocks as tall as the mob's hit box (four blocks for the standing Dweller), so it would never route him through
 * a tunnel. This one only asks for one free block of height and leaves the rest to the posture controller, which
 * lowers him before he enters the gap (and keeps him from entering one he does not fit).
 *
 * Low spaces cost extra: bent over he is slower and stands up again afterwards, so the path finder prefers an open
 * route when it is not much longer, and still takes the tunnel when it is the only (or a much shorter) way.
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
        /** extra path cost of a node by the free height above it, in blocks: 4+ is free, 3 crouch, 2 deep crouch, 1 crawl */
        private static final float[] MALUS = {0.0F, 2.6F, 1.3F, 0.45F, 0.0F};
        private final Set<Node> priced = Collections.newSetFromMap(new IdentityHashMap<>());

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            this.entityHeight = 1;
            priced.clear();
        }

        @Override
        public void done() {
            super.done();
            priced.clear();
        }

        @Override
        public int getNeighbors(Node[] out, Node from) {
            int n = super.getNeighbors(out, from);
            for (int i = 0; i < n; i++) {
                Node nb = out[i];
                if (priced.add(nb)) nb.costMalus += MALUS[headroom(nb)];
            }
            return n;
        }

        /** Free blocks (0..4) straight above a node's feet. */
        private int headroom(Node node) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int free = 0;
            for (int dy = 0; dy < 4; dy++) {
                pos.set(node.x, node.y + dy, node.z);
                if (!this.level.getBlockState(pos).getCollisionShape(this.level, pos).isEmpty()) break;
                free++;
            }
            return free;
        }
    }
}
