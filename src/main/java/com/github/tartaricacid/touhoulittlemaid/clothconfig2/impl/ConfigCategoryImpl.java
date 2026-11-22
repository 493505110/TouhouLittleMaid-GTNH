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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigCategory;

final class ConfigCategoryImpl implements ConfigCategory {

    private final ConfigBuilder builder;
    private final IChatComponent categoryKey;
    private final List<AbstractConfigListEntry<?>> entries = new ArrayList<>();
    private List<IChatComponent> description = List.of();
    private ResourceLocation background;

    ConfigCategoryImpl(ConfigBuilder builder, IChatComponent categoryKey) {
        this.builder = builder;
        this.categoryKey = categoryKey;
    }

    @Override
    public IChatComponent getCategoryKey() {
        return categoryKey.createCopy();
    }

    @Override
    public List<AbstractConfigListEntry<?>> getEntries() {
        return List.copyOf(entries);
    }

    @Override
    public ConfigCategory addEntry(AbstractConfigListEntry<?> entry) {
        entries.add(Objects.requireNonNull(entry));
        return this;
    }

    @Override
    public ConfigCategory setCategoryBackground(ResourceLocation background) {
        if (builder.hasTransparentBackground()) {
            throw new IllegalStateException("Cannot set a category background for a transparent screen");
        }
        this.background = background;
        return this;
    }

    @Override
    public ResourceLocation getBackground() {
        return background;
    }

    @Override
    public void setDescription(IChatComponent... description) {
        this.description = List.of(description);
    }

    @Override
    public List<IChatComponent> getDescription() {
        return description;
    }

    @Override
    public void removeCategory() {
        builder.removeCategory(categoryKey);
    }
}
