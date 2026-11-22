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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.api;

import java.lang.reflect.Field;
import java.util.List;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public interface GuiRegistryAccess extends GuiProvider, GuiTransformer {

    default List<AbstractConfigListEntry<?>> getAndTransform(String i18n, Field field, Object config, Object defaults,
        GuiRegistryAccess registry) {
        return transform(get(i18n, field, config, defaults, registry), i18n, field, config, defaults, registry);
    }
}
