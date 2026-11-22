package com.github.tartaricacid.touhoulittlemaid.compat.nei;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiMaidBeacon;

import codechicken.nei.VisiblityData;
import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;
import codechicken.nei.api.INEIGuiHandler;

public class NEITouhouLittleMaidConfig implements IConfigureNEI {

    @Override
    public void loadConfig() {
        API.registerRecipeHandler(new AltarRecipeHandler());
        API.registerUsageHandler(new AltarRecipeHandler());
        API.addRecipeCatalyst(new ItemStack(ModBlocks.ALTAR), AltarRecipeHandler.ID);
        API.registerNEIGuiHandler(new INEIGuiHandler() {

            @Override
            public VisiblityData modifyVisiblity(GuiContainer gui, VisiblityData visibility) {
                if (gui instanceof GuiMaidBeacon) {
                    visibility.showNEI = false;
                }
                return visibility;
            }
        });
    }

    @Override
    public String getName() {
        return "Touhou Little Maid";
    }

    @Override
    public String getVersion() {
        return Tags.VERSION;
    }
}
