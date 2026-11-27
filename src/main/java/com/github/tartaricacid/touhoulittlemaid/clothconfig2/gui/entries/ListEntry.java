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

public final class ListEntry<T> extends AbstractListEntry<T, ValueEntry<T>> {

    public ListEntry(IChatComponent name, IChatComponent resetButtonKey, List<T> initial,
        Supplier<List<T>> defaultValue, Supplier<T> insertValue, Function<T, ValueEntry<T>> elementFactory,
        Consumer<List<T>> saveConsumer, List<IChatComponent> tooltip, boolean expanded, boolean restart) {
        super(name, resetButtonKey, initial, defaultValue, insertValue, elementFactory, saveConsumer, expanded);
        setTooltip(tooltip);
        setRequiresRestart(restart);
    }

    @Override
    public ValueEntry<T> insertElement() {
        return super.insertElement();
    }

    public void removeElement(ValueEntry<?> element) {
        super.removeElement(element);
    }
}
