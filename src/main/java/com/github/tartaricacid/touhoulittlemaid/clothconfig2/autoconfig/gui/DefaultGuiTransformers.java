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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigEntryBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.ConfigEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.GuiRegistry;

// PORT: upstream autoconfig/gui/DefaultGuiTransformers.java — use 1.7.10 chat translations.
public final class DefaultGuiTransformers {

    private DefaultGuiTransformers() {}

    public static GuiRegistry apply(GuiRegistry registry) {
        registry.registerAnnotationTransformer((entries, key, field, config, defaults, access) -> {
            int count = field.getAnnotation(ConfigEntry.Gui.Tooltip.class)
                .count();
            List<IChatComponent> tooltip = IntStream.range(0, count)
                .mapToObj(
                    index -> (IChatComponent) new ChatComponentTranslation(
                        key + ".@Tooltip" + (count == 1 ? "" : "[" + index + "]")))
                .toList();
            entries.forEach(entry -> entry.setTooltip(tooltip));
            return entries;
        }, ConfigEntry.Gui.Tooltip.class);
        registry.registerAnnotationTransformer((entries, key, field, config, defaults, access) -> {
            entries.forEach(entry -> entry.setTooltip(List.of()));
            return entries;
        }, ConfigEntry.Gui.NoTooltip.class);
        registry.registerAnnotationTransformer((entries, key, field, config, defaults, access) -> {
            if (entries.isEmpty()) {
                return entries;
            }
            var result = new ArrayList<>(entries);
            result.add(
                0,
                ConfigEntryBuilder.create()
                    .startTextDescription(new ChatComponentTranslation(key + ".@PrefixText")));
            return result;
        }, ConfigEntry.Gui.PrefixText.class);
        registry.registerAnnotationTransformer((entries, key, field, config, defaults, access) -> {
            boolean restart = field.getAnnotation(ConfigEntry.Gui.RequiresRestart.class)
                .value();
            entries.forEach(entry -> entry.setRequiresRestart(restart));
            return entries;
        }, ConfigEntry.Gui.RequiresRestart.class);
        return registry;
    }
}
