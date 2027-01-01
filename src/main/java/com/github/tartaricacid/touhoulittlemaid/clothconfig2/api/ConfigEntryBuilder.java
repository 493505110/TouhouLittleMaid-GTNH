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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.api;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.gui.entries.TextDescriptionEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.builders.FieldBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.builders.ListBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.builders.SubCategoryBuilder;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream clothconfig2/api/ConfigEntryBuilder.java — use IChatComponent and 1.7.10 input codes.
@SideOnly(Side.CLIENT)
public final class ConfigEntryBuilder {

    private IChatComponent resetButtonKey = new ChatComponentTranslation("text.cloth-config.reset_value");

    private ConfigEntryBuilder() {}

    public static ConfigEntryBuilder create() {
        return new ConfigEntryBuilder();
    }

    public IChatComponent getResetButtonKey() {
        return resetButtonKey;
    }

    public ConfigEntryBuilder setResetButtonKey(IChatComponent key) {
        resetButtonKey = key;
        return this;
    }

    public FieldBuilder<Boolean> startBooleanToggle(IChatComponent name, boolean value) {
        return new FieldBuilder<>(
            name,
            resetButtonKey,
            value,
            Boolean::valueOf,
            option -> new ChatComponentTranslation("text.cloth-config.boolean.value." + option).getFormattedText())
                .choices(List.of(false, true));
    }

    public FieldBuilder<String> startTextField(IChatComponent name, String value) {
        return field(name, value, Function.identity());
    }

    public FieldBuilder<String> startStrField(IChatComponent name, String value) {
        return startTextField(name, value);
    }

    public TextDescriptionEntry startTextDescription(IChatComponent value) {
        return new TextDescriptionEntry(value);
    }

    public FieldBuilder<Integer> startIntField(IChatComponent name, int value) {
        return field(name, value, Integer::valueOf);
    }

    public FieldBuilder<Long> startLongField(IChatComponent name, long value) {
        return field(name, value, Long::valueOf);
    }

    public FieldBuilder<Float> startFloatField(IChatComponent name, float value) {
        return field(name, value, Float::valueOf);
    }

    public FieldBuilder<Double> startDoubleField(IChatComponent name, double value) {
        return field(name, value, Double::valueOf);
    }

    public FieldBuilder<Integer> startIntSlider(IChatComponent name, int value, int min, int max) {
        return startIntField(name, value).slider(min, max);
    }

    public FieldBuilder<Long> startLongSlider(IChatComponent name, long value, long min, long max) {
        return startLongField(name, value).slider(min, max);
    }

    public FieldBuilder<Integer> startColorField(IChatComponent name, int value) {
        return color(name, value & 0xFFFFFF, 6);
    }

    public FieldBuilder<Integer> startAlphaColorField(IChatComponent name, int value) {
        return color(name, value, 8);
    }

    private FieldBuilder<Integer> color(IChatComponent name, int value, int digits) {
        return new FieldBuilder<>(name, resetButtonKey, value, input -> {
            if (input.length() != digits + 1 || input.charAt(0) != '#') {
                throw new IllegalArgumentException("Expected a hexadecimal color");
            }
            return Integer.parseUnsignedInt(input.substring(1), 16);
        }, color -> String.format(Locale.ROOT, "#%0" + digits + "X", color));
    }

    public <T extends Enum<T>> FieldBuilder<T> startEnumSelector(IChatComponent name, Class<T> type, T value) {
        return startSelector(name, type.getEnumConstants(), value);
    }

    public <T> FieldBuilder<T> startSelector(IChatComponent name, T[] options, T value) {
        return field(name, value, input -> value).choices(Arrays.asList(options));
    }

    public <T> FieldBuilder<T> startDropdownMenu(IChatComponent name, T value, Function<String, T> parser,
        Function<T, IChatComponent> formatter) {
        return field(name, value, parser).setNameProvider(formatter);
    }

    public FieldBuilder<String> startStringDropdownMenu(IChatComponent name, String value) {
        return startStrField(name, value);
    }

    public FieldBuilder<Integer> startKeyCodeField(IChatComponent name, int value) {
        return new FieldBuilder<>(name, resetButtonKey, value, Integer::valueOf, code -> {
            if (code == 0) {
                return new ChatComponentTranslation("text.cloth-config.key.none").getUnformattedText();
            }
            if (code < 0) {
                return "Mouse " + (code + 101);
            }
            String key = Keyboard.getKeyName(code);
            return key == null ? Integer.toString(code) : key;
        }).key();
    }

    public FieldBuilder<Integer> fillKeybindingField(IChatComponent name, KeyBinding binding) {
        return startKeyCodeField(name, binding.getKeyCode()).setDefaultValue(binding.getKeyCodeDefault())
            .setSaveConsumer(code -> {
                binding.setKeyCode(code);
                KeyBinding.resetKeyBindingArrayAndHash();
                Minecraft.getMinecraft().gameSettings.saveOptions();
            });
    }

    public FieldBuilder<ModifierKeyCode> startModifierKeyCodeField(IChatComponent name, ModifierKeyCode value) {
        return new FieldBuilder<>(
            name,
            resetButtonKey,
            value,
            input -> null,
            code -> code.getLocalizedName()
                .getUnformattedText()).modifierKey(Function.identity());
    }

    public ListBuilder<String> startStrList(IChatComponent name, List<String> values) {
        return list(name, values, Function.identity(), () -> "");
    }

    public ListBuilder<Integer> startIntList(IChatComponent name, List<Integer> values) {
        return list(name, values, Integer::valueOf, () -> 0);
    }

    public ListBuilder<Long> startLongList(IChatComponent name, List<Long> values) {
        return list(name, values, Long::valueOf, () -> 0L);
    }

    public ListBuilder<Float> startFloatList(IChatComponent name, List<Float> values) {
        return list(name, values, Float::valueOf, () -> 0F);
    }

    public ListBuilder<Double> startDoubleList(IChatComponent name, List<Double> values) {
        return list(name, values, Double::valueOf, () -> 0D);
    }

    public SubCategoryBuilder startSubCategory(IChatComponent name) {
        return startSubCategory(name, List.of());
    }

    public SubCategoryBuilder startSubCategory(IChatComponent name,
        List<? extends AbstractConfigListEntry<?>> entries) {
        return new SubCategoryBuilder(name, entries);
    }

    private <T> FieldBuilder<T> field(IChatComponent name, T value, Function<String, T> parser) {
        return new FieldBuilder<>(name, resetButtonKey, value, parser, Object::toString);
    }

    private <T> ListBuilder<T> list(IChatComponent name, List<T> values, Function<String, T> parser,
        Supplier<T> insert) {
        return new ListBuilder<>(name, resetButtonKey, values, parser, insert);
    }
}
