package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * PORT: upstream {@code item/ItemEntityIdCopy} and {@code event/CopyEntityIdEvent}.
 * Intercept interaction before a mount, villager or maid can consume it.
 */
public class ItemEntityIdCopy extends Item {

    public ItemEntityIdCopy() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.entity_id_copy");
        setTextureName(TouhouLittleMaid.MOD_ID + ":entity_id_copy");
    }

    @SubscribeEvent
    public void copyEntityId(EntityInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() != this) {
            return;
        }
        event.setCanceled(true);
        if (player.worldObj.isRemote) {
            String id = EntityList.getEntityString(event.target);
            if (id != null) {
                TouhouLittleMaid.PROXY.copyToClipboard(id);
                player
                    .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.entity_id_copy.copy", id));
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.entity_id_copy.desc"));
    }
}
