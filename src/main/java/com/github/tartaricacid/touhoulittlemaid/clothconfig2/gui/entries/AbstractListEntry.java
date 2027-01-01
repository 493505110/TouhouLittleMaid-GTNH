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

// PORT: upstream clothconfig2/gui/entries/AbstractListListEntry — share the list model across 1.7.10 controls.
public abstract class AbstractListEntry<T, E extends AbstractConfigListEntry<T>>
    extends AbstractConfigListEntry<List<T>> {

    private final List<T> original;
    private final List<E> elements = new ArrayList<>();
    private final Function<T, E> elementFactory;
    private final Supplier<T> insertValue;
    private final Supplier<List<T>> defaultValue;
    private final Consumer<List<T>> saveConsumer;
    private final IChatComponent resetButtonKey;
    private boolean expanded;
    private boolean saveAttempted;

    protected AbstractListEntry(IChatComponent name, IChatComponent resetButtonKey, List<T> initial,
        Supplier<List<T>> defaultValue, Supplier<T> insertValue, Function<T, E> elementFactory,
        Consumer<List<T>> saveConsumer, boolean expanded) {
        super(name);
        this.original = List.copyOf(initial);
        this.resetButtonKey = resetButtonKey;
        this.defaultValue = defaultValue;
        this.insertValue = insertValue;
        this.elementFactory = elementFactory;
        this.saveConsumer = saveConsumer;
        this.expanded = expanded;
        replaceElements(original);
    }

    public List<E> getElements() {
        return List.copyOf(elements);
    }

    public void addElement() {
        elements.add(elementFactory.apply(insertValue.get()));
    }

    public E insertElement() {
        E element = elementFactory.apply(insertValue.get());
        elements.add(0, element);
        return element;
    }

    public void removeElement(AbstractConfigListEntry<?> element) {
        elements.remove(element);
    }

    public boolean moveElement(AbstractConfigListEntry<?> element, int direction) {
        int from = elements.indexOf(element);
        int to = from + direction;
        if (from < 0 || to < 0 || to >= elements.size() || from == to) {
            return false;
        }
        elements.add(to, elements.remove(from));
        return true;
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
        List<E> replacements = values.stream()
            .map(elementFactory)
            .toList();
        elements.clear();
        elements.addAll(replacements);
    }

    @Override
    public List<T> getValue() {
        return elements.stream()
            .map(AbstractConfigListEntry::getValue)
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
    public boolean isEdited() {
        return !original.equals(getValue()) || elements.stream()
            .anyMatch(AbstractConfigListEntry::isEdited);
    }

    @Override
    public boolean requiresRestart() {
        return super.requiresRestart() || elements.stream()
            .anyMatch(AbstractConfigListEntry::requiresRestart);
    }

    @Override
    public void save() {
        if (isEdited() && saveConsumer != null) {
            saveAttempted = true;
            saveConsumer.accept(new ArrayList<>(getValue()));
        }
    }

    @Override
    public void rollbackSave() {
        if (saveAttempted) {
            saveAttempted = false;
            saveConsumer.accept(new ArrayList<>(original));
        }
    }
}
