package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code ItemEntityIdCopy} copies the entity type id to the
 * system clipboard on the client. 1.7.10 item interaction runs on the server,
 * so this port prints the registry name in chat instead; the player can copy
 * it manually. The id comes from {@code EntityList.getEntityString}.
 */
public class ItemEntityIdCopy extends Item {

    public ItemEntityIdCopy() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.entity_id_copy");
        setTextureName(TouhouLittleMaid.MOD_ID + ":entity_id_copy");
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        String id = EntityList.getEntityString((Entity) target);
        if (id == null || player.worldObj.isRemote) {
            return false;
        }
        player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.entity_id_copy.copy", id));
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.entity_id_copy.desc"));
    }
}
