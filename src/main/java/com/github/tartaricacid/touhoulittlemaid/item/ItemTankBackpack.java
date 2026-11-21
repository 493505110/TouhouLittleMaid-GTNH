package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

/**
 * PORT: upstream {@code ItemTankBackpack}. The fluid tank itself belongs to
 * {@code TankBackpackData}, which is not ported yet; the item and its 18-slot
 * capacity are available, the tooltip reports an empty tank.
 */
public class ItemTankBackpack extends ItemMaidBackpack {

    public ItemTankBackpack() {
        super("tank_backpack");
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.tank_backpack.empty_fluid"));
        super.addInformation(stack, player, list, advanced);
    }
}
