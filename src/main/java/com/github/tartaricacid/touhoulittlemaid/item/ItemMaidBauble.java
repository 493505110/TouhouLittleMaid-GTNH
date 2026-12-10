package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code ItemDamageableBauble} / {@code ItemNormalBauble}.
 * Equipped through the maid's dedicated inventory.
 */
public class ItemMaidBauble extends Item {

    private final boolean damageable;

    public ItemMaidBauble(String name, int durability) {
        this.damageable = durability > 0;
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
        if (this.damageable) {
            setMaxDamage(durability);
            setNoRepair();
        }
    }

    public boolean isDamageable() {
        return this.damageable;
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        // PORT: upstream ItemNormalBauble and ItemDamageableBauble both always glow.
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.bauble.desc"));
    }
}
