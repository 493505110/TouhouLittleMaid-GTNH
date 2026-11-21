package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code item/ItemFoxScroll.java}. A paged GUI reads the
 * persistent maid/tombstone index; the server validates ownership again
 * before loading the destination chunk and teleporting the player.
 */
public class ItemFoxScroll extends Item {

    private final boolean red;

    public ItemFoxScroll(String name, boolean red) {
        this.red = red;
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    public boolean isRed() {
        return red;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote && player instanceof net.minecraft.entity.player.EntityPlayerMP serverPlayer) {
            com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy.NETWORK.sendTo(
                new com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage(player, !red, 0),
                serverPlayer);
        }
        return stack;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String key = this.red ? "tooltips.touhou_little_maid.fox_scroll.red"
            : "tooltips.touhou_little_maid.fox_scroll.white";
        list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
    }
}
