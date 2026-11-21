package com.github.tartaricacid.touhoulittlemaid.compat.nei;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;

import codechicken.nei.api.API;
import codechicken.nei.api.IConfigureNEI;

public class NEITouhouLittleMaidConfig implements IConfigureNEI {

    @Override
    public void loadConfig() {
        API.registerRecipeHandler(new AltarRecipeHandler());
        API.registerUsageHandler(new AltarRecipeHandler());
        API.addRecipeCatalyst(new ItemStack(ModBlocks.ALTAR), AltarRecipeHandler.ID);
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
