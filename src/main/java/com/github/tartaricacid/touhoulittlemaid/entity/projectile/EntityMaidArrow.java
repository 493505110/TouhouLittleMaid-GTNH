package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.IThrowableEntity;

// PORT: upstream entity/task/TaskBowAttack — 1.7.10 arrows have fixed gravity.
public final class EntityMaidArrow extends EntityArrow implements IThrowableEntity {

    public EntityMaidArrow(World world) {
        super(world);
    }

    @Override
    public Entity getThrower() {
        return this.shootingEntity;
    }

    @Override
    public void setThrower(Entity thrower) {
        this.shootingEntity = thrower;
    }

    @Override
    public void onUpdate() {
        int previousTicksInAir = this.ticksInAir;
        super.onUpdate();
        // Vanilla applies gravity only on a flight tick, including the tick on which an arrow embeds.
        if (!this.isDead && this.ticksInAir > previousTicksInAir) {
            this.motionY += 0.05F;
        }
    }
}
