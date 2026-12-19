package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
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
        if (BackpackTank.hasStoredFluidTag(stack)) {
            FluidStack fluid = BackpackTank.getStoredFluid(stack);
            String info = fluid == null || fluid.amount <= 0
                ? StatCollector.translateToLocal("tooltips.touhou_little_maid.tank_backpack.empty_fluid")
                : StatCollector.translateToLocalFormatted(
                    "tooltips.touhou_little_maid.tank_backpack.fluid",
                    fluid.getLocalizedName(),
                    fluid.amount);
            list.add(EnumChatFormatting.GRAY + info);
        }
    }
}
