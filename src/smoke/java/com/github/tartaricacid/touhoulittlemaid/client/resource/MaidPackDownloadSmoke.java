package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Entry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Installation;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.PackType;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidPackDownloads.Status;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** MIT. Exercises production catalog parsing, disk identification and verified archive publication. */
public final class MaidPackDownloadSmoke {

    private static int checks;

    private MaidPackDownloadSmoke() {}

    public static void main(String[] args) throws Exception {
        Path reportRoot = Path.of(args[0])
            .toAbsolutePath()
            .normalize();
        Files.createDirectories(reportRoot);
        Path root = Files.createTempDirectory(reportRoot, "run-");
        System.out.println("Maid pack download smoke: directory=" + root);
        try {
            catalog();
            identifyAndDelete(root.resolve("identify"));
            installTypes(root.resolve("types"));
            updateRenamed(root.resolve("update"));
            conflicts(root.resolve("conflict"));
            failedUpdates(root.resolve("failures"));
            Files.writeString(root.resolve("result.txt"), "PASS\n", StandardCharsets.UTF_8);
            Files.writeString(reportRoot.resolve("result.txt"), "PASS\n", StandardCharsets.UTF_8);
            System.out.println("MAID_PACK_DOWNLOAD_PASS checks=" + checks);
        } catch (Throwable failure) {
            Files.writeString(root.resolve("result.txt"), "FAIL: " + failure + "\n", StandardCharsets.UTF_8);
            Files.writeString(reportRoot.resolve("result.txt"), "FAIL: " + failure + "\n", StandardCharsets.UTF_8);
            throw failure;
        }
    }

    private static void catalog() throws Exception {
        JsonArray rows = new JsonArray();
        JsonObject chair = catalogRow("chair.zip", List.of("chair"));
        JsonObject languages = new JsonObject();
        JsonObject english = new JsonObject();
        english.addProperty("pack.name", "Chair English");
        english.addProperty("pack.desc", "Chair description");
        JsonObject chinese = new JsonObject();
        chinese.addProperty("pack.name", "坐垫中文");
        languages.add("en_us", english);
        languages.add("zh_cn", chinese);
        chair.add("language", languages);
        chair.addProperty("keyword", "seat music");
        JsonArray versions = new JsonArray();
        versions.add(new JsonPrimitive(123456789L));
        versions.add(new JsonPrimitive("not-a-checksum"));
        versions.add(new JsonPrimitive(-1));
        versions.add(new JsonPrimitive(0x100000000L));
        versions.add(new JsonObject());
        versions.add(new JsonPrimitive(987654321L));
        chair.add("old_version", versions);
        rows.add(chair);
        rows.add(catalogRow("sound.zip", List.of("sound")));
        rows.add(catalogRow("mixed.zip", List.of("maid", "chair", "sound")));
        rows.add(catalogRow("unknown.zip", List.of("unknown")));
        rows.add(catalogRow("../escape.zip", List.of("maid")));
        rows.add(new JsonObject());
        rows.add(new JsonPrimitive("malformed row"));

        List<Entry> entries = MaidPackDownloads.parseCatalog(rows.toString(), "ZH_CN");
        require(entries.size() == 3, "known types accepted; malformed/unknown rows isolated");
        Entry localized = entries.get(0);
        require(
            localized.name()
                .equals("坐垫中文"),
            "locale matched case-insensitively");
        require(
            localized.description()
                .equals("Chair description"),
            "missing localized field falls back to English");
        require(
            localized.keyword()
                .equals("seat music"),
            "catalog keyword retained for searching");
        require(
            localized.oldChecksums()
                .equals(List.of(123456789L, 987654321L)),
            "valid old CRCs survive malformed members");
        require(
            localized.types()
                .equals(List.of(PackType.CHAIR)),
            "chair-only classification");
        require(
            entries.get(1)
                .types()
                .equals(List.of(PackType.SOUND)),
            "sound-only classification");
        require(
            Set.copyOf(
                entries.get(2)
                    .types())
                .equals(Set.of(PackType.MAID, PackType.CHAIR, PackType.SOUND)),
            "mixed pack retains all classifications");
        List<Entry> fallback = MaidPackDownloads.parseCatalog(rows.toString(), "de_DE");
        require(
            fallback.get(0)
                .name()
                .equals("Chair English"),
            "unknown locale falls back to English");
        require(
            fallback.get(1)
                .name()
                .equals("sound.zip"),
            "untranslated name falls back to filename");
        System.out.println("MAID_PACK_CATALOG_TYPES_LOCALE_PASS");
    }

    private static JsonObject catalogRow(String filename, List<String> types) {
        JsonObject row = new JsonObject();
        row.addProperty("file_name", filename);
        row.addProperty("url", "/file/" + filename);
        row.addProperty("file_size", 123);
        row.addProperty("checksum", 42);
        row.addProperty("name", "pack.name");
        row.addProperty("desc", "pack.desc");
        JsonArray values = new JsonArray();
        for (String type : types) values.add(new JsonPrimitive(type));
        row.add("type", values);
        return row;
    }

    private static void identifyAndDelete(Path folder) throws Exception {
        Files.createDirectories(folder);
        byte[] latest = archive("latest", PackType.MAID);
        byte[] old = archive("old", PackType.MAID);
        byte[] unrelated = archive("unrelated", PackType.CHAIR);
        Entry entry = entry("catalog.zip", latest, List.of(PackType.MAID), old);
        require(state(entry, folder).status() == Status.ABSENT, "missing archive is absent");
        Path first = write(folder, "renamed-old.zip", old);
        Path second = write(folder, "copy-of-old.zip", old);
        write(folder, "unrelated.zip", unrelated);
        Path nested = write(folder.resolve("nested"), "catalog.zip", latest);
        Installation outdated = state(entry, folder);
        require(outdated.status() == Status.OUTDATED, "renamed legacy CRC recognized");
        require(
            Set.copyOf(outdated.archives())
                .equals(Set.of(first, second)),
            "all legacy copies associated; nested archive excluded");
        Path current = write(folder, "renamed-current.zip", latest);
        Installation installed = state(entry, folder);
        require(installed.status() == Status.CURRENT, "current CRC takes priority over legacy copies");
        require(
            installed.archives()
                .size() == 3 && installed.archives()
                    .contains(current),
            "current and legacy copies tracked together");
        require(MaidPackDownloads.delete(entry, folder), "identified pack deleted");
        require(
            !Files.exists(first) && !Files.exists(second) && !Files.exists(current),
            "all identified copies removed");
        require(
            Arrays.equals(Files.readAllBytes(folder.resolve("unrelated.zip")), unrelated),
            "unrelated ZIP retained");
        require(Arrays.equals(Files.readAllBytes(nested), latest), "nested pack retained");
        require(!MaidPackDownloads.delete(entry, folder), "repeated delete has no target");
        require(state(entry, folder).status() == Status.ABSENT, "status reflects deletion");
        System.out.println("MAID_PACK_CRC_RENAME_DELETE_PASS");
    }

    private static void installTypes(Path root) throws Exception {
        for (List<PackType> types : List.of(
            List.of(PackType.CHAIR),
            List.of(PackType.SOUND),
            List.of(PackType.MAID, PackType.CHAIR, PackType.SOUND))) {
            Path folder = root.resolve("case-" + types.size() + "-" + types.get(0));
            byte[] bytes = archive("installed-" + types, types.toArray(PackType[]::new));
            Entry entry = entry("catalog.zip", bytes, types);
            Path result = MaidPackDownloads.store(entry, folder, bytes, false);
            require(
                result.toAbsolutePath()
                    .normalize()
                    .equals(
                        folder.toAbsolutePath()
                            .normalize()
                            .resolve("catalog.zip")),
                "new pack published at catalog name");
            require(Arrays.equals(Files.readAllBytes(result), bytes), "published bytes match catalog");
            require(state(entry, folder).status() == Status.CURRENT, "new pack recognized as installed");
            expectIo(
                () -> MaidPackDownloads.store(entry, folder, bytes, false),
                "new install refuses existing archive");
            require(Arrays.equals(Files.readAllBytes(result), bytes), "refused reinstall retains existing archive");
            noTemporaryFiles(folder);
        }
        System.out.println("MAID_PACK_CHAIR_SOUND_MIXED_INSTALL_PASS");
    }

    private static void updateRenamed(Path folder) throws Exception {
        byte[] oldA = archive("old-a", PackType.SOUND);
        byte[] oldB = archive("old-b", PackType.SOUND);
        byte[] latest = archive("new-sound", PackType.SOUND);
        Entry entry = entry("sound-v2.zip", latest, List.of(PackType.SOUND), oldA, oldB);
        Path first = write(folder, "sound-v1.zip", oldA);
        Path duplicate = write(folder, "sound-v1-copy.zip", oldA);
        Path second = write(folder, "another-old-name.zip", oldB);
        byte[] untouched = archive("other-pack", PackType.MAID);
        write(folder, "unrelated.zip", untouched);
        Path result = MaidPackDownloads.store(entry, folder, latest, true);
        require(Arrays.equals(Files.readAllBytes(result), latest), "verified latest archive published");
        require(
            !Files.exists(first) && !Files.exists(duplicate) && !Files.exists(second),
            "all renamed legacy copies removed after update");
        require(
            Arrays.equals(Files.readAllBytes(folder.resolve("unrelated.zip")), untouched),
            "update retains unrelated ZIP");
        require(
            state(entry, folder).status() == Status.CURRENT && state(entry, folder).archives()
                .size() == 1,
            "updated pack has unified current state");
        noTemporaryFiles(folder);
        Path sameNameFolder = folder.resolve("same-name");
        write(sameNameFolder, entry.filename(), oldA);
        Path replaced = MaidPackDownloads.store(entry, sameNameFolder, latest, true);
        require(
            Arrays.equals(Files.readAllBytes(replaced), latest),
            "same-name legacy update retains newly published target during cleanup");
        require(state(entry, sameNameFolder).status() == Status.CURRENT, "same-name replacement becomes current");
        noTemporaryFiles(sameNameFolder);
        System.out.println("MAID_PACK_RENAMED_UPDATE_PASS");
    }

    private static void conflicts(Path folder) throws Exception {
        byte[] old = archive("known-old", PackType.MAID);
        byte[] latest = archive("latest", PackType.MAID);
        byte[] unknown = archive("unknown-same-name", PackType.MAID);
        Entry entry = entry("catalog.zip", latest, List.of(PackType.MAID), old);
        Path known = write(folder, "known-old.zip", old);
        Path conflict = write(folder, "catalog.zip", unknown);
        require(state(entry, folder).status() == Status.CONFLICT, "unknown same-name file is a conflict");
        expectIo(() -> MaidPackDownloads.store(entry, folder, latest, true), "update refuses unknown same-name file");
        expectIo(() -> MaidPackDownloads.store(entry, folder, latest, false), "install refuses unknown same-name file");
        expectIo(() -> MaidPackDownloads.delete(entry, folder), "delete refuses conflicted target");
        require(Arrays.equals(Files.readAllBytes(known), old), "conflict leaves recognized old archive intact");
        require(Arrays.equals(Files.readAllBytes(conflict), unknown), "conflict leaves unknown archive intact");
        noTemporaryFiles(folder);
        Path directoryConflict = folder.resolve("directory");
        Files.createDirectories(directoryConflict.resolve("catalog.zip"));
        require(
            state(entry, directoryConflict).status() == Status.CONFLICT,
            "directory with archive name is a conflict");
        expectIo(
            () -> MaidPackDownloads.store(entry, directoryConflict, latest, true),
            "update refuses directory target");
        require(Files.isDirectory(directoryConflict.resolve("catalog.zip")), "directory target retained");
        System.out.println("MAID_PACK_UNKNOWN_FILE_CONFLICT_PASS");
    }

    private static void failedUpdates(Path root) throws Exception {
        byte[] old = archive("preserved-old", PackType.MAID);
        byte[] latest = archive("valid-latest", PackType.MAID);
        Entry goodEntry = entry("catalog.zip", latest, List.of(PackType.MAID), old);
        byte[] changed = latest.clone();
        changed[changed.length / 2] ^= 1;
        preservedFailure(root.resolve("checksum"), goodEntry, changed, old, "checksum mismatch");
        byte[] incomplete = Arrays.copyOf(latest, latest.length - 1);
        preservedFailure(root.resolve("length"), goodEntry, incomplete, old, "size mismatch");
        byte[] notZip = "not a ZIP archive".getBytes(StandardCharsets.UTF_8);
        preservedFailure(
            root.resolve("zip"),
            entry("catalog.zip", notZip, List.of(PackType.MAID), old),
            notZip,
            old,
            "invalid ZIP");
        byte[] damagedEntry = storedArchiveWithCorruptEntry();
        preservedFailure(
            root.resolve("entry-data"),
            entry("catalog.zip", damagedEntry, List.of(PackType.MAID), old),
            damagedEntry,
            old,
            "corrupt ZIP entry with matching whole-file CRC");
        byte[] onlyMaid = archive("no-chair-or-sound", PackType.MAID);
        preservedFailure(
            root.resolve("descriptor"),
            entry("catalog.zip", onlyMaid, List.of(PackType.MAID, PackType.CHAIR, PackType.SOUND), old),
            onlyMaid,
            old,
            "missing declared descriptors");
        System.out.println("MAID_PACK_FAILED_UPDATE_PRESERVES_OLD_PASS");
    }

    private static void preservedFailure(Path folder, Entry entry, byte[] downloaded, byte[] old, String name)
        throws Exception {
        Path original = write(folder, "legacy-renamed.zip", old);
        expectIo(() -> MaidPackDownloads.store(entry, folder, downloaded, true), name + " rejected");
        require(Arrays.equals(Files.readAllBytes(original), old), name + " preserves old archive bytes");
        require(!Files.exists(folder.resolve(entry.filename())), name + " publishes no new archive");
        require(state(entry, folder).status() == Status.OUTDATED, name + " preserves update availability");
        noTemporaryFiles(folder);
    }

    private static Entry entry(String filename, byte[] bytes, List<PackType> types, byte[]... old) {
        List<Long> oldChecksums = Arrays.stream(old)
            .map(MaidPackDownloadSmoke::checksum)
            .toList();
        return new Entry(filename, "", filename, bytes.length, checksum(bytes), "", types, oldChecksums, "");
    }

    private static Installation state(Entry entry, Path folder) throws IOException {
        return MaidPackDownloads.inspect(List.of(entry), folder)
            .get(entry);
    }

    private static byte[] archive(String marker, PackType... types) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (PackType type : types) {
                String descriptor = switch (type) {
                    case MAID -> "maid_model.json";
                    case CHAIR -> "maid_chair.json";
                    case SOUND -> "maid_sound.json";
                };
                ZipEntry entry = new ZipEntry("assets/fixture/" + descriptor);
                entry.setTime(0);
                zip.putNextEntry(entry);
                zip.write(("{\"fixture\":\"" + marker + "\"}").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static long checksum(byte[] bytes) {
        CRC32 checksum = new CRC32();
        checksum.update(bytes);
        return checksum.getValue();
    }

    private static byte[] storedArchiveWithCorruptEntry() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] content = "{\"fixture\":\"corrupt-data-marker\"}".getBytes(StandardCharsets.UTF_8);
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            ZipEntry descriptor = new ZipEntry("assets/fixture/maid_model.json");
            descriptor.setMethod(ZipEntry.STORED);
            descriptor.setSize(content.length);
            descriptor.setCrc(checksum(content));
            zip.putNextEntry(descriptor);
            zip.write(content);
            zip.closeEntry();
        }
        byte[] damaged = bytes.toByteArray();
        // Stored entries carry their bytes verbatim, after the local header and name/extra fields.
        int nameLength = Byte.toUnsignedInt(damaged[26]) | Byte.toUnsignedInt(damaged[27]) << 8;
        int extraLength = Byte.toUnsignedInt(damaged[28]) | Byte.toUnsignedInt(damaged[29]) << 8;
        damaged[30 + nameLength + extraLength + 3] ^= 1;
        return damaged;
    }

    private static Path write(Path folder, String filename, byte[] bytes) throws IOException {
        Files.createDirectories(folder);
        return Files.write(folder.resolve(filename), bytes)
            .toAbsolutePath()
            .normalize();
    }

    private static void noTemporaryFiles(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            require(
                files.noneMatch(
                    path -> path.getFileName()
                        .toString()
                        .endsWith(".tmp")),
                "pending archive cleaned after operation");
        }
    }

    private static void expectIo(IoOperation operation, String label) throws Exception {
        try {
            operation.run();
        } catch (IOException expected) {
            checks++;
            return;
        }
        throw new AssertionError(label);
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }

    @FunctionalInterface
    private interface IoOperation {

        void run() throws Exception;
    }
}
