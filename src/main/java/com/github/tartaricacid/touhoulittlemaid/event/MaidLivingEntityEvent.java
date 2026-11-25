package com.github.tartaricacid.touhoulittlemaid.event;

import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidHurtEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/MaidLivingEntityEvent — Forge 1.7.10 only supplies LivingHurtEvent.
public final class MaidLivingEntityEvent {

    @SubscribeEvent(receiveCanceled = true)
    public void onDragonDeath(LivingDropsEvent event) {
        // A canceled drop event still describes an accepted death.
        if (event.entityLiving instanceof EntityDragon dragon && !dragon.worldObj.isRemote
            && event.source.getEntity() instanceof EntityPlayer
            && event.source.getSourceOfDamage() instanceof EntityDanmaku danmaku
            && danmaku.getThrower() instanceof EntityMaid maid) {
            maid.onKillEntity(dragon);
        }
    }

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
