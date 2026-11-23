package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code ItemFavorabilityTool} only carries a tooltip; the
 * actual behaviour lives in {@code UseFavorabilityToolEvent}. 1.7.10 has no
 * Forge {@code InteractMaidEvent}, so the interaction is implemented on the
 * item itself. Values mirror upstream: +64 / -64, shift +1 / -1, full = level 3
 * (384 points).
 */
public class ItemFavorabilityTool extends Item {

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    private static final int FAVORABILITY_MAX = 384;

    private final String type;

    public ItemFavorabilityTool(String type) {
        this.type = type;
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.favorability_tool_" + type);
        setTextureName(TouhouLittleMaid.MOD_ID + ":favorability_tool_" + type);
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
        // Upstream only reaches the favorability event for the maid's owner.
        if (!maid.isOwnedBy(player)) {
            return false;
        }
        int point = player.isSneaking() ? 1 : 64;
        int favorability = maid.getFavorability();
        if ("add".equals(this.type)) {
            maid.setFavorability(favorability + point);
        } else if ("reduce".equals(this.type)) {
            maid.setFavorability(favorability - point);
        } else if ("full".equals(this.type)) {
            maid.setFavorability(FAVORABILITY_MAX);
        } else {
            return false;
        }
        player.worldObj.playSoundAtEntity(
            maid,
            "random.levelup",
            0.5F,
            maid.getRNG()
                .nextFloat() * 0.1F + 0.9F);
        player.addChatMessage(
            new ChatComponentTranslation(
                "message.touhou_little_maid.favorability_tool.current",
                maid.getFavorability()));
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.favorability_tool." + this.type));
    }
}
