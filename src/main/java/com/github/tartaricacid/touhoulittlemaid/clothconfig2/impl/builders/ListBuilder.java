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

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ValueEntry;

public final class ListBuilder<T> {

    private final IChatComponent fieldName;
    private final IChatComponent resetButtonKey;
    private final List<T> initial;
    private final Function<String, T> parser;
    private final Supplier<T> defaultElement;
    private Supplier<List<T>> defaults;
    private Consumer<List<T>> saveConsumer;
    private List<IChatComponent> tooltip = List.of();
    private Function<T, Optional<IChatComponent>> cellErrorSupplier = value -> Optional.empty();
    private Number min;
    private Number max;
    private boolean expanded;
    private boolean restart;

    public ListBuilder(IChatComponent fieldName, IChatComponent resetButtonKey, List<T> initial,
        Function<String, T> parser, Supplier<T> defaultElement) {
        this.fieldName = fieldName;
        this.resetButtonKey = resetButtonKey;
        this.initial = List.copyOf(initial);
        this.parser = parser;
        this.defaultElement = defaultElement;
    }

    public ListBuilder<T> setDefaultValue(List<T> defaults) {
        List<T> snapshot = List.copyOf(defaults);
        return setDefaultValue(() -> snapshot);
    }

    public ListBuilder<T> setDefaultValue(Supplier<List<T>> defaults) {
        this.defaults = defaults;
        return this;
    }

    public ListBuilder<T> setSaveConsumer(Consumer<List<T>> saveConsumer) {
        this.saveConsumer = saveConsumer;
        return this;
    }

    public ListBuilder<T> setTooltip(IChatComponent... lines) {
        this.tooltip = List.of(lines);
        return this;
    }

    public ListBuilder<T> setExpanded(boolean expanded) {
        this.expanded = expanded;
        return this;
    }

    public ListBuilder<T> setMin(Number min) {
        this.min = min;
        return this;
    }

    public ListBuilder<T> setMax(Number max) {
        this.max = max;
        return this;
    }

    public ListBuilder<T> setCellErrorSupplier(Function<T, Optional<IChatComponent>> cellErrorSupplier) {
        this.cellErrorSupplier = cellErrorSupplier;
        return this;
    }

    public ListBuilder<T> setRequiresRestart(boolean restart) {
        this.restart = restart;
        return this;
    }

    public ListBuilder<T> requireRestart() {
        return setRequiresRestart(true);
    }

    public ListEntry<T> build() {
        return new ListEntry<>(
            fieldName,
            resetButtonKey,
            initial,
            defaults,
            defaultElement,
            this::createCell,
            saveConsumer,
            tooltip,
            expanded,
            restart);
    }

    private ValueEntry<T> createCell(T value) {
        FieldBuilder<T> cell = new FieldBuilder<>(
            new ChatComponentText(""),
            resetButtonKey,
            value,
            parser,
            Object::toString);
        if (min != null) {
            cell.setMin(min);
        }
        if (max != null) {
            cell.setMax(max);
        }
        return cell.setErrorSupplier(cellErrorSupplier)
            .build();
    }
}
