package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code ItemExtinguisher}. It is a maid-only tool: the player
 * cannot use it, the maid equips it for the extinguishing task. Upstream's
 * {@code use} only shows a message on the client; 1.7.10 has no
 * {@code InteractionResultHolder}, so the message is sent from
 * {@code onItemRightClick}.
 */
public class ItemExtinguisher extends Item {

    public ItemExtinguisher() {
        setMaxStackSize(1);
        setMaxDamage(128);
        setNoRepair();
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.extinguisher");
        setTextureName(TouhouLittleMaid.MOD_ID + ":extinguisher");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            player.addChatMessage(
                new ChatComponentTranslation("message.touhou_little_maid.extinguisher.player_cannot_use"));
        }
        return stack;
    }
}
