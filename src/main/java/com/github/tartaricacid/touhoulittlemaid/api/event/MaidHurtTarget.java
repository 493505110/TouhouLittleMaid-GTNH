package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.entity.Entity;
import net.minecraftforge.event.entity.living.LivingEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;

/** Fired for the maid's melee hit, before any task-specific extra attack. */
public abstract class MaidHurtTarget extends LivingEvent {

    private final Entity target;

    protected MaidHurtTarget(EntityMaid maid, Entity target) {
        super(maid);
        this.target = target;
    }

    public EntityMaid getMaid() {
        return (EntityMaid) this.entityLiving;
    }

    public Entity getTarget() {
        return this.target;
    }

    @Cancelable
    public static final class Pre extends MaidHurtTarget {

        public Pre(EntityMaid maid, Entity target) {
            super(maid, target);
        }
    }

    public static final class Post extends MaidHurtTarget {

        private final boolean hurt;

        public Post(EntityMaid maid, Entity target, boolean hurt) {
            super(maid, target);
            this.hurt = hurt;
        }

        public boolean isHurt() {
            return this.hurt;
        }
    }
}
