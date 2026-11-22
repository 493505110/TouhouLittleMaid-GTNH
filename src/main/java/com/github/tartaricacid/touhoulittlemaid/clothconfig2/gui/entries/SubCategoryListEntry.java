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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries;

import java.util.List;
import java.util.Optional;

import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;

public final class SubCategoryListEntry extends AbstractConfigListEntry<List<AbstractConfigListEntry<?>>> {

    private final List<AbstractConfigListEntry<?>> entries;
    private final List<IChatComponent> tooltip;
    private boolean expanded;

    public SubCategoryListEntry(IChatComponent name, List<AbstractConfigListEntry<?>> entries,
        List<IChatComponent> tooltip, boolean expanded) {
        super(name);
        this.entries = List.copyOf(entries);
        this.tooltip = List.copyOf(tooltip);
        this.expanded = expanded;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void toggleExpanded() {
        expanded = !expanded;
    }

    @Override
    public List<AbstractConfigListEntry<?>> getValue() {
        return entries;
    }

    @Override
    public boolean isEdited() {
        return entries.stream()
            .anyMatch(AbstractConfigListEntry::isEdited);
    }

    @Override
    public Optional<IChatComponent> getError() {
        return entries.stream()
            .flatMap(
                entry -> entry.getError()
                    .stream())
            .findFirst();
    }

    @Override
    protected List<IChatComponent> getDefaultTooltip() {
        return tooltip;
    }

    @Override
    public boolean requiresRestart() {
        return entries.stream()
            .anyMatch(AbstractConfigListEntry::requiresRestart);
    }

    @Override
    public void save() {
        entries.forEach(AbstractConfigListEntry::save);
    }
}
