package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream {@code MaidContainerGui} (the {@code main} tab). */
@SideOnly(Side.CLIENT)
public class GuiMaid extends AbstractMaidContainerGui {

    public GuiMaid(InventoryPlayer playerInventory, EntityMaid maid) {
        super(new MaidContainer(playerInventory, maid), maid);
    }

    public GuiMaid(InventoryPlayer playerInventory, EntityMaid maid, IMaidBackpack backpack) {
        super(new MaidBackpackContainer(playerInventory, maid, backpack), maid);
    }

    @Override
    protected int getTabIndex() {
        return this.inventorySlots instanceof MaidBackpackContainer ? MaidGuiHandler.BACKPACK : MaidGuiHandler.MAIN;
    }

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        if (!(inventorySlots instanceof MaidBackpackContainer backpack)) {
            return;
        }
        switch (backpack.getBackpackId()) {
            case "crafting_table_backpack" -> this.fontRendererObj.drawString(">", 212, 123, 0x404040);
            case "furnace_backpack" -> {
                drawRect(164, 120, 174, 134, 0xFF605B58);
                drawRect(164, 134 - backpack.getFlame(), 174, 134, 0xFFFF9B31);
                drawRect(183, 125, 207, 132, 0xFF605B58);
                drawRect(183, 125, 183 + backpack.getCooking(), 132, 0xFFD6D69E);
            }
            case "tank_backpack" -> {
                this.fontRendererObj.drawString("+", 149, 105, 0x404040);
                this.fontRendererObj.drawString("-", 149, 144, 0x404040);
                int amount = maid.getBackpackFluidAmount();
                Fluid fluid = FluidRegistry.getFluid(maid.getBackpackFluidName());
                String name = fluid == null
                    ? StatCollector.translateToLocal("tooltips.touhou_little_maid.tank_backpack.empty_fluid")
                    : fluid.getLocalizedName(new FluidStack(fluid, amount));
                int barFill = amount * 62 / BackpackTank.CAPACITY;
                drawRect(181, 117, 245, 126, 0xFF605B58);
                if (barFill > 0 && fluid != null) {
                    drawRect(182, 118, 182 + barFill, 125, 0xFF000000 | fluid.getColor());
                }
                this.fontRendererObj.drawString(this.fontRendererObj.trimStringToWidth(name, 64), 181, 105, 0x404040);
                this.fontRendererObj.drawString(amount + " mB", 181, 132, 0x404040);
            }
            default -> {}
        }
    }
}
