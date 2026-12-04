package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.pathfinding.PathFinder;
import net.minecraft.pathfinding.PathPoint;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

// MIT. Expose the existing 1.7.10 node evaluator without changing vanilla path searches.
@Mixin(PathFinder.class)
public interface PathFinderAccessor {

    @Invoker("findPathOptions")
    int touhou_little_maid$findPathOptions(Entity entity, PathPoint current, PathPoint size, PathPoint target,
        float range);

    @Accessor("pathOptions")
    PathPoint[] touhou_little_maid$getPathOptions();
}
