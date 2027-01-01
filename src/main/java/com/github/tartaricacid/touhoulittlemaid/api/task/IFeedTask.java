package com.github.tartaricacid.touhoulittlemaid.api.task;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/** PORT: upstream api/task/IFeedTask using the 1.7.10 player and item types. */
public interface IFeedTask extends IMaidTask {

    boolean isFood(ItemStack stack, EntityPlayer owner);

    Priority getPriority(ItemStack stack, EntityPlayer owner);

    ItemStack feed(ItemStack stack, EntityPlayer owner);

    enum Priority {
        LOWEST,
        LOW,
        HIGH,
        NONE
    }
}
