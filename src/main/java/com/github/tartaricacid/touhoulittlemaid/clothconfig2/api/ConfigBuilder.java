/*
 * This file is part of Cloth Config.
 * Copyright (C) 2020 - 2021 shedaniel
 * Modified for Minecraft 1.7.10 and GTNH on 2026-11-22.
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.api;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.ClothConfigScreen;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.ConfigBuilderImpl;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public interface ConfigBuilder {

    static ConfigBuilder create() {
        return new ConfigBuilderImpl();
    }

    ConfigBuilder setFallbackCategory(ConfigCategory category);

    GuiScreen getParentScreen();

    ConfigBuilder setParentScreen(GuiScreen parent);

    IChatComponent getTitle();

    ConfigBuilder setTitle(IChatComponent title);

    boolean isEditable();

    ConfigBuilder setEditable(boolean editable);

    ConfigCategory getOrCreateCategory(IChatComponent categoryKey);

    ConfigBuilder removeCategory(IChatComponent categoryKey);

    ConfigBuilder removeCategoryIfExists(IChatComponent categoryKey);

    boolean hasCategory(IChatComponent categoryKey);

    ConfigBuilder setDoesConfirmSave(boolean confirmSave);

    boolean doesConfirmSave();

    ConfigBuilder setDefaultBackgroundTexture(ResourceLocation texture);

    ResourceLocation getDefaultBackgroundTexture();

    ConfigBuilder setSavingRunnable(Runnable runnable);

    Runnable getSavingRunnable();

    ConfigBuilder setAfterInitConsumer(Consumer<GuiScreen> consumer);

    Consumer<GuiScreen> getAfterInitConsumer();

    default ConfigBuilder alwaysShowTabs() {
        return setAlwaysShowTabs(true);
    }

    ConfigBuilder setAlwaysShowTabs(boolean alwaysShowTabs);

    boolean isAlwaysShowTabs();

    void setGlobalized(boolean globalized);

    boolean isGlobalized();

    void setGlobalizedExpanded(boolean expanded);

    boolean isGlobalizedExpanded();

    ConfigBuilder setTransparentBackground(boolean transparentBackground);

    default ConfigBuilder transparentBackground() {
        return setTransparentBackground(true);
    }

    default ConfigBuilder solidBackground() {
        return setTransparentBackground(false);
    }

    boolean hasTransparentBackground();

    default ConfigEntryBuilder entryBuilder() {
        return ConfigEntryBuilder.create();
    }

    List<ConfigCategory> getCategories();

    ConfigCategory getFallbackCategory();

    default GuiScreen build() {
        return new ClothConfigScreen(this);
    }
}
