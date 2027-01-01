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
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;

// PORT: upstream clothconfig2/gui/entries/NestedListListEntry — cells provide typed 1.7.10 entries.
public final class NestedListListEntry<T> extends AbstractListEntry<T, AbstractConfigListEntry<T>> {

    public NestedListListEntry(IChatComponent name, IChatComponent resetButtonKey, List<T> initial,
        Supplier<List<T>> defaultValue, Supplier<T> insertValue, Function<T, AbstractConfigListEntry<T>> elementFactory,
        Consumer<List<T>> saveConsumer, boolean expanded) {
        super(name, resetButtonKey, initial, defaultValue, insertValue, elementFactory, saveConsumer, expanded);
    }
}
