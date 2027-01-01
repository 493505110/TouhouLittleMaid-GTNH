package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream EntityMaid#canPathReach — reject partial paths and avoid the entity overload's width offset.
final class MaidAnimalPath {

    private MaidAnimalPath() {}

    static PathEntity find(EntityMaid maid, EntityLivingBase animal) {
        PathEntity path = maid.getNavigator()
            .getPathToXYZ(
                MathHelper.floor_double(animal.posX),
                MathHelper.floor_double(animal.boundingBox.minY),
                MathHelper.floor_double(animal.posZ));
        return reaches(path, animal) ? path : null;
    }

    static boolean follow(EntityMaid maid, EntityLivingBase animal) {
        var navigator = maid.getNavigator();
        if (!navigator.noPath() && reaches(navigator.getPath(), animal)) return true;
        PathEntity path = find(maid, animal);
        return path != null && navigator.setPath(path, EntityMaid.TASK_SPEED);
    }

    private static boolean reaches(PathEntity path, EntityLivingBase animal) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        return end != null && end.xCoord == MathHelper.floor_double(animal.posX)
            && end.yCoord == MathHelper.floor_double(animal.boundingBox.minY)
            && end.zCoord == MathHelper.floor_double(animal.posZ);
    }
}
