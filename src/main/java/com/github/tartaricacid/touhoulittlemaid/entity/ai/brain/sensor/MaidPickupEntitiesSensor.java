package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.sensor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidPickupEntitiesSensor, using 1.7.10 pickup predicates and line of sight.
public final class MaidPickupEntitiesSensor {

    private static final double VERTICAL_RANGE = 4.0D;
    public static final MaidBrain.MemoryKey<List<Entity>> VISIBLE_PICKUP_ENTITIES = new MaidBrain.MemoryKey<>();

    private MaidPickupEntitiesSensor() {}

    public static void update(EntityMaid maid) {
        if (!maid.isTamed() || !maid.isPickupEnabled()) {
            maid.getBrain()
                .eraseMemory(VISIBLE_PICKUP_ENTITIES);
            return;
        }
        AxisAlignedBB bounds = maid.boundingBox;
        if (maid.hasHome()) {
            ChunkCoordinates home = maid.getHomePosition();
            bounds = AxisAlignedBB
                .getBoundingBox(home.posX, home.posY, home.posZ, home.posX + 1, home.posY + 1, home.posZ + 1);
        }
        double radius = searchRadius(maid);
        List<Entity> candidates = new ArrayList<>();
        for (Object object : maid.worldObj
            .getEntitiesWithinAABBExcludingEntity(maid, bounds.expand(radius, VERTICAL_RANGE, radius))) {
            Entity entity = (Entity) object;
            if (canTarget(maid, entity) && maid.canEntityBeSeen(entity)) {
                candidates.add(entity);
            }
        }
        candidates.sort(Comparator.comparingDouble(maid::getDistanceSqToEntity));
        maid.getBrain()
            .setMemory(VISIBLE_PICKUP_ENTITIES, List.copyOf(candidates));
    }

    public static boolean canTarget(EntityMaid maid, Entity entity) {
        double radius = searchRadius(maid) + 1.0D;
        return entity != null && entity.worldObj == maid.worldObj && !entity.isInWater() && maid.isWithinHome(entity)
            && maid.getDistanceSqToEntity(entity) < radius * radius
            && switch (entity) {
                case EntityItem item -> maid.canPickupItem(item);
                case EntityPowerPoint point -> maid.canPickupPowerPoint(point);
                case EntityXPOrb orb -> maid.canPickupExperience(orb);
                case EntityArrow arrow -> maid.canPickupArrow(arrow);
                default -> false;
            };
    }

    private static double searchRadius(EntityMaid maid) {
        return maid.hasHome() ? maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
    }
}
