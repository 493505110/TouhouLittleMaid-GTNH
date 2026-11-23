package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/** PORT: upstream MaidPickupEvent, using the 1.7.10 pickup entity classes. */
@Cancelable
public abstract class MaidPickupEvent extends Event {

    private final EntityMaid maid;
    private final boolean simulate;
    private boolean canPickup;

    public MaidPickupEvent(EntityMaid maid, boolean simulate) {
        this.maid = maid;
        this.simulate = simulate;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    public boolean isSimulate() {
        return this.simulate;
    }

    public boolean isCanPickup() {
        return this.canPickup;
    }

    public void setCanPickup(boolean canPickup) {
        this.canPickup = canPickup;
    }

    @Override
    public boolean isCancelable() {
        return true;
    }

    public static final class ItemResultPre extends MaidPickupEvent {

        private final EntityItem entityItem;

        public ItemResultPre(EntityMaid maid, EntityItem entityItem, boolean simulate) {
            super(maid, simulate);
            this.entityItem = entityItem;
        }

        public EntityItem getEntityItem() {
            return this.entityItem;
        }
    }

    public static final class ItemResultPost extends MaidPickupEvent {

        private final ItemStack pickupItem;

        public ItemResultPost(EntityMaid maid, ItemStack pickupItem) {
            super(maid, false);
            this.pickupItem = pickupItem;
        }

        public ItemStack getPickupItem() {
            return this.pickupItem;
        }

        @Override
        public boolean isCancelable() {
            return false;
        }
    }

    public static final class ExperienceResult extends MaidPickupEvent {

        private final EntityXPOrb experienceOrb;

        public ExperienceResult(EntityMaid maid, EntityXPOrb experienceOrb, boolean simulate) {
            super(maid, simulate);
            this.experienceOrb = experienceOrb;
        }

        public EntityXPOrb getExperienceOrb() {
            return this.experienceOrb;
        }
    }

    public static final class ArrowResult extends MaidPickupEvent {

        private final EntityArrow arrow;

        public ArrowResult(EntityMaid maid, EntityArrow arrow, boolean simulate) {
            super(maid, simulate);
            this.arrow = arrow;
        }

        public EntityArrow getArrow() {
            return this.arrow;
        }
    }

    public static final class PowerPointResult extends MaidPickupEvent {

        private final EntityPowerPoint powerPoint;

        public PowerPointResult(EntityMaid maid, EntityPowerPoint powerPoint, boolean simulate) {
            super(maid, simulate);
            this.powerPoint = powerPoint;
        }

        public EntityPowerPoint getPowerPoint() {
            return this.powerPoint;
        }
    }
}
