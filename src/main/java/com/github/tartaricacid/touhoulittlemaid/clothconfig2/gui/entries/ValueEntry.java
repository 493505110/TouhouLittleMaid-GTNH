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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ModifierKeyCode;

public final class ValueEntry<T> extends AbstractConfigListEntry<T> {

    public enum Control {
        TEXT,
        CHOICE,
        SLIDER,
        KEY,
        MODIFIER_KEY
    }

    private final T original;
    private final IChatComponent resetButtonKey;
    private final Supplier<T> defaultValue;
    private final Consumer<T> saveConsumer;
    private final Function<T, List<IChatComponent>> tooltip;
    private final Function<T, Optional<IChatComponent>> validation;
    private final Function<String, T> parser;
    private final Function<T, String> formatter;
    private final List<T> choices;
    private final Control control;
    private final Function<ModifierKeyCode, T> keyCapture;
    private final BigDecimal minimum;
    private final BigDecimal maximum;

    private T value;
    private String text;
    private boolean parsed = true;
    private boolean saveAttempted;

    public ValueEntry(IChatComponent name, IChatComponent resetButtonKey, T value, Supplier<T> defaultValue,
        Consumer<T> saveConsumer, Function<T, List<IChatComponent>> tooltip,
        Function<T, Optional<IChatComponent>> validation, Function<String, T> parser, Function<T, String> formatter,
        List<T> choices, Control control, Function<ModifierKeyCode, T> keyCapture, BigDecimal minimum,
        BigDecimal maximum, boolean restart) {
        super(name);
        this.original = value;
        this.resetButtonKey = resetButtonKey;
        this.defaultValue = defaultValue;
        this.saveConsumer = saveConsumer;
        this.tooltip = tooltip;
        this.validation = validation;
        this.parser = parser;
        this.formatter = formatter;
        this.choices = List.copyOf(choices);
        this.control = control;
        this.keyCapture = keyCapture;
        this.minimum = minimum;
        this.maximum = maximum;
        setRequiresRestart(restart);
        setValue(value);
    }

    public Control getControl() {
        return control;
    }

    public String getText() {
        return text;
    }

    public List<T> getChoices() {
        return choices;
    }

    public String format(T option) {
        return formatter.apply(option);
    }

    @Override
    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
        this.text = formatter.apply(value);
        this.parsed = true;
    }

    public void captureKey(ModifierKeyCode input) {
        setValue(keyCapture.apply(input));
    }

    public void setText(String text) {
        this.text = text;
        try {
            T candidate = parser.apply(text);
            if (candidate == null) {
                throw new IllegalArgumentException("Unrecognized value");
            }
            value = candidate;
            parsed = true;
        } catch (IllegalArgumentException e) {
            parsed = false;
        }
    }

    public void step(int direction) {
        int index = choices.indexOf(value);
        setValue(choices.get(index < 0 ? 0 : Math.floorMod(index + direction, choices.size())));
    }

    public void setSliderPosition(double position) {
        BigDecimal range = maximum.subtract(minimum);
        setText(
            minimum.add(range.multiply(BigDecimal.valueOf(position)))
                .setScale(0, RoundingMode.HALF_UP)
                .toPlainString());
    }

    public double getSliderPosition() {
        if (minimum.compareTo(maximum) == 0) {
            return 0;
        }
        return new BigDecimal(value.toString()).subtract(minimum)
            .divide(maximum.subtract(minimum), 8, RoundingMode.HALF_UP)
            .doubleValue();
    }

    public IChatComponent getResetButtonKey() {
        return resetButtonKey;
    }

    public boolean hasDefault() {
        return defaultValue != null;
    }

    public boolean canReset() {
        return hasDefault() && (!parsed || !Objects.equals(defaultValue.get(), value));
    }

    public void reset() {
        if (hasDefault()) {
            setValue(defaultValue.get());
        }
    }

    @Override
    public Optional<IChatComponent> getError() {
        return parsed ? validation.apply(value)
            : Optional.of(new ChatComponentTranslation("text.cloth-config.error.invalid_value"));
    }

    @Override
    protected List<IChatComponent> getDefaultTooltip() {
        return tooltip.apply(value);
    }

    @Override
    public boolean isEdited() {
        return !parsed || !Objects.equals(original, value);
    }

    @Override
    public void save() {
        if (isEdited() && saveConsumer != null) {
            saveAttempted = true;
            saveConsumer.accept(value);
        }
    }

    @Override
    public void rollbackSave() {
        if (saveAttempted) {
            saveAttempted = false;
            saveConsumer.accept(original);
        }
    }
}
