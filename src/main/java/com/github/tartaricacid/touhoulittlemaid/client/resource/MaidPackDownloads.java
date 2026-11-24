package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.CRC32;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// PORT: upstream InfoGetManager. Downloads maid model ZIPs from the upstream HTTPS catalog.
public final class MaidPackDownloads {

    private static final URI SERVICE = URI.create("https://tlmdl.cfpa.team/");
    private static final int MAX_CATALOG_BYTES = 1024 * 1024;
    private static final int MAX_PACK_BYTES = 25 * 1024 * 1024;
    private static final long MAX_UNCOMPRESSED_BYTES = 150L * 1024 * 1024;

    private MaidPackDownloads() {}

    public static List<Entry> catalog(String language) throws IOException {
        byte[] bytes = read(SERVICE.resolve("info.json"), MAX_CATALOG_BYTES);
        List<Entry> entries = new ArrayList<>();
        for (JsonElement value : new JsonParser().parse(new String(bytes, StandardCharsets.UTF_8))
            .getAsJsonArray()) {
            try {
                JsonObject item = value.getAsJsonObject();
                boolean hasMaid = false;
                for (JsonElement type : item.getAsJsonArray("type")) {
                    hasMaid |= "maid".equals(type.getAsString());
                }
                String filename = item.get("file_name")
                    .getAsString();
                String url = item.get("url")
                    .getAsString();
                long size = item.get("file_size")
                    .getAsLong();
                long checksum = item.get("checksum")
                    .getAsLong();
                if (hasMaid && acceptable(filename, url, size, checksum)) {
                    String localizedName = localized(item, "name", language, filename);
                    String description = localized(item, "desc", language, "");
                    entries.add(new Entry(localizedName, description, filename, size, checksum));
                }
            } catch (RuntimeException ignored) {
                // A malformed catalog row should not hide the other packs.
            }
        }
        return List.copyOf(entries);
    }

    private static boolean acceptable(String filename, String url, long size, long checksum) {
        return filename.matches("[\\p{L}\\p{N}_.() +'-]{1,180}\\.zip") && !filename.contains("..")
            && url.equals("/file/" + filename)
            && size > 0
            && size <= MAX_PACK_BYTES
            && checksum >= 0
            && checksum <= 0xFFFFFFFFL;
    }

    private static String localized(JsonObject entry, String field, String language, String fallback) {
        String key = entry.has(field) ? entry.get(field)
            .getAsString() : "";
        JsonObject languages = entry.getAsJsonObject("language");
        if (languages != null) {
            for (String candidate : new String[] { language.toLowerCase(Locale.ROOT), "en_us" }) {
                JsonObject texts = languages.getAsJsonObject(candidate);
                if (texts != null && texts.has(key)) {
                    return texts.get(key)
                        .getAsString();
                }
            }
        }
        return fallback;
    }

    public static Path install(Entry entry, Path folder) throws IOException {
        String url = "/file/" + entry.filename();
        if (!acceptable(entry.filename(), url, entry.size(), entry.checksum())) {
            throw new IOException("Invalid maid model pack metadata");
        }
        Files.createDirectories(folder);
        Path target = folder.resolve(entry.filename());
        if (Files.exists(target)) {
            throw new IOException("A pack with that filename is already installed");
        }
        URI download;
        try {
            download = SERVICE.resolve(new URI(null, null, url, null));
        } catch (URISyntaxException malformed) {
            throw new IOException("Invalid maid model pack URL", malformed);
        }
        byte[] bytes = read(download, (int) entry.size());
        CRC32 checksum = new CRC32();
        checksum.update(bytes);
        if (bytes.length != entry.size() || checksum.getValue() != entry.checksum()) {
            throw new IOException("Maid model pack does not match the catalog checksum");
        }
        Path pending = Files.createTempFile(folder, "maid-pack-", ".tmp");
        try {
            Files.write(pending, bytes);
            validateArchive(pending);
            return Files.move(pending, target);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private static void validateArchive(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            boolean hasModels = false;
            long total = 0;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                long size = entry.getSize();
                if (size < 0 || size > MAX_PACK_BYTES || size > MAX_UNCOMPRESSED_BYTES - total) {
                    throw new IOException("Maid model pack contains oversized entries");
                }
                total += size;
                hasModels |= !entry.isDirectory() && entry.getName()
                    .matches("assets/[^/]+/maid_model\\.json");
            }
            if (!hasModels) {
                throw new IOException("ZIP has no maid model descriptor");
            }
        }
    }

    private static byte[] read(URI uri, int limit) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) uri.toURL()
            .openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(10000);
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("Maid model catalog request failed: HTTP " + connection.getResponseCode());
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(limit + 1);
                if (bytes.length > limit) {
                    throw new IOException("Maid model download exceeds its advertised size");
                }
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }

    public record Entry(String name, String description, String filename, long size, long checksum) {}
}
