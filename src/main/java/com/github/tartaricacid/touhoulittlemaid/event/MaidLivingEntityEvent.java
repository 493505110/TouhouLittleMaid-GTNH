package com.github.tartaricacid.touhoulittlemaid.event;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidHurtEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/MaidLivingEntityEvent — Forge 1.7.10 only supplies LivingHurtEvent.
public final class MaidLivingEntityEvent {

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLivingHurt(LivingHurtEvent event) {
        if (event.entityLiving instanceof EntityMaid maid && !maid.worldObj.isRemote) {
            MaidHurtEvent hurt = new MaidHurtEvent(maid, event.source, event.ammount);
            if (MinecraftForge.EVENT_BUS.post(hurt)) {
                event.setCanceled(true);
            } else {
                event.ammount = hurt.getAmount();
            }
        }
    }
}
