package com.github.tartaricacid.touhoulittlemaid.api.entity;

import net.minecraft.entity.EntityLiving;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.ConvertMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

// PORT: upstream api/entity/IMaid — expose a rendering view of a 1.7.10 EntityLiving.
public interface IMaid {

    static IMaid convert(EntityLiving mob) {
        if (mob instanceof IMaid maid) {
            return maid;
        }
        ConvertMaidEvent event = new ConvertMaidEvent(mob);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getMaid();
    }

    static EntityMaid convertToMaid(EntityLiving mob) {
        IMaid maid = convert(mob);
        return maid == null ? null : maid.asStrictMaid();
    }

    String getModelId();

    default EntityMaid asStrictMaid() {
        return null;
    }

    default IMaidTask getTask() {
        return MaidTaskManager.getIdleTask();
    }

    default boolean isMaidInSittingPose() {
        return false;
    }

    default boolean isBegging() {
        return false;
    }

    default ItemStack getItemInHand(EntityLiving mob, int hand) {
        return hand == MaidInventory.MAIN_HAND ? mob.getHeldItem() : null;
    }
}
