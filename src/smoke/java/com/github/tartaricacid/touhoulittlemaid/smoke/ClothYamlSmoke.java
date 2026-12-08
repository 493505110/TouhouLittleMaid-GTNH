// SPDX-License-Identifier: MIT
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.ConfigData;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.annotation.Config;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer.ConfigSerializer;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.serializer.YamlConfigSerializer;
import com.github.tartaricacid.touhoulittlemaid.clothconfig2.autoconfig.util.Utils;

import cpw.mods.fml.common.Loader;

/** Standalone YAML regression using production serializers and the real FML config-directory accessor. */
public final class ClothYamlSmoke {

    public interface Rule {
    }

    public static class Child implements Rule {

        public int value = 7;
    }

    public static class UnknownChild extends Child {

        public int other = 19;
    }

    public static class Untrusted {

        static int constructions;
        public int value;

        public Untrusted() {
            constructions++;
        }
    }

    @Config(name = "yaml-regression")
    public static class Data implements ConfigData {

        public Child typed = new Child();
        public Child nullable;
        public Object dynamic = new Child();
        public Rule byInterface = new Child();
        public List<Object> list = new ArrayList<>(List.of(new Child()));
        public Map<String, Object> map = new LinkedHashMap<>(Map.of("child", new Child()));
    }

    private static YamlConfigSerializer<Data> serializer() {
        return new YamlConfigSerializer<>(Data.class.getAnnotation(Config.class), Data.class);
    }

    public static void main(String[] args) throws Exception {
        Path base = Path.of("_work/cloth-config-smoke")
            .toAbsolutePath()
            .normalize();
        Files.createDirectories(base);
        Path folder = Files.createTempDirectory(base, "run-");
        Field instance = Loader.class.getDeclaredField("instance");
        instance.setAccessible(true);
        Field configDir = Loader.class.getDeclaredField("canonicalConfigDir");
        configDir.setAccessible(true);
        Object oldLoader = instance.get(null);
        // Avoid Loader's full game/bootstrap constructor: this fixture only needs getConfigDir().
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field unsafeSingleton = unsafeClass.getDeclaredField("theUnsafe");
        unsafeSingleton.setAccessible(true);
        Object unsafe = unsafeSingleton.get(null);
        Object isolatedLoader = unsafeClass.getMethod("allocateInstance", Class.class)
            .invoke(unsafe, Loader.class);
        configDir.set(isolatedLoader, folder.toFile());
        try {
            instance.set(null, isolatedLoader);
            require(
                Utils.getConfigFolder()
                    .equals(folder),
                "production Utils uses isolated FML directory");
            verify(folder);
        } finally {
            instance.set(null, oldLoader);
        }
        require(instance.get(null) == oldLoader, "original FML singleton is restored");
        System.out.println("CLOTH_YAML_SMOKE_PASS fixture=" + folder);
    }

    private static void verify(Path folder) throws Exception {
        Path destination = folder.resolve("yaml-regression.yaml");

        var first = serializer();
        Data initial = new Data();
        initial.typed.value = 11;
        initial.nullable = new Child();
        initial.nullable.value = 12;
        ((Child) initial.dynamic).value = 13;
        ((Child) initial.byInterface).value = 14;
        ((Child) initial.list.get(0)).value = 15;
        ((Child) initial.map.get("child")).value = 16;
        first.serialize(initial);
        Data restored = serializer().deserialize();
        require(restored.typed.value == 11 && restored.nullable.value == 12, "declared nested beans round-trip");
        require(restored.dynamic instanceof Child child && child.value == 13, "Object default subtype round-trips");
        require(
            restored.byInterface instanceof Child child && child.value == 14,
            "interface default subtype round-trips");
        require(restored.list.get(0) instanceof Child child && child.value == 15, "collection subtype round-trips");
        require(restored.map.get("child") instanceof Child child && child.value == 16, "map subtype round-trips");

        String saved = Files.readString(destination);
        Files.writeString(destination, "!!" + Data.class.getName() + "\n" + saved);
        require(serializer().deserialize().typed.value == 11, "legacy root tag remains readable");

        Files.writeString(destination, "dynamic: !!" + Untrusted.class.getName() + " {value: 99}\n");
        expectFailure(() -> serializer().deserialize(), "an arbitrary Java class tag is rejected");
        require(Untrusted.constructions == 0, "untrusted constructor was never invoked");
        Files.writeString(destination, "dynamic: !!java.lang.ProcessBuilder [[calc.exe]]\n");
        expectFailure(() -> serializer().deserialize(), "JDK class tag is rejected");

        Files.writeString(destination, saved);
        Data unknown = new Data();
        unknown.dynamic = new UnknownChild();
        expectFailure(() -> first.serialize(unknown), "new unregistered runtime subtype is rejected before commit");
        require(
            Files.readString(destination)
                .equals(saved),
            "existing file is preserved byte for byte");
        require(serializer().deserialize().typed.value == 11, "preserved file is still readable");
        try (var paths = Files.list(folder)) {
            require(
                paths.noneMatch(
                    path -> path.getFileName()
                        .toString()
                        .endsWith(".tmp")),
                "temporary file is cleaned");
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS " + message);
    }

    private static void expectFailure(Checked action, String message) throws Exception {
        try {
            action.run();
        } catch (ConfigSerializer.SerializationException expected) {
            System.out.println("PASS " + message + ": " + expected.getCause());
            return;
        }
        throw new AssertionError(message);
    }

    @FunctionalInterface
    private interface Checked {

        void run() throws Exception;
    }
}
