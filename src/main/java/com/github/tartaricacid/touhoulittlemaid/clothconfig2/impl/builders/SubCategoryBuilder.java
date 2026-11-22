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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.builders;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.SubCategoryListEntry;

public final class SubCategoryBuilder {

    private final IChatComponent name;
    private final List<AbstractConfigListEntry<?>> entries;
    private List<IChatComponent> tooltip = List.of();
    private boolean expanded;

    public SubCategoryBuilder(IChatComponent name, List<? extends AbstractConfigListEntry<?>> entries) {
        this.name = name;
        this.entries = new ArrayList<>(entries);
    }

    public SubCategoryBuilder add(AbstractConfigListEntry<?> entry) {
        entries.add(entry);
        return this;
    }

    public SubCategoryBuilder setTooltip(IChatComponent... lines) {
        tooltip = List.of(lines);
        return this;
    }

    public SubCategoryBuilder setExpanded(boolean expanded) {
        this.expanded = expanded;
        return this;
    }

    public SubCategoryListEntry build() {
        return new SubCategoryListEntry(name, entries, tooltip, expanded);
    }
}
