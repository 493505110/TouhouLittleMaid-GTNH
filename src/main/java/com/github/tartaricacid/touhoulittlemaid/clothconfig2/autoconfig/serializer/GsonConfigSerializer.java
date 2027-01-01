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
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

public class GsonConfigSerializer<T extends ConfigData> extends FileConfigSerializer<T> {

    private final Gson gson;

    public GsonConfigSerializer(Config definition, Class<T> configClass, Gson gson) {
        super(definition, configClass, ".json");
        this.gson = gson;
    }

    public GsonConfigSerializer(Config definition, Class<T> configClass) {
        this(
            definition,
            configClass,
            new GsonBuilder().setPrettyPrinting()
                .create());
    }

    @Override
    protected void write(T config, Path path) throws IOException {
        try (var writer = Files.newBufferedWriter(path)) {
            gson.toJson(config, writer);
        }
    }

    @Override
    protected T read(Path path) throws IOException {
        try (var reader = Files.newBufferedReader(path)) {
            return gson.fromJson(reader, configClass);
        }
    }
}
