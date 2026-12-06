package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code entity/info/CommonDefaultPack} — installs the bundled
 * pack for the 1.7.10 folder-based loader, without duplicating its sound files.
 */
final class BundledMaidModelPack {

    static final String NAME = "touhou_little_maid-1.0.0";

    private static final String RESOURCE_ROOT = "assets/" + TouhouLittleMaid.MOD_ID + "/tlm_custom_pack/" + NAME;
    private static final String MARKER = RESOURCE_ROOT + "/pack.mcmeta";

    private BundledMaidModelPack() {}

    static void install(Path packDirectory) {
        URL marker = BundledMaidModelPack.class.getClassLoader()
            .getResource(MARKER);
        if (marker == null) {
            TouhouLittleMaid.LOGGER.warn("Bundled maid model pack is missing from mod resources: {}", MARKER);
            return;
        }

        Path destination = packDirectory.resolve(NAME)
            .toAbsolutePath()
            .normalize();
        try {
            Files.createDirectories(destination);
            if ("file".equals(marker.getProtocol())) {
                copyDirectory(
                    Path.of(marker.toURI())
                        .getParent(),
                    destination);
            } else if (marker.openConnection() instanceof JarURLConnection connection) {
                copyJar(connection, destination);
            } else {
                throw new IOException("Unsupported bundled pack resource URL " + marker);
            }
        } catch (IOException | URISyntaxException e) {
            TouhouLittleMaid.LOGGER.error("Failed to install bundled maid model pack into {}", destination, e);
        }
    }

    private static void copyDirectory(Path sourceRoot, Path destinationRoot) throws IOException {
        try (Stream<Path> files = Files.walk(sourceRoot)) {
            for (Path source : files.filter(Files::isRegularFile)
                .toList()) {
                String relative = sourceRoot.relativize(source)
                    .toString();
                if (include(relative)) {
                    copy(Files.newInputStream(source), relative, destinationRoot);
                }
            }
        }
    }

    private static void copyJar(JarURLConnection connection, Path destinationRoot) throws IOException {
        connection.setUseCaches(false);
        String markerEntry = connection.getEntryName();
        String prefix = markerEntry.substring(0, markerEntry.lastIndexOf('/') + 1);
        try (JarFile jar = connection.getJarFile()) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(prefix)) {
                    continue;
                }
                String relative = name.substring(prefix.length());
                if (include(relative)) {
                    copy(jar.getInputStream(entry), relative, destinationRoot);
                }
            }
        }
    }

    private static boolean include(String relativePath) {
        String normalized = relativePath.replace('\\', '/');
        if (normalized.startsWith("assets/littlemaid_peco/") || normalized.endsWith(".ogg")
            || normalized.endsWith("/maid_sound.json")) {
            return false;
        }
        for (String part : normalized.split("/")) {
            if ("sounds".equals(part)) {
                return false;
            }
        }
        return true;
    }

    private static void copy(InputStream input, String relativePath, Path destinationRoot) throws IOException {
        try (input) {
            Path destination = destinationRoot.resolve(relativePath)
                .normalize();
            if (!destination.startsWith(destinationRoot)) {
                throw new IOException("Invalid bundled pack path " + relativePath);
            }
            Files.createDirectories(destination.getParent());
            Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
