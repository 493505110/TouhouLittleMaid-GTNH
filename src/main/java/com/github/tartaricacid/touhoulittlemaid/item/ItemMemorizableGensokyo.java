package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

// PORT: upstream InitCreativeTabs and Patchouli ItemModBook — register the embedded guide as a TLM item.
public final class ItemMemorizableGensokyo extends Item {

    public static final String ID = "memorizable_gensokyo";

    public ItemMemorizableGensokyo() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName(TouhouLittleMaid.MOD_ID + "." + ID);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + ID);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            TouhouLittleMaid.PROXY.openGuideBook();
        }
        return stack;
    }
}
