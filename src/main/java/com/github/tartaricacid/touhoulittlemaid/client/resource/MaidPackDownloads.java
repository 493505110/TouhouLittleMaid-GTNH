package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// PORT: upstream client/download/InfoGetManager and client/gui/entity/ModelDownloadGui.
// Uses the 1.7.10 pack folder and checks archives before replacing recognized old versions.
public final class MaidPackDownloads {

    private static final URI SERVICE = URI.create("https://tlmdl.cfpa.team/");
    private static final int MAX_CATALOG_BYTES = 1024 * 1024;
    private static final int MAX_PACK_BYTES = 25 * 1024 * 1024;
    private static final long MAX_UNCOMPRESSED_BYTES = 150L * 1024 * 1024;

    private MaidPackDownloads() {}

    public static List<Entry> catalog(String language) throws IOException {
        return parseCatalog(
            new String(read(SERVICE.resolve("info.json"), MAX_CATALOG_BYTES), StandardCharsets.UTF_8),
            language);
    }

    static List<Entry> parseCatalog(String json, String language) throws IOException {
        List<Entry> entries = new ArrayList<>();
        try {
            for (JsonElement value : new JsonParser().parse(json)
                .getAsJsonArray()) {
                try {
                    JsonObject item = value.getAsJsonObject();
                    List<PackType> types = new ArrayList<>();
                    for (JsonElement type : item.getAsJsonArray("type")) {
                        for (PackType known : PackType.values()) {
                            if (known.name()
                                .toLowerCase(Locale.ROOT)
                                .equals(type.getAsString()) && !types.contains(known)) {
                                types.add(known);
                            }
                        }
                    }
                    String filename = item.get("file_name")
                        .getAsString();
                    String url = item.get("url")
                        .getAsString();
                    long size = integer(item.get("file_size"));
                    long checksum = integer(item.get("checksum"));
                    if (!types.isEmpty() && acceptable(filename, url, size, checksum)) {
                        List<Long> oldChecksums = new ArrayList<>();
                        if (item.has("old_version") && item.get("old_version")
                            .isJsonArray()) {
                            for (JsonElement old : item.getAsJsonArray("old_version")) {
                                try {
                                    long previous = integer(old);
                                    if (validChecksum(previous) && previous != checksum
                                        && !oldChecksums.contains(previous)) {
                                        oldChecksums.add(previous);
                                    }
                                } catch (RuntimeException ignored) {
                                    // One bad historical checksum does not invalidate this pack.
                                }
                            }
                        }
                        entries.add(
                            new Entry(
                                localized(item, "name", language, filename),
                                localized(item, "desc", language, ""),
                                filename,
                                size,
                                checksum,
                                string(item, "website"),
                                types,
                                oldChecksums,
                                string(item, "keyword")));
                    }
                } catch (RuntimeException ignored) {
                    // A malformed catalog row should not hide the other packs.
                }
            }
        } catch (RuntimeException malformed) {
            throw new IOException("Invalid resource pack catalog", malformed);
        }
        return List.copyOf(entries);
    }

    private static String string(JsonObject item, String key) {
        return item.has(key) && item.get(key)
            .isJsonPrimitive() ? item.get(key)
                .getAsString() : "";
    }

    private static long integer(JsonElement value) {
        return new BigDecimal(value.getAsString()).longValueExact();
    }

    private static boolean acceptable(String filename, String url, long size, long checksum) {
        return filename.matches("[\\p{L}\\p{N}_.() +'-]{1,180}\\.zip") && !filename.contains("..")
            && url.equals("/file/" + filename)
            && size > 0
            && size <= MAX_PACK_BYTES
            && validChecksum(checksum);
    }

    private static boolean validChecksum(long checksum) {
        return checksum >= 0 && checksum <= 0xFFFFFFFFL;
    }

    private static void validateMetadata(Entry entry) throws IOException {
        if (!acceptable(entry.filename(), "/file/" + entry.filename(), entry.size(), entry.checksum()) || entry.types()
            .isEmpty()
            || entry.oldChecksums()
                .stream()
                .anyMatch(value -> !validChecksum(value))) {
            throw new IOException("Invalid resource pack metadata");
        }
    }

    private static String localized(JsonObject entry, String field, String language, String fallback) {
        String key = string(entry, field);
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

    /** Hash each top-level ZIP once. Call on a worker thread, then cache the result in the GUI. */
    public static Map<Entry, Installation> inspect(List<Entry> entries, Path folder) throws IOException {
        Path root = folder.toAbsolutePath()
            .normalize();
        Map<Path, Fingerprint> files = new LinkedHashMap<>();
        if (Files.isDirectory(root)) {
            try (var children = Files.list(root)) {
                for (Path child : children.sorted()
                    .toList()) {
                    if (child.getFileName()
                        .toString()
                        .toLowerCase(Locale.ROOT)
                        .endsWith(".zip") && Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS)) {
                        try {
                            if (Files.size(child) <= MAX_PACK_BYTES) {
                                files.put(child, fingerprint(child));
                            }
                        } catch (IOException ignored) {
                            // An unreadable or concurrently changed archive is never an actionable match.
                            // If it occupies the target filename it is reported as a conflict below.
                        }
                    }
                }
            }
        }
        Map<Entry, Installation> result = new LinkedHashMap<>();
        for (Entry entry : entries) {
            validateMetadata(entry);
            List<Path> archives = new ArrayList<>();
            boolean current = false;
            for (var file : files.entrySet()) {
                boolean latest = file.getValue()
                    .matches(entry);
                if (latest || entry.oldChecksums()
                    .contains(
                        file.getValue()
                            .checksum())) {
                    archives.add(file.getKey());
                    current |= latest;
                }
            }
            Path target = root.resolve(entry.filename());
            boolean conflict = Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !archives.contains(target);
            Status status = conflict ? Status.CONFLICT
                : current ? Status.CURRENT : archives.isEmpty() ? Status.ABSENT : Status.OUTDATED;
            result.put(entry, new Installation(status, archives));
        }
        return Map.copyOf(result);
    }

    private static Installation inspect(Entry entry, Path folder) throws IOException {
        return inspect(List.of(entry), folder).get(entry);
    }

    private static Fingerprint fingerprint(Path file) throws IOException {
        CRC32 checksum = new CRC32();
        long size = 0;
        try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                size += count;
                if (size > MAX_PACK_BYTES) {
                    throw new IOException("Local resource pack exceeds the size limit");
                }
                checksum.update(buffer, 0, count);
            }
        }
        return new Fingerprint(size, checksum.getValue());
    }

    public static Path install(Entry entry, Path folder) throws IOException {
        return transfer(entry, folder, false);
    }

    /** Publish the validated current version before removing recognized old archives. */
    public static Path update(Entry entry, Path folder) throws IOException {
        return transfer(entry, folder, true);
    }

    public static URI downloadUri(Entry entry) {
        try {
            return SERVICE.resolve(new URI(null, null, "/file/" + entry.filename(), null));
        } catch (URISyntaxException malformed) {
            throw new IllegalArgumentException("Invalid resource pack filename", malformed);
        }
    }

    /** Return the catalog website when it is an absolute HTTP(S) URL. */
    public static URI websiteUri(Entry entry) {
        String website = entry.website()
            .trim();
        if (!website.isEmpty()) {
            try {
                URI uri = new URI(website);
                String scheme = uri.getScheme();
                if (uri.isAbsolute() && uri.getHost() != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                    return uri;
                }
            } catch (URISyntaxException ignored) {
                // Fall back to the validated catalog download URL.
            }
        }
        return downloadUri(entry);
    }

    public static boolean isInstalled(Entry entry, Path folder) {
        try {
            return inspect(entry, folder).status() == Status.CURRENT;
        } catch (IOException failure) {
            return false;
        }
    }

    /** Remove only archives recognized by the catalog's current or historical CRCs. */
    public static boolean delete(Entry entry, Path folder) throws IOException {
        Installation installation = inspect(entry, folder);
        if (installation.status() == Status.CONFLICT) {
            throw new IOException("An unrelated file occupies the resource pack filename");
        }
        boolean deleted = false;
        for (Path archive : installation.archives()) {
            deleteRecognized(entry, archive);
            deleted = true;
        }
        return deleted;
    }

    private static void deleteRecognized(Entry entry, Path file) throws IOException {
        Fingerprint actual = fingerprint(file);
        if (!actual.matches(entry) && !entry.oldChecksums()
            .contains(actual.checksum())) {
            throw new IOException("Resource pack changed while it was being managed");
        }
        Files.delete(file);
    }

    private static void checkTransfer(Installation installation, boolean replace) throws IOException {
        if (installation.status() == Status.CONFLICT) {
            throw new IOException("An unrelated file occupies the resource pack filename");
        }
        if (replace ? installation.status() != Status.OUTDATED : installation.status() != Status.ABSENT) {
            throw new IOException(
                replace ? "No recognized outdated resource pack to update" : "Resource pack is already installed");
        }
    }

    private static Path transfer(Entry entry, Path folder, boolean replace) throws IOException {
        validateMetadata(entry);
        checkTransfer(inspect(entry, folder), replace);
        return store(entry, folder, read(downloadUri(entry), (int) entry.size()), replace);
    }

    // Shared by the HTTPS transfer and offline archive regression fixtures.
    static Path store(Entry entry, Path folder, byte[] bytes, boolean replace) throws IOException {
        validateMetadata(entry);
        CRC32 checksum = new CRC32();
        checksum.update(bytes);
        if (bytes.length != entry.size() || checksum.getValue() != entry.checksum()) {
            throw new IOException("Resource pack does not match the catalog checksum");
        }
        Path root = folder.toAbsolutePath()
            .normalize();
        Files.createDirectories(root);
        Path target = root.resolve(entry.filename());
        Path pending = Files.createTempFile(root, "maid-pack-", ".tmp");
        try {
            Files.write(pending, bytes);
            validateArchive(pending, entry.types());
            Installation installation = inspect(entry, root);
            checkTransfer(installation, replace);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                // Recheck the actual target rather than trusting a previous GUI snapshot.
                Fingerprint actual = fingerprint(target);
                if (!entry.oldChecksums()
                    .contains(actual.checksum())) {
                    throw new IOException("Resource pack changed before replacement");
                }
                Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(pending, target);
            }
            for (Path archive : installation.archives()) {
                if (!archive.equals(target)) {
                    deleteRecognized(entry, archive);
                }
            }
            return target;
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private static void validateArchive(Path file, List<PackType> types) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            EnumSet<PackType> found = EnumSet.noneOf(PackType.class);
            long total = 0;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                long size = entry.getSize();
                if (size < 0 || size > MAX_PACK_BYTES || size > MAX_UNCOMPRESSED_BYTES - total) {
                    throw new IOException("Resource pack contains oversized entries");
                }
                total += size;
                if (!entry.isDirectory()) {
                    // Opening the central directory alone does not verify the entry data.
                    CRC32 checksum = new CRC32();
                    long actualSize = 0;
                    try (InputStream input = zip.getInputStream(entry)) {
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = input.read(buffer)) >= 0) {
                            actualSize += count;
                            if (actualSize > size) {
                                throw new IOException("Resource pack entry exceeds its advertised size");
                            }
                            checksum.update(buffer, 0, count);
                        }
                    }
                    if (actualSize != size || checksum.getValue() != entry.getCrc()) {
                        throw new IOException("Resource pack contains corrupt entry data");
                    }
                    for (PackType type : types) {
                        if (entry.getName()
                            .matches("assets/[a-z0-9_.-]+/" + type.descriptor + "\\.json")) {
                            found.add(type);
                        }
                    }
                }
            }
            if (!found.containsAll(types)) {
                throw new IOException("ZIP is missing a descriptor for its advertised resource pack types");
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
                throw new IOException("Resource pack request failed: HTTP " + connection.getResponseCode());
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(limit + 1);
                if (bytes.length > limit) {
                    throw new IOException("Resource pack download exceeds its advertised size");
                }
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }

    public enum PackType {

        MAID("maid_model"),
        CHAIR("maid_chair"),
        SOUND("maid_sound");

        private final String descriptor;

        PackType(String descriptor) {
            this.descriptor = descriptor;
        }
    }

    public enum Status {
        ABSENT,
        CURRENT,
        OUTDATED,
        CONFLICT
    }

    public record Installation(Status status, List<Path> archives) {

        public Installation {
            archives = List.copyOf(archives);
        }
    }

    private record Fingerprint(long size, long checksum) {

        boolean matches(Entry entry) {
            return this.size == entry.size() && this.checksum == entry.checksum();
        }
    }

    public record Entry(String name, String description, String filename, long size, long checksum, String website,
        List<PackType> types, List<Long> oldChecksums, String keyword) {

        public Entry {
            types = List.copyOf(types);
            oldChecksums = List.copyOf(oldChecksums);
        }
    }
}
