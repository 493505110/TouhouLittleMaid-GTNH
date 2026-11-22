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

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;

// PORT: upstream YamlConfigSerializer.java — load a fixed config class with SnakeYAML 2.x.
public class YamlConfigSerializer<T extends ConfigData> extends FileConfigSerializer<T> {

    private final Yaml yaml;

    public YamlConfigSerializer(Config definition, Class<T> configClass, Yaml yaml) {
        super(definition, configClass, ".yaml");
        this.yaml = yaml;
    }

    public YamlConfigSerializer(Config definition, Class<T> configClass) {
        this(definition, configClass, createYaml(configClass));
    }

    private static Yaml createYaml(Class<?> configClass) {
        LoaderOptions options = new LoaderOptions();
        // Upstream versions wrote a Java tag for the root configuration class.
        options.setTagInspector(
            tag -> tag.getClassName()
                .equals(configClass.getName()));
        return new Yaml(options);
    }

    @Override
    protected void write(T config, Path path) throws IOException {
        try (var writer = Files.newBufferedWriter(path)) {
            writer.write(yaml.dumpAsMap(config));
        }
    }

    @Override
    protected T read(Path path) throws IOException {
        try (var reader = Files.newBufferedReader(path)) {
            return yaml.loadAs(reader, configClass);
        }
    }
}
