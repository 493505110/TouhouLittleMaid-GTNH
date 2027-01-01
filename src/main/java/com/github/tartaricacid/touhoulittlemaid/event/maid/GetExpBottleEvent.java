package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/maid/GetExpBottleEvent — drop bottles using the 1.7.10 world API.
public final class GetExpBottleEvent {

    private static final int XP_PER_BOTTLE = 12;

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        ItemStack bottles = event.getStack();
        if (bottles == null || bottles.stackSize <= 0 || bottles.getItem() != Items.glass_bottle) {
            return;
        }
        EntityMaid maid = event.getMaid();
        int experience = maid.getExperience();
        if (experience < XP_PER_BOTTLE) {
            return;
        }
        event.setCanceled(true);
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }

        EntityPlayer player = event.getPlayer();
        int count = player.isSneaking() ? Math.min(experience / XP_PER_BOTTLE, bottles.stackSize) : 1;
        EntityItem drop = new EntityItem(
            world,
            player.posX,
            player.boundingBox.minY,
            player.posZ,
            new ItemStack(Items.experience_bottle, count));
        drop.delayBeforeCanPickup = 10;
        if (!world.spawnEntityInWorld(drop)) {
            return;
        }

        maid.setExperience(experience - XP_PER_BOTTLE * count);
        bottles.stackSize -= count;
        // PORT: Native player completion restores creative count or destroys the exhausted survival stack
        // and posts PlayerDestroyItemEvent. Keep the original stack in hand until that completion.
        maid.playSound("random.pop", 0.2F, ((world.rand.nextFloat() - world.rand.nextFloat()) * 0.7F + 1.0F) * 2.0F);
        MaidAchievements.TAKE_MAID_XP.award(player);
    }
}
