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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;

public final class ListEntry<T> extends AbstractConfigListEntry<List<T>> {

    private final List<T> original;
    private final List<ValueEntry<T>> elements = new ArrayList<>();
    private final Function<T, ValueEntry<T>> elementFactory;
    private final Supplier<T> insertValue;
    private final Supplier<List<T>> defaultValue;
    private final Consumer<List<T>> saveConsumer;
    private final List<IChatComponent> tooltip;
    private final IChatComponent resetButtonKey;

    private boolean expanded;

    public ListEntry(IChatComponent name, IChatComponent resetButtonKey, List<T> initial,
        Supplier<List<T>> defaultValue, Supplier<T> insertValue, Function<T, ValueEntry<T>> elementFactory,
        Consumer<List<T>> saveConsumer, List<IChatComponent> tooltip, boolean expanded, boolean restart) {
        super(name);
        this.original = List.copyOf(initial);
        this.resetButtonKey = resetButtonKey;
        this.defaultValue = defaultValue;
        this.insertValue = insertValue;
        this.elementFactory = elementFactory;
        this.saveConsumer = saveConsumer;
        this.tooltip = List.copyOf(tooltip);
        this.expanded = expanded;
        setRequiresRestart(restart);
        replaceElements(original);
    }

    public List<ValueEntry<T>> getElements() {
        return List.copyOf(elements);
    }

    public void addElement() {
        elements.add(elementFactory.apply(insertValue.get()));
    }

    public ValueEntry<T> insertElement() {
        ValueEntry<T> cell = elementFactory.apply(insertValue.get());
        elements.add(0, cell);
        return cell;
    }

    public void removeElement(ValueEntry<?> element) {
        elements.remove(element);
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void toggleExpanded() {
        expanded = !expanded;
    }

    public IChatComponent getResetButtonKey() {
        return resetButtonKey;
    }

    public boolean hasDefault() {
        return defaultValue != null;
    }

    public boolean canReset() {
        return hasDefault() && (!getValue().equals(defaultValue.get()) || getError().isPresent());
    }

    public void reset() {
        if (hasDefault()) {
            replaceElements(defaultValue.get());
        }
    }

    private void replaceElements(List<T> values) {
        elements.clear();
        for (T value : values) {
            elements.add(elementFactory.apply(value));
        }
    }

    @Override
    public List<T> getValue() {
        return elements.stream()
            .map(ValueEntry::getValue)
            .toList();
    }

    @Override
    public Optional<IChatComponent> getError() {
        return elements.stream()
            .flatMap(
                element -> element.getError()
                    .stream())
            .findFirst();
    }

    @Override
    protected List<IChatComponent> getDefaultTooltip() {
        return tooltip;
    }

    @Override
    public boolean isEdited() {
        return !original.equals(getValue()) || elements.stream()
            .anyMatch(ValueEntry::isEdited);
    }

    @Override
    public void save() {
        if (isEdited() && saveConsumer != null) {
            saveConsumer.accept(new ArrayList<>(getValue()));
        }
    }
}
