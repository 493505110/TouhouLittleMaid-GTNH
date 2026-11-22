package com.github.tartaricacid.touhoulittlemaid.compat.cloth;

import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.ClothConfigScreen;

import cpw.mods.fml.client.IModGuiFactory;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream compat/cloth/MenuIntegration.java — Forge 1.7.10 uses IModGuiFactory.
@SideOnly(Side.CLIENT)
public final class ClothConfigGuiFactory implements IModGuiFactory {

    @Override
    public void initialize(Minecraft minecraft) {}

    @Override
    public Class<? extends GuiScreen> mainConfigGuiClass() {
        return MainConfigScreen.class;
    }

    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return Set.of();
    }

    @Override
    public RuntimeOptionGuiHandler getHandlerFor(RuntimeOptionCategoryElement category) {
        return null;
    }

    public static final class MainConfigScreen extends ClothConfigScreen {

        public MainConfigScreen(GuiScreen parent) {
            super(MenuIntegration.getConfigBuilder(parent));
        }
    }
}
