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

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.AbstractConfigListEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.api.ConfigEntryBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.ConfigEntry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.GuiRegistry;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.gui.registry.api.GuiRegistryAccess;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.util.Utils;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.builders.FieldBuilder;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.impl.builders.ListBuilder;

// PORT: upstream autoconfig/gui/DefaultGuiProviders.java — build entries with the bundled 1.7.10 widgets.
public final class DefaultGuiProviders {

    private static final ConfigEntryBuilder ENTRIES = ConfigEntryBuilder.create();

    private DefaultGuiProviders() {}

    public static GuiRegistry apply(GuiRegistry registry) {
        registry.registerAnnotationProvider(
            (key, field, config, defaults, access) -> List.of(),
            ConfigEntry.Gui.Excluded.class);
        registry.registerAnnotationProvider(DefaultGuiProviders::children, ConfigEntry.Gui.TransitiveObject.class);
        registry.registerAnnotationProvider(
            (key, field, config, defaults, access) -> List.of(
                ENTRIES
                    .startSubCategory(new ChatComponentTranslation(key), children(key, field, config, defaults, access))
                    .setExpanded(
                        field.getAnnotation(ConfigEntry.Gui.CollapsibleObject.class)
                            .startExpanded())
                    .build()),
            ConfigEntry.Gui.CollapsibleObject.class);
        registry.registerAnnotationProvider((key, field, config, defaults, access) -> {
            boolean alpha = field.getAnnotation(ConfigEntry.ColorPicker.class)
                .allowAlpha();
            IChatComponent label = new ChatComponentTranslation(key);
            int value = read(field, config, defaults, 0);
            FieldBuilder<Integer> entry = alpha ? ENTRIES.startAlphaColorField(label, value)
                : ENTRIES.startColorField(label, value);
            return List.of(bind(entry, field, config, defaults, 0));
        }, field -> field.getType() == int.class || field.getType() == Integer.class, ConfigEntry.ColorPicker.class);

        registry.registerAnnotationProvider((key, field, config, defaults, access) -> {
            ConfigEntry.BoundedDiscrete bounds = field.getAnnotation(ConfigEntry.BoundedDiscrete.class);
            var entry = ENTRIES.startIntSlider(
                new ChatComponentTranslation(key),
                read(field, config, defaults, 0),
                Math.toIntExact(bounds.min()),
                Math.toIntExact(bounds.max()));
            return List.of(bind(entry, field, config, defaults, 0));
        },
            field -> field.getType() == int.class || field.getType() == Integer.class,
            ConfigEntry.BoundedDiscrete.class);
        registry.registerAnnotationProvider((key, field, config, defaults, access) -> {
            ConfigEntry.BoundedDiscrete bounds = field.getAnnotation(ConfigEntry.BoundedDiscrete.class);
            var entry = ENTRIES.startLongSlider(
                new ChatComponentTranslation(key),
                read(field, config, defaults, 0L),
                bounds.min(),
                bounds.max());
            return List.of(bind(entry, field, config, defaults, 0L));
        }, field -> field.getType() == long.class || field.getType() == Long.class, ConfigEntry.BoundedDiscrete.class);

        scalar(registry, false, ENTRIES::startBooleanToggle, boolean.class, Boolean.class);
        scalar(registry, 0, ENTRIES::startIntField, int.class, Integer.class);
        scalar(registry, 0L, ENTRIES::startLongField, long.class, Long.class);
        scalar(registry, 0F, ENTRIES::startFloatField, float.class, Float.class);
        scalar(registry, 0D, ENTRIES::startDoubleField, double.class, Double.class);
        scalar(registry, "", ENTRIES::startStrField, String.class);

        list(registry, ENTRIES::startIntList, Integer.class, int.class);
        list(registry, ENTRIES::startLongList, Long.class, long.class);
        list(registry, ENTRIES::startFloatList, Float.class, float.class);
        list(registry, ENTRIES::startDoubleList, Double.class, double.class);
        list(registry, ENTRIES::startStrList, String.class, String.class);
        registry.registerPredicateProvider(
            DefaultGuiProviders::enumEntry,
            field -> field.getType()
                .isEnum());
        return registry;
    }

    private static <T> void scalar(GuiRegistry registry, T fallback,
        BiFunction<IChatComponent, T, FieldBuilder<T>> builder, Class<?>... supportedTypes) {
        registry.registerTypeProvider(
            (key, field, config, defaults, access) -> List.of(
                bind(
                    builder.apply(new ChatComponentTranslation(key), read(field, config, defaults, fallback)),
                    field,
                    config,
                    defaults,
                    fallback)),
            supportedTypes);
    }

    private static <T> AbstractConfigListEntry<T> bind(FieldBuilder<T> builder, Field field, Object config,
        Object defaults, T fallback) {
        return builder.setDefaultValue(() -> Utils.getUnsafely(field, defaults, fallback))
            .setSaveConsumer(value -> Utils.setUnsafely(field, config, value))
            .build();
    }

    private static <T> T read(Field field, Object config, Object defaults, T fallback) {
        return Utils.getUnsafely(field, config, Utils.getUnsafely(field, defaults, fallback));
    }

    private static List<AbstractConfigListEntry<?>> enumEntry(String key, Field field, Object config, Object defaults,
        GuiRegistryAccess access) {
        Object[] constants = field.getType()
            .getEnumConstants();
        if (constants.length == 0) {
            return List.of();
        }
        Object value = read(field, config, defaults, constants[0]);
        IChatComponent label = new ChatComponentTranslation(key);
        ConfigEntry.Gui.EnumHandler handler = field.getAnnotation(ConfigEntry.Gui.EnumHandler.class);
        FieldBuilder<Object> entry;
        if (handler != null && handler.option() == ConfigEntry.Gui.EnumHandler.EnumDisplayOption.BUTTON) {
            entry = ENTRIES.startSelector(label, constants, value);
        } else {
            entry = ENTRIES.startDropdownMenu(
                label,
                value,
                input -> Arrays.stream(constants)
                    .filter(
                        option -> option.toString()
                            .equalsIgnoreCase(input))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unknown enum option")),
                option -> new ChatComponentTranslation(option.toString()))
                .setSelections(Arrays.asList(constants));
        }
        return List.of(bind(entry, field, config, defaults, constants[0]));
    }

    private static <T> void list(GuiRegistry registry, BiFunction<IChatComponent, List<T>, ListBuilder<T>> builder,
        Class<T> type, Class<?> arrayType) {
        Predicate<Field> matches = field -> field.getType()
            .getComponentType() == arrayType
            || field.getType()
                .getComponentType() == type
            || type.equals(listElementType(field.getGenericType(), Map.of()));
        registry.registerPredicateProvider((key, field, config, defaults, access) -> {
            List<T> values = asList(Utils.getUnsafely(field, config), type);
            return List.of(
                builder.apply(new ChatComponentTranslation(key), values)
                    .setDefaultValue(() -> asList(Utils.getUnsafely(field, defaults), type))
                    .setSaveConsumer(items -> {
                        if (field.getType()
                            .isArray()) {
                            Object array = Array.newInstance(
                                field.getType()
                                    .getComponentType(),
                                items.size());
                            for (int i = 0; i < items.size(); i++) {
                                Array.set(array, i, items.get(i));
                            }
                            Utils.setUnsafely(field, config, array);
                        } else {
                            Utils.setUnsafely(field, config, copyList(field, config, defaults, items));
                        }
                    })
                    .build());
        }, matches);
    }

    private static Type listElementType(Type declaration, Map<TypeVariable<?>, Type> inherited) {
        Class<?> raw;
        Map<TypeVariable<?>, Type> arguments = new HashMap<>(inherited);
        if (declaration instanceof ParameterizedType generic && generic.getRawType() instanceof Class<?>type) {
            raw = type;
            TypeVariable<?>[] variables = raw.getTypeParameters();
            Type[] values = generic.getActualTypeArguments();
            for (int index = 0; index < variables.length; index++) {
                arguments.put(variables[index], inherited.getOrDefault(values[index], values[index]));
            }
        } else if (declaration instanceof Class<?>type) {
            raw = type;
        } else {
            return null;
        }
        if (!List.class.isAssignableFrom(raw)) {
            return null;
        }
        if (raw == List.class) {
            return arguments.get(raw.getTypeParameters()[0]);
        }
        for (Type implemented : raw.getGenericInterfaces()) {
            Type elementType = listElementType(implemented, arguments);
            if (elementType != null) {
                return elementType;
            }
        }
        return listElementType(raw.getGenericSuperclass(), arguments);
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> copyList(Field field, Object config, Object defaults, List<T> items) {
        Class<?> listType = field.getType();
        if (listType.isAssignableFrom(ArrayList.class)) {
            return new ArrayList<>(items);
        }
        if (listType.isAssignableFrom(LinkedList.class)) {
            return new LinkedList<>(items);
        }
        if (listType.isInterface() || Modifier.isAbstract(listType.getModifiers())) {
            Object current = Utils.getUnsafely(field, config, Utils.getUnsafely(field, defaults));
            if (current == null) {
                throw new IllegalArgumentException("No list implementation for config field " + field);
            }
            listType = current.getClass();
        }
        try {
            Constructor<?> constructor;
            boolean acceptsItems;
            try {
                constructor = listType.getDeclaredConstructor(Collection.class);
                acceptsItems = true;
            } catch (NoSuchMethodException ignored) {
                constructor = listType.getDeclaredConstructor();
                acceptsItems = false;
            }
            constructor.setAccessible(true);
            List<T> result = (List<T>) (acceptsItems ? constructor.newInstance(new ArrayList<>(items))
                : constructor.newInstance());
            if (!acceptsItems) {
                result.clear();
                result.addAll(items);
            }
            return result;
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot create list for config field " + field, e);
        }
    }

    private static <T> List<T> asList(Object value, Class<T> type) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?>list) {
            return list.stream()
                .map(type::cast)
                .toList();
        }
        return IntStream.range(0, Array.getLength(value))
            .mapToObj(index -> type.cast(Array.get(value, index)))
            .toList();
    }

    private static List<AbstractConfigListEntry<?>> children(String key, Field field, Object config, Object defaults,
        GuiRegistryAccess access) {
        Object current = Utils.getUnsafely(field, config);
        if (current == null) {
            return List.of();
        }
        Object fallback = Utils.getUnsafely(field, defaults);
        return Arrays.stream(
            field.getType()
                .getDeclaredFields())
            .filter(child -> !child.isSynthetic() && !Modifier.isStatic(child.getModifiers()))
            .flatMap(
                child -> access.getAndTransform(key + "." + child.getName(), child, current, fallback, access)
                    .stream())
            .toList();
    }
}
