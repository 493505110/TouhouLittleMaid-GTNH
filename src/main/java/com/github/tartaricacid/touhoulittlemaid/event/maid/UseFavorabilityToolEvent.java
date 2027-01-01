package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/maid/UseFavorabilityToolEvent — apply points through the maid's synced favorability.
public final class UseFavorabilityToolEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        ItemStack stack = event.getStack();
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        Item item = stack.getItem();
        if (item != ModItems.FAVORABILITY_TOOL_ADD && item != ModItems.FAVORABILITY_TOOL_REDUCE
            && item != ModItems.FAVORABILITY_TOOL_FULL) {
            return;
        }
        event.setCanceled(true);
        if (event.getWorld().isRemote) {
            return;
        }

        EntityMaid maid = event.getMaid();
        int points = event.getPlayer()
            .isSneaking() ? 1 : 64;
        if (item == ModItems.FAVORABILITY_TOOL_ADD) {
            maid.addFavorability(points);
        } else if (item == ModItems.FAVORABILITY_TOOL_REDUCE) {
            maid.setFavorability(maid.getFavorability() - points);
        } else {
            maid.addFavorability(EntityMaid.MAX_FAVORABILITY);
        }
        maid.playSound(
            "random.levelup",
            0.5F,
            maid.getRNG()
                .nextFloat() * 0.1F + 0.9F);
    }
}
