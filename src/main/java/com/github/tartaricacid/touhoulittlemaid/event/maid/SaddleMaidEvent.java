package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;

// PORT: upstream event/maid/SaddleMaidEvent and event/CancelSaddleMaidEvent — single passenger slot.
public final class SaddleMaidEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        if (!isSaddle(event.getStack())) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        EntityMaid maid = event.getMaid();
        Entity passenger = player.riddenByEntity;
        if (passenger == null && maid.riddenByEntity != null) {
            return;
        }
        event.setCanceled(true);
        if (player.worldObj.isRemote) {
            return;
        }
        if (passenger != null) {
            passenger.mountEntity(null);
            return;
        }
        if (!maid.isRideable() || maid.isBoardingOnCooldown()) {
            return;
        }
        // Vanilla clears the previous mount's passenger slot before checking for a cycle.
        for (Entity vehicle = player.ridingEntity; vehicle != null; vehicle = vehicle.ridingEntity) {
            if (vehicle == maid) {
                return;
            }
        }
        maid.mountEntity(player);
        if (maid.ridingEntity == player && player.riddenByEntity == maid) {
            maid.setHomeMode(false);
            MaidAchievements.PICKUP_MAID.award(player);
        }
    }

    @SubscribeEvent
    public void onRightClickAir(PlayerInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        // The client must send the normal item-use packet for this air click.
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR && !player.worldObj.isRemote
            && player.riddenByEntity instanceof EntityMaid maid
            && isSaddle(player.getHeldItem())) {
            maid.mountEntity(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onChangedDimension(PlayerChangedDimensionEvent event) {
        if (event.player.riddenByEntity instanceof EntityMaid maid && maid.worldObj != event.player.worldObj) {
            maid.mountEntity(null);
        }
    }

    private static boolean isSaddle(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() == Items.saddle;
    }
}
