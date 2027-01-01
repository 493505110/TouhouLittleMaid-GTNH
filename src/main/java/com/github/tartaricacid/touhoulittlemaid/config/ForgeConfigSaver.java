// SPDX-License-Identifier: MIT
package com.github.tartaricacid.touhoulittlemaid.config;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;

// PORT: Forge 1.7.10 Configuration.save() swallows I/O failures; keep its format and report failed GUI saves.
public final class ForgeConfigSaver {

    private ForgeConfigSaver() {}

    public static void save(Configuration configuration) {
        boolean global = configuration.isChild;
        Configuration root = global ? globalParent() : configuration;
        Path destination = root.getConfigFile()
            .toPath()
            .toAbsolutePath();
        try {
            if (Files.isSymbolicLink(destination)) {
                destination = destination.toRealPath();
            }
            if (Files.exists(destination) && (!Files.isRegularFile(destination) || !Files.isWritable(destination))) {
                throw new IOException("Configuration is not a writable file: " + destination);
            }
            Files.createDirectories(destination.getParent());
            Path temporary = Files.createTempFile(destination.getParent(), "cloth-config-", ".tmp");
            try {
                try (
                    BufferedWriter writer = Files.newBufferedWriter(temporary, Charset.forName(root.defaultEncoding))) {
                    writer.write("# Configuration file" + Configuration.NEW_LINE + Configuration.NEW_LINE);
                    if (root.getDefinedConfigVersion() != null) {
                        writer.write(
                            "~CONFIG_VERSION: " + root.getDefinedConfigVersion()
                                + Configuration.NEW_LINE
                                + Configuration.NEW_LINE);
                    }
                    if (global) {
                        for (Map.Entry<String, Configuration> child : globalChildren(root).entrySet()) {
                            writer.write("START: \"" + child.getKey() + "\"" + Configuration.NEW_LINE);
                            writeCategories(writer, child.getValue());
                            writer.write(
                                "END: \"" + child.getKey() + "\"" + Configuration.NEW_LINE + Configuration.NEW_LINE);
                        }
                    } else {
                        writeCategories(writer, root);
                    }
                }
                try {
                    Files.move(
                        temporary,
                        destination,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to save configuration " + destination, e);
        }
    }

    private static void writeCategories(BufferedWriter writer, Configuration configuration) throws IOException {
        for (String name : new TreeSet<>(configuration.getCategoryNames())) {
            ConfigCategory category = configuration.getCategory(name);
            if (!category.isChild()) {
                category.write(writer, 0);
                writer.newLine();
            }
        }
    }

    private static Configuration globalParent() {
        Configuration parent = (Configuration) fieldValue("PARENT", null);
        if (parent == null) {
            throw new IllegalStateException("Global Forge configuration has no parent");
        }
        return parent;
    }

    private static Map<String, Configuration> globalChildren(Configuration parent) {
        // Forge 1.7.10 exposes category writers, but no accessors for the global.cfg parent or its partitions.
        return new TreeMap<>((Map<String, Configuration>) fieldValue("children", parent));
    }

    private static Object fieldValue(String name, Configuration owner) {
        try {
            Field field = Configuration.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot access Forge global configuration " + name, e);
        }
    }
}
