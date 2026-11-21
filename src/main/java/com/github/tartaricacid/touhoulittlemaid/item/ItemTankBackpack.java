package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;

/**
 * PORT: upstream {@code ItemTankBackpack}. The detached tank stores its fluid in item NBT.
 */
public class ItemTankBackpack extends ItemMaidBackpack {

    public ItemTankBackpack() {
        super("tank_backpack");
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        FluidStack fluid = BackpackTank.getStoredFluid(stack);
        list.add(
            fluid == null ? StatCollector.translateToLocal("tooltips.touhou_little_maid.tank_backpack.empty_fluid")
                : fluid.getLocalizedName() + " (" + fluid.amount + " / " + BackpackTank.CAPACITY + " mB)");
        super.addInformation(stack, player, list, advanced);
    }
}
