// SPDX-License-Identifier: MIT
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import cpw.mods.fml.relauncher.FMLInjectionData;

/** Headless regression against the production saver and Forge configuration format. */
public final class ForgeConfigSaverSmoke {

    private static final String SAVER = "com.github.tartaricacid.touhoulittlemaid.config.ForgeConfigSaver";
    private static final String VERSION = "audit-v1-版本";
    private static Field parentField;
    private static Field childrenField;

    public static void main(String[] args) throws Exception {
        Path fixtureBase = Path.of("_work/cloth-config-smoke")
            .toAbsolutePath()
            .normalize();
        Files.createDirectories(fixtureBase);
        Path fixture = Files.createTempDirectory(fixtureBase, "run-");
        Field homeField = FMLInjectionData.class.getDeclaredField("minecraftHome");
        homeField.setAccessible(true);
        parentField = Configuration.class.getDeclaredField("PARENT");
        parentField.setAccessible(true);
        childrenField = Configuration.class.getDeclaredField("children");
        childrenField.setAccessible(true);
        Object oldHome = homeField.get(null);
        Object oldParent = parentField.get(null);
        try {
            homeField.set(null, fixture.toFile());
            parentField.set(null, null);
            standalone(fixture, "UTF-8");
            standalone(fixture, "UTF-16LE");
            global(fixture);
            symlink(fixture);
            System.out.println("FORGE_CONFIG_SAVER_PASS fixture=" + fixture);
        } finally {
            parentField.set(null, oldParent);
            homeField.set(null, oldHome);
        }
    }

    private static void symlink(Path fixture) throws Exception {
        Path target = fixture.resolve("symlink-real.cfg");
        Path link = fixture.resolve("symlink-config.cfg");
        Files.writeString(target, "");
        try {
            Files.createSymbolicLink(link, target.getFileName());
        } catch (IOException | UnsupportedOperationException | SecurityException unavailable) {
            System.out.println("FORGE_CONFIG_SYMLINK_SKIP " + unavailable);
            return;
        }
        Configuration config = new Configuration(link.toFile(), VERSION);
        populate(config, "symlink");
        config.save();
        byte[] expected = Files.readAllBytes(target);
        save(config);
        require(Files.isSymbolicLink(link), "unchanged save preserved symbolic link");
        require(
            Files.readSymbolicLink(link)
                .equals(target.getFileName()),
            "relative symbolic link target preserved");
        require(Arrays.equals(expected, Files.readAllBytes(target)), "symlink exact Forge byte parity");
        config.getCategory("general")
            .get("aCount")
            .set(66);
        save(config);
        require(Files.isSymbolicLink(link), "edited save preserved symbolic link");
        require(
            readStandalone(target, config.defaultEncoding).getCategory("general")
                .get("aCount")
                .getInt() == 66,
            "symlink save updated actual target");
        failMidSerializationThenRetry(config, target, "symlink actual target");
        require(Files.isSymbolicLink(link), "failure and retry preserved symbolic link");
        System.out.println("FORGE_CONFIG_SYMLINK_PASS");
    }

    private static void standalone(Path fixture, String encoding) throws Exception {
        Path file = fixture.resolve("standalone-" + encoding + ".cfg");
        Configuration config = new Configuration(file.toFile(), VERSION);
        populate(config, "first");
        config.defaultEncoding = encoding;
        config.save();
        byte[] expected = Files.readAllBytes(file);
        save(config);
        require(Arrays.equals(expected, Files.readAllBytes(file)), "standalone exact Forge byte parity " + encoding);
        config.getCategory("general")
            .get("aCount")
            .set(42);
        save(config);
        require(
            readStandalone(file, encoding).getCategory("general")
                .get("aCount")
                .getInt() == 42,
            "standalone saved changed value " + encoding);
        failMidSerializationThenRetry(config, file, "standalone " + encoding);
        if (Files.getFileStore(file)
            .supportsFileAttributeView("dos")) {
            byte[] previous = Files.readAllBytes(file);
            config.getCategory("general")
                .get("aCount")
                .set(57);
            Files.setAttribute(file, "dos:readonly", true);
            try {
                expectIoFailure(config, "read-only destination");
                require(Arrays.equals(previous, Files.readAllBytes(file)), "read-only save preserved old bytes");
            } finally {
                Files.setAttribute(file, "dos:readonly", false);
            }
            save(config);
            require(
                readStandalone(file, encoding).getCategory("general")
                    .get("aCount")
                    .getInt() == 57,
                "read-only save retried " + encoding);
        }
        System.out.println("FORGE_CONFIG_STANDALONE_PASS encoding=" + encoding);
    }

    private static void global(Path fixture) throws Exception {
        Path globalPath = fixture.resolve("global.cfg");
        Configuration root = new Configuration(globalPath.toFile(), VERSION);
        parentField.set(null, root);
        try {
            Path childAPath = fixture.resolve("first-child.cfg");
            Path childBPath = fixture.resolve("second-child.cfg");
            Configuration childA = new Configuration(childAPath.toFile());
            Configuration childB = new Configuration(childBPath.toFile());
            populate(childA, "first");
            populate(childB, "second");
            require(childA.isChild && childB.isChild, "global children registered");
            root.save();
            byte[] expected = Files.readAllBytes(globalPath);
            save(childA);
            require(Arrays.equals(expected, Files.readAllBytes(globalPath)), "global exact Forge byte parity");
            require(
                !Files.exists(childAPath) && !Files.exists(childBPath),
                "global save did not create child cfg files");

            childA.getCategory("general")
                .get("aCount")
                .set(123);
            save(childA);
            byte[] saved = Files.readAllBytes(globalPath);
            String text = new String(saved, Charset.forName(root.defaultEncoding));
            require(
                text.startsWith("# Configuration file" + Configuration.NEW_LINE + Configuration.NEW_LINE),
                "global Forge header preserved");
            require(text.contains("~CONFIG_VERSION: " + VERSION), "global root version preserved");
            require(
                text.indexOf("START: \"/first-child.cfg\"") < text.indexOf("START: \"/second-child.cfg\""),
                "global START sections in sorted key order");
            require(
                text.contains("END: \"/first-child.cfg\"") && text.contains("END: \"/second-child.cfg\""),
                "global END sections preserved");
            require(text.contains("分类注释 first") && text.contains("分类注释 second"), "both category comments preserved");
            require(text.contains("属性注释 first") && text.contains("属性注释 second"), "both property comments preserved");
            require(text.indexOf("B:zFlag=") < text.indexOf("I:aCount="), "explicit property order preserved");
            require(text.contains("nested {") && text.contains("S:marker=second"), "nested category persisted");

            parentField.set(null, null);
            Configuration reloaded = new Configuration(globalPath.toFile(), VERSION);
            Map<?, ?> parsedChildren = (Map<?, ?>) childrenField.get(reloaded);
            require(parsedChildren.size() == 2, "global parsed exactly two children");
            Configuration parsedA = (Configuration) parsedChildren.get("/first-child.cfg");
            Configuration parsedB = (Configuration) parsedChildren.get("/second-child.cfg");
            require(parsedA != null && parsedB != null, "global parsed expected section keys");
            require(
                parsedA.getCategory("general")
                    .get("aCount")
                    .getInt() == 123,
                "selected child edit persisted");
            require(
                parsedB.getCategory("general")
                    .get("aCount")
                    .getInt() == 7,
                "other child numeric value preserved");
            require(
                Arrays.equals(
                    parsedB.getCategory("general")
                        .get("mNames")
                        .getStringList(),
                    new String[] { "second", "中文", "minecraft:cake" }),
                "other child list preserved");
            require(
                parsedB.getCategory("general.nested")
                    .get("marker")
                    .getString()
                    .equals("second"),
                "other child nested value preserved");
            require(
                reloaded.getLoadedConfigVersion()
                    .equals(VERSION),
                "global version parsed");
            parentField.set(null, root);

            failMidSerializationThenRetry(childA, globalPath, "global selected child");
            require(!Files.exists(childAPath) && !Files.exists(childBPath), "retry still targeted global file");
            System.out.println("FORGE_CONFIG_GLOBAL_PASS");
        } finally {
            parentField.set(null, null);
        }
    }

    private static void populate(Configuration config, String marker) {
        ConfigCategory category = config.getCategory("general");
        category.setComment("分类注释 " + marker + "\nsecond category line");
        config.get("general", "zFlag", true, "属性注释 " + marker);
        config.get("general", "aCount", 7, "number", 0, 999);
        config.get("general", "mNames", new String[] { marker, "中文", "minecraft:cake" }, "list");
        config.get("general", "ratio", 0.25D, "double", 0, 1);
        config.get("general", "text value", "中文-" + marker, "quoted property");
        category.setPropertyOrder(new ArrayList<>(List.of("zFlag", "aCount", "mNames", "ratio", "text value")));
        config.getCategory("general.nested")
            .setComment("nested " + marker);
        config.get("general.nested", "marker", marker);
        config.get("category with space", "value", marker);
    }

    private static void failMidSerializationThenRetry(Configuration config, Path target, String label)
        throws Exception {
        byte[] previous = Files.readAllBytes(target);
        ConfigCategory category = config.getCategory("general");
        category.put("zzInjectedFailure", new Property("zzInjectedFailure", "draft", Property.Type.STRING) {

            @Override
            public String getString() {
                throw new UncheckedIOException(new IOException("injected serialization failure"));
            }
        });
        config.getCategory("general")
            .get("aCount")
            .set(88);
        expectIoFailure(config, label + " write failure");
        require(
            Arrays.equals(previous, Files.readAllBytes(target)),
            label + " old bytes unchanged after partial serialization");
        category.remove("zzInjectedFailure");
        save(config);
        require(!Arrays.equals(previous, Files.readAllBytes(target)), label + " retry persisted draft");
    }

    private static Configuration readStandalone(Path file, String encoding) throws Exception {
        Configuration config = new Configuration();
        Field configFile = Configuration.class.getDeclaredField("file");
        configFile.setAccessible(true);
        configFile.set(config, file.toFile());
        config.defaultEncoding = encoding;
        config.load();
        return config;
    }

    private static void save(Configuration config) throws Exception {
        try {
            Class.forName(SAVER)
                .getMethod("save", Configuration.class)
                .invoke(null, config);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception exception) throw exception;
            if (e.getCause() instanceof Error error) throw error;
            throw e;
        }
    }

    private static void expectIoFailure(Configuration config, String label) throws Exception {
        try {
            save(config);
            throw new AssertionError(label + " unexpectedly succeeded");
        } catch (UncheckedIOException expected) {
            System.out.println("FORGE_CONFIG_EXPECTED_FAILURE " + label + " cause=" + expected.getCause());
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
