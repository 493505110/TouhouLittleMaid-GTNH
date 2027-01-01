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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigCategory;

// PORT: upstream clothconfig2/impl/ConfigBuilderImpl.java — build a 1.7.10 GuiScreen.
public final class ConfigBuilderImpl implements ConfigBuilder {

    private final Map<String, ConfigCategory> categories = new LinkedHashMap<>();
    private Runnable savingRunnable;
    private GuiScreen parent;
    private IChatComponent title = new ChatComponentTranslation("text.cloth-config.config");
    private boolean editable = true;
    private boolean confirmSave = true;
    private boolean transparentBackground;
    private boolean alwaysShowTabs;
    private boolean globalized;
    private boolean globalizedExpanded = true;
    private ResourceLocation defaultBackground = Gui.optionsBackground;
    private Consumer<GuiScreen> afterInitConsumer = screen -> {};
    private ConfigCategory fallbackCategory;

    @Override
    public ConfigBuilder setFallbackCategory(ConfigCategory category) {
        if (!categories.containsValue(category)) {
            throw new IllegalArgumentException("Fallback category must belong to the builder");
        }
        this.fallbackCategory = category;
        return this;
    }

    @Override
    public GuiScreen getParentScreen() {
        return parent;
    }

    @Override
    public ConfigBuilder setParentScreen(GuiScreen parent) {
        this.parent = parent;
        return this;
    }

    @Override
    public IChatComponent getTitle() {
        return title;
    }

    @Override
    public ConfigBuilder setTitle(IChatComponent title) {
        this.title = Objects.requireNonNull(title);
        return this;
    }

    @Override
    public boolean isEditable() {
        return editable;
    }

    @Override
    public ConfigBuilder setEditable(boolean editable) {
        this.editable = editable;
        return this;
    }

    @Override
    public ConfigCategory getOrCreateCategory(IChatComponent key) {
        return categories
            .computeIfAbsent(key.getUnformattedText(), name -> new ConfigCategoryImpl(this, key.createCopy()));
    }

    @Override
    public ConfigBuilder removeCategory(IChatComponent key) {
        if (!hasCategory(key)) {
            throw new IllegalArgumentException("Category does not exist");
        }
        return removeCategoryIfExists(key);
    }

    @Override
    public ConfigBuilder removeCategoryIfExists(IChatComponent key) {
        if (categories.remove(key.getUnformattedText()) == fallbackCategory) {
            fallbackCategory = null;
        }
        return this;
    }

    @Override
    public boolean hasCategory(IChatComponent key) {
        return categories.containsKey(key.getUnformattedText());
    }

    @Override
    public ConfigBuilder setDoesConfirmSave(boolean confirmSave) {
        this.confirmSave = confirmSave;
        return this;
    }

    @Override
    public boolean doesConfirmSave() {
        return confirmSave;
    }

    @Override
    public ConfigBuilder setDefaultBackgroundTexture(ResourceLocation texture) {
        this.defaultBackground = Objects.requireNonNull(texture);
        return this;
    }

    @Override
    public ResourceLocation getDefaultBackgroundTexture() {
        return defaultBackground;
    }

    @Override
    public ConfigBuilder setSavingRunnable(Runnable runnable) {
        this.savingRunnable = runnable;
        return this;
    }

    @Override
    public Runnable getSavingRunnable() {
        return savingRunnable;
    }

    @Override
    public ConfigBuilder setAfterInitConsumer(Consumer<GuiScreen> consumer) {
        this.afterInitConsumer = Objects.requireNonNull(consumer);
        return this;
    }

    @Override
    public Consumer<GuiScreen> getAfterInitConsumer() {
        return afterInitConsumer;
    }

    @Override
    public ConfigBuilder setAlwaysShowTabs(boolean alwaysShowTabs) {
        this.alwaysShowTabs = alwaysShowTabs;
        return this;
    }

    @Override
    public boolean isAlwaysShowTabs() {
        return alwaysShowTabs;
    }

    @Override
    public void setGlobalized(boolean globalized) {
        this.globalized = globalized;
    }

    @Override
    public boolean isGlobalized() {
        return globalized;
    }

    @Override
    public void setGlobalizedExpanded(boolean expanded) {
        this.globalizedExpanded = expanded;
    }

    @Override
    public boolean isGlobalizedExpanded() {
        return globalizedExpanded;
    }

    @Override
    public ConfigBuilder setTransparentBackground(boolean transparentBackground) {
        this.transparentBackground = transparentBackground;
        return this;
    }

    @Override
    public boolean hasTransparentBackground() {
        return transparentBackground;
    }

    @Override
    public List<ConfigCategory> getCategories() {
        return List.copyOf(categories.values());
    }

    @Override
    public ConfigCategory getFallbackCategory() {
        return fallbackCategory;
    }
}
