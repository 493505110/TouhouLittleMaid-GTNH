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

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigCategory;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigManager;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.ConfigEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.api.GuiRegistryAccess;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class ConfigScreenProvider<T extends ConfigData> implements Supplier<GuiScreen> {

    private static final ResourceLocation TRANSPARENT_BACKGROUND = new ResourceLocation(
        Config.Gui.Background.TRANSPARENT);

    private final ConfigManager<T> manager;
    private final GuiRegistryAccess registry;
    private final GuiScreen parent;
    private Function<ConfigManager<T>, String> i18nFunction = manager -> String.format(
        "text.autoconfig.%s",
        manager.getDefinition()
            .name());
    private Function<ConfigBuilder, GuiScreen> buildFunction = ConfigBuilder::build;
    private BiFunction<String, Field, String> optionFunction = (baseI13n, field) -> String
        .format("%s.option.%s", baseI13n, field.getName());
    private BiFunction<String, String, String> categoryFunction = (baseI13n, categoryName) -> String
        .format("%s.category.%s", baseI13n, categoryName);

    public ConfigScreenProvider(ConfigManager<T> manager, GuiRegistryAccess registry, GuiScreen parent) {
        this.manager = manager;
        this.registry = registry;
        this.parent = parent;
    }

    @Deprecated
    public void setI13nFunction(Function<ConfigManager<T>, String> i18nFunction) {
        this.i18nFunction = i18nFunction;
    }

    @Deprecated
    public void setBuildFunction(Function<ConfigBuilder, GuiScreen> buildFunction) {
        this.buildFunction = buildFunction;
    }

    @Deprecated
    public void setCategoryFunction(BiFunction<String, String, String> categoryFunction) {
        this.categoryFunction = categoryFunction;
    }

    @Deprecated
    public void setOptionFunction(BiFunction<String, Field, String> optionFunction) {
        this.optionFunction = optionFunction;
    }

    @Override
    public GuiScreen get() {
        T config = manager.getConfig();
        T defaults = manager.getSerializer()
            .createDefault();

        String i18n = i18nFunction.apply(manager);

        ConfigBuilder builder = ConfigBuilder.create()
            .setParentScreen(parent)
            .setTitle(new ChatComponentTranslation(String.format("%s.title", i18n)))
            .setSavingRunnable(manager::saveOrThrow);

        Class<T> configClass = manager.getConfigClass();

        if (configClass.isAnnotationPresent(Config.Gui.Background.class)) {
            String bg = configClass.getAnnotation(Config.Gui.Background.class)
                .value();
            ResourceLocation bgId = new ResourceLocation(bg);
            if (TRANSPARENT_BACKGROUND.equals(bgId)) builder.transparentBackground();
            else builder.setDefaultBackgroundTexture(bgId);
        }

        Map<String, ResourceLocation> categoryBackgrounds = Arrays
            .stream(configClass.getAnnotationsByType(Config.Gui.CategoryBackground.class))
            .collect(toMap(Config.Gui.CategoryBackground::category, ann -> new ResourceLocation(ann.background())));

        Arrays.stream(configClass.getDeclaredFields())
            .filter(field -> !field.isSynthetic() && !Modifier.isStatic(field.getModifiers()))
            .collect(
                groupingBy(
                    field -> getOrCreateCategoryForField(field, builder, categoryBackgrounds, i18n),
                    LinkedHashMap::new,
                    toList()))
            .forEach((key, value) -> value.forEach(field -> {
                String optionI13n = optionFunction.apply(i18n, field);
                registry.getAndTransform(optionI13n, field, config, defaults, registry)
                    .forEach(key::addEntry);
            }));

        if (builder.getCategories()
            .isEmpty()) {
            builder.getOrCreateCategory(new ChatComponentTranslation(categoryFunction.apply(i18n, "default")));
        }
        return buildFunction.apply(builder);
    }

    private ConfigCategory getOrCreateCategoryForField(Field field, ConfigBuilder screenBuilder,
        Map<String, ResourceLocation> backgroundMap, String baseI13n) {
        String categoryName = "default";

        if (field.isAnnotationPresent(ConfigEntry.Category.class))
            categoryName = field.getAnnotation(ConfigEntry.Category.class)
                .value();

        IChatComponent categoryKey = new ChatComponentTranslation(categoryFunction.apply(baseI13n, categoryName));

        if (!screenBuilder.hasCategory(categoryKey)) {
            ConfigCategory category = screenBuilder.getOrCreateCategory(categoryKey);
            if (backgroundMap.containsKey(categoryName)) {
                category.setCategoryBackground(backgroundMap.get(categoryName));
            }
            return category;
        }

        return screenBuilder.getOrCreateCategory(categoryKey);
    }
}
