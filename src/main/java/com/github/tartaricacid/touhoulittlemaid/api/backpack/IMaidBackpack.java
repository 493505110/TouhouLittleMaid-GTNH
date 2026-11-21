package com.github.tartaricacid.touhoulittlemaid.api.backpack;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code api/backpack/IMaidBackpack}. The 1.20 interface also
 * covers client model/texture and a GUI {@code MenuProvider}; 1.7.10 has no
 * {@code MenuProvider}, so those parts live in the GUI layer instead.
 */
public interface IMaidBackpack {

    String getId();

    Item getItem();

    /** First inventory index that is no longer available with this backpack. */
    int getAvailableMaxContainerIndex();

    default void onPutOn(ItemStack stack, EntityPlayer player, EntityMaid maid) {}

    default void onTakeOff(ItemStack stack, EntityPlayer player, EntityMaid maid) {}
}
