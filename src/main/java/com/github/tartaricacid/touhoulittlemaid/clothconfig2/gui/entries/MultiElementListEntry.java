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
import java.util.function.Function;

import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;

// PORT: upstream clothconfig2/gui/entries/MultiElementListEntry — compose typed values from child drafts.
public class MultiElementListEntry<T> extends AbstractConfigListEntry<T> {

    private final List<AbstractConfigListEntry<?>> entries;
    private final Function<List<AbstractConfigListEntry<?>>, T> valueReader;
    private boolean expanded;

    public MultiElementListEntry(IChatComponent name, List<AbstractConfigListEntry<?>> entries,
        Function<List<AbstractConfigListEntry<?>>, T> valueReader, boolean expanded) {
        super(name);
        this.entries = List.copyOf(entries);
        this.valueReader = valueReader;
        this.expanded = expanded;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void toggleExpanded() {
        expanded = !expanded;
    }

    public List<AbstractConfigListEntry<?>> getEntries() {
        return entries;
    }

    @Override
    public T getValue() {
        return valueReader.apply(entries);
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
    public boolean requiresRestart() {
        return super.requiresRestart() || entries.stream()
            .anyMatch(AbstractConfigListEntry::requiresRestart);
    }

    @Override
    public void save() {
        entries.forEach(AbstractConfigListEntry::save);
    }

    @Override
    public void rollbackSave() {
        RuntimeException failure = new IllegalStateException("Failed to restore configuration group");
        rollbackSaves(entries, failure);
        if (failure.getSuppressed().length > 0) {
            throw failure;
        }
    }
}
