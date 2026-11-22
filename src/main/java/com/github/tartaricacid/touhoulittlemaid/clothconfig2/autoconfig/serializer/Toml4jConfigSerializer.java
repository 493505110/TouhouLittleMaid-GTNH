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
import java.nio.file.Path;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.moandjiezana.toml.Toml;
import com.moandjiezana.toml.TomlWriter;

public class Toml4jConfigSerializer<T extends ConfigData> extends FileConfigSerializer<T> {

    private final TomlWriter writer;

    public Toml4jConfigSerializer(Config definition, Class<T> configClass, TomlWriter writer) {
        super(definition, configClass, ".toml");
        this.writer = writer;
    }

    public Toml4jConfigSerializer(Config definition, Class<T> configClass) {
        this(definition, configClass, new TomlWriter());
    }

    @Override
    protected void write(T config, Path path) throws IOException {
        writer.write(config, path.toFile());
    }

    @Override
    protected T read(Path path) {
        return new Toml().read(path.toFile())
            .to(configClass);
    }
}
