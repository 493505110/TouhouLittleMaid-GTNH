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

package com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;

import blue.endless.jankson.Jankson;
import blue.endless.jankson.api.SyntaxError;

public class JanksonConfigSerializer<T extends ConfigData> extends FileConfigSerializer<T> {

    private final Jankson jankson;

    public JanksonConfigSerializer(Config definition, Class<T> configClass, Jankson jankson) {
        super(definition, configClass, ".json5");
        this.jankson = jankson;
    }

    public JanksonConfigSerializer(Config definition, Class<T> configClass) {
        this(
            definition,
            configClass,
            Jankson.builder()
                .build());
    }

    @Override
    protected void write(T config, Path path) throws IOException {
        try (var writer = Files.newBufferedWriter(path)) {
            writer.write(
                jankson.toJson(config)
                    .toJson(true, true));
        }
    }

    @Override
    protected T read(Path path) throws IOException, SyntaxError {
        return jankson.fromJson(jankson.load(path.toFile()), configClass);
    }
}
