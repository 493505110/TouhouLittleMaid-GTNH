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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiScreen;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.ConfigScreenProvider;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.DefaultGuiProviders;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.DefaultGuiTransformers;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.ComposedGuiRegistryAccess;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.DefaultGuiRegistryAccess;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.GuiRegistry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer.ConfigSerializer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class AutoConfig {

    public static final String MOD_ID = "autoconfig1u";

    private static final Map<Class<? extends ConfigData>, ConfigHolder<?>> holders = new HashMap<>();

    private AutoConfig() {}

    public static <T extends ConfigData> ConfigHolder<T> register(Class<T> configClass,
        ConfigSerializer.Factory<T> serializerFactory) {
        Objects.requireNonNull(configClass);
        Objects.requireNonNull(serializerFactory);

        if (holders.containsKey(configClass)) {
            throw new RuntimeException(String.format("Config '%s' already registered", configClass));
        }

        Config definition = configClass.getAnnotation(Config.class);

        if (definition == null) {
            throw new RuntimeException(String.format("No @Config annotation on %s!", configClass));
        }

        ConfigSerializer<T> serializer = serializerFactory.create(definition, configClass);
        ConfigManager<T> manager = new ConfigManager<>(definition, configClass, serializer);
        holders.put(configClass, manager);

        return manager;
    }

    public static <T extends ConfigData> ConfigHolder<T> getConfigHolder(Class<T> configClass) {
        Objects.requireNonNull(configClass);
        if (holders.containsKey(configClass)) {
            return (ConfigHolder<T>) holders.get(configClass);
        } else {
            throw new RuntimeException(String.format("Config '%s' has not been registered", configClass));
        }
    }

    @SideOnly(Side.CLIENT)
    public static <T extends ConfigData> GuiRegistry getGuiRegistry(Class<T> configClass) {
        return ClientOnly.guiRegistries.computeIfAbsent(configClass, n -> new GuiRegistry());
    }

    @SideOnly(Side.CLIENT)
    public static <T extends ConfigData> Supplier<GuiScreen> getConfigScreen(Class<T> configClass, GuiScreen parent) {
        return new ConfigScreenProvider<>(
            (ConfigManager<T>) AutoConfig.getConfigHolder(configClass),
            new ComposedGuiRegistryAccess(
                getGuiRegistry(configClass),
                ClientOnly.defaultGuiRegistry,
                new DefaultGuiRegistryAccess()),
            parent);
    }

    @SideOnly(Side.CLIENT)
    private static class ClientOnly {

        private static final Map<Class<? extends ConfigData>, GuiRegistry> guiRegistries = new HashMap<>();
        private static final GuiRegistry defaultGuiRegistry = DefaultGuiTransformers
            .apply(DefaultGuiProviders.apply(new GuiRegistry()));
    }
}
