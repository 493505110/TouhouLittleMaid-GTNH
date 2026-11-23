package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code ItemSubstituteJizo}. Its behaviour lives in an
 * {@code InteractMaidEvent}; 1.7.10 has no such event, so the interaction is on
 * the item. Upstream ships it without a recipe (creative only).
 */
public class ItemSubstituteJizo extends Item {

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    public ItemSubstituteJizo() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.substitute_jizo");
        setTextureName(TouhouLittleMaid.MOD_ID + ":substitute_jizo");
    }

    @Override
    public boolean hasEffect(ItemStack stack, int pass) {
        return true;
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (!(target instanceof EntityMaid) || player.worldObj.isRemote) {
            return false;
        }
        EntityMaid maid = (EntityMaid) target;
        if (!maid.isOwnedBy(player) || maid.isMaidInvulnerable()) {
            return false;
        }
        maid.setMaidInvulnerable(true);
        if (!player.capabilities.isCreativeMode) {
            if (--stack.stackSize <= 0) {
                player.destroyCurrentEquippedItem();
            }
        }
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.substitute_jizo.desc"));
    }
}
