package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import net.minecraft.pathfinding.PathPoint;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. Test-only access to the production land arrival graph. */
public final class MaidLandNodeEvaluatorProbe {

    private MaidLandNodeEvaluatorProbe() {}

    public static boolean hasNeighbor(EntityMaid maid, PathPoint from, PathPoint to) {
        return new MaidLandNodeEvaluator(maid).neighbors(from)
            .contains(to);
    }

    public static PathPoint start(EntityMaid maid) {
        return new MaidLandNodeEvaluator(maid).start();
    }

    public static boolean recoversAfterDeepFall(EntityMaid maid, PathPoint high, PathPoint low, PathPoint landing) {
        MaidLandNodeEvaluator evaluator = new MaidLandNodeEvaluator(maid);
        boolean deep = evaluator.neighbors(high)
            .contains(landing);
        boolean safe = evaluator.neighbors(low)
            .contains(landing);
        return !deep && safe;
    }

    public static String sweepState(EntityMaid maid, PathPoint from, PathPoint to) {
        MaidLandNodeEvaluator evaluator = new MaidLandNodeEvaluator(maid);
        return "source=" + evaluator.requiresSpecialSourceSweep(from) + " clear=" + evaluator.sweepTo(to);
    }
}
