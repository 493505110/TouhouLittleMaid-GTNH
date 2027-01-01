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
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.nodes.AnchorNode;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.util.Utils;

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
        // Derive the finite tag policy only from trusted Java defaults, never from YAML input.
        // SnakeYAML already removes tags for explicitly declared bean types. The remaining
        // tags identify default implementations stored behind Object, interfaces or collections.
        Set<Tag> allowed = new HashSet<>();
        allowed.add(new Tag(configClass));
        Node defaults = new Yaml().represent(Utils.constructUnsafely(configClass));
        collectTags(defaults, allowed, Collections.newSetFromMap(new IdentityHashMap<>()));
        Set<Tag> trustedTags = Set.copyOf(allowed);
        LoaderOptions options = new LoaderOptions();
        // Upstream versions wrote a Java tag for the root configuration class.
        options.setTagInspector(trustedTags::contains);
        return new Yaml(options);
    }

    private static void collectTags(Node node, Set<Tag> allowed, Set<Node> visited) {
        if (!visited.add(node)) {
            return;
        }
        if (node.getTag()
            .isCustomGlobal()) {
            allowed.add(node.getTag());
        }
        if (node instanceof AnchorNode anchor) {
            collectTags(anchor.getRealNode(), allowed, visited);
        } else if (node instanceof MappingNode mapping) {
            mapping.getValue()
                .forEach(tuple -> {
                    collectTags(tuple.getKeyNode(), allowed, visited);
                    collectTags(tuple.getValueNode(), allowed, visited);
                });
        } else if (node instanceof SequenceNode sequence) {
            sequence.getValue()
                .forEach(child -> collectTags(child, allowed, visited));
        }
    }

    @Override
    protected void write(T config, Path path) throws IOException {
        String content = yaml.dumpAsMap(config);
        // Do not replace a usable file with output that this serializer cannot read.
        // A runtime subtype absent from trusted defaults must use an explicitly supplied Yaml.
        try {
            if (yaml.loadAs(content, configClass) == null) {
                throw new IOException("YAML configuration serializes to an empty document");
            }
        } catch (RuntimeException e) {
            throw new IOException("YAML configuration cannot be read with its configured type policy", e);
        }
        try (var writer = Files.newBufferedWriter(path)) {
            writer.write(content);
        }
    }

    @Override
    protected T read(Path path) throws IOException {
        try (var reader = Files.newBufferedReader(path)) {
            return yaml.loadAs(reader, configClass);
        }
    }
}
