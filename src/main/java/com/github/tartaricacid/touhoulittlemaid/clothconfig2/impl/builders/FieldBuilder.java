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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ModifierKeyCode;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.ValueEntry;

public final class FieldBuilder<T> {

    private final IChatComponent name;
    private final IChatComponent resetButtonKey;
    private final T value;
    private final Function<String, T> parser;
    private Function<T, String> formatter;
    private List<T> choices = List.of();
    private ValueEntry.Control control = ValueEntry.Control.TEXT;
    private Function<ModifierKeyCode, T> keyCapture;
    private BigDecimal min;
    private BigDecimal max;
    private Consumer<T> saveConsumer;
    private Supplier<T> defaultValue;
    private Function<T, List<IChatComponent>> tooltip = value -> List.of();
    private Function<T, Optional<IChatComponent>> errorSupplier = value -> Optional.empty();
    private boolean restart;

    public FieldBuilder(IChatComponent name, IChatComponent resetButtonKey, T value, Function<String, T> parser,
        Function<T, String> formatter) {
        this.name = name;
        this.resetButtonKey = resetButtonKey;
        this.value = value;
        this.parser = parser;
        this.formatter = formatter;
    }

    public FieldBuilder<T> setDefaultValue(T value) {
        return setDefaultValue(() -> value);
    }

    public FieldBuilder<T> setDefaultValue(Supplier<T> value) {
        this.defaultValue = value;
        return this;
    }

    public FieldBuilder<T> setSaveConsumer(Consumer<T> saveConsumer) {
        this.saveConsumer = saveConsumer;
        return this;
    }

    public FieldBuilder<T> setTooltip(IChatComponent... lines) {
        List<IChatComponent> tooltipLines = List.of(lines);
        this.tooltip = value -> tooltipLines;
        return this;
    }

    public FieldBuilder<T> setTooltipSupplier(Function<T, Optional<IChatComponent[]>> tooltipSupplier) {
        this.tooltip = value -> tooltipSupplier.apply(value)
            .map(List::of)
            .orElseGet(List::of);
        return this;
    }

    public FieldBuilder<T> setErrorSupplier(Function<T, Optional<IChatComponent>> errorSupplier) {
        this.errorSupplier = errorSupplier;
        return this;
    }

    public FieldBuilder<T> setMin(Number min) {
        this.min = new BigDecimal(min.toString());
        return this;
    }

    public FieldBuilder<T> setMax(Number max) {
        this.max = new BigDecimal(max.toString());
        return this;
    }

    public FieldBuilder<T> setRequiresRestart(boolean restart) {
        this.restart = restart;
        return this;
    }

    public FieldBuilder<T> requireRestart() {
        return setRequiresRestart(true);
    }

    public FieldBuilder<T> setNameProvider(Function<T, IChatComponent> formatter) {
        this.formatter = option -> formatter.apply(option)
            .getFormattedText();
        return this;
    }

    public FieldBuilder<T> choices(List<T> choices) {
        if (choices.isEmpty()) {
            throw new IllegalArgumentException("A selector needs at least one choice");
        }
        this.choices = choices;
        this.control = ValueEntry.Control.CHOICE;
        return this;
    }

    public FieldBuilder<T> setSelections(List<T> selections) {
        this.choices = List.copyOf(selections);
        return this;
    }

    public FieldBuilder<T> slider(Number min, Number max) {
        this.control = ValueEntry.Control.SLIDER;
        return setMin(min).setMax(max);
    }

    public FieldBuilder<T> key() {
        this.control = ValueEntry.Control.KEY;
        this.keyCapture = input -> parser.apply(Integer.toString(input.keyCode()));
        return this;
    }

    public FieldBuilder<T> modifierKey(Function<ModifierKeyCode, T> capture) {
        this.control = ValueEntry.Control.MODIFIER_KEY;
        this.keyCapture = capture;
        return this;
    }

    public ValueEntry<T> build() {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new IllegalArgumentException("Minimum exceeds maximum");
        }
        return new ValueEntry<>(
            name,
            resetButtonKey,
            value,
            defaultValue,
            saveConsumer,
            tooltip,
            this::validate,
            parser,
            formatter,
            choices,
            control,
            keyCapture,
            min,
            max,
            restart);
    }

    private Optional<IChatComponent> validate(T value) {
        if ((value instanceof Double number && !Double.isFinite(number))
            || (value instanceof Float single && !Float.isFinite(single))) {
            return Optional.of(new ChatComponentTranslation("text.cloth-config.error.invalid_value"));
        }
        if (min != null || max != null) {
            if (!(value instanceof Number)) {
                throw new IllegalStateException("Bounds require a numeric value");
            }
            BigDecimal number;
            try {
                number = new BigDecimal(value.toString());
            } catch (NumberFormatException e) {
                return Optional.of(new ChatComponentTranslation("text.cloth-config.error.invalid_value"));
            }
            if (min != null && number.compareTo(min) < 0) {
                return Optional
                    .of(new ChatComponentTranslation("text.cloth-config.error.minimum", min.toPlainString()));
            }
            if (max != null && number.compareTo(max) > 0) {
                return Optional
                    .of(new ChatComponentTranslation("text.cloth-config.error.maximum", max.toPlainString()));
            }
        }
        return errorSupplier.apply(value);
    }
}
