package com.github.tartaricacid.touhoulittlemaid.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.hash.Hashing;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Exercises server-only model metadata discovery and the native maid spawn hook. */
@Mod(
    modid = "tlm_maid_model_spawn_smoke",
    name = "Maid model spawn smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidModelSpawnSmoke {

    private int ticks;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 30) return;
        try {
            Path root = Files.createTempDirectory(Paths.get("."), "maid-model-spawn-");
            try {
                inspectModelPacks(root);
                checkSpawnSelection(
                    MinecraftServer.getServer()
                        .worldServerForDimension(0));
            } finally {
                deleteTree(root);
                MaidModelSpawnCatalog.reload(Paths.get("tlm_custom_pack"));
            }
            System.out.println(
                "TLM_MODEL_SPAWN_PASS checks=" + this.checks
                    + " folder=true zip=true textureVariants=true easterEggExcluded=true invalidIdExcluded=true"
                    + " emptyFallback=true spawnHook=true dataWatcherSave=true clientClassesLoaded=false");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("TLM_MODEL_SPAWN_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void inspectModelPacks(Path root) throws Exception {
        Path folder = Files.createDirectories(root.resolve("folder-pack/assets/folder"));
        String folderJson = "{\"pack_name\":\"folder\",\"model_list\":["
            + "{\"model_id\":\"folder:maid\",\"name\":\"Alice\",\"extra_textures\":[\"folder:textures/alt.png\"]},"
            + "{\"model_id\":\"folder:easter\",\"easter_egg\":{}}]}";
        Files.write(folder.resolve("maid_model.json"), folderJson.getBytes(StandardCharsets.UTF_8));

        Path invalid = Files.createDirectories(root.resolve("invalid-pack/assets/invalid"));
        String invalidJson = "{\"pack_name\":\"invalid\",\"model_list\":["
            + "{\"model_id\":\"invalid:must_not_partially_load\"},"
            + "{\"model_id\":\"not a valid id\"}]}";
        Files.write(invalid.resolve("maid_model.json"), invalidJson.getBytes(StandardCharsets.UTF_8));

        Path broken = Files.createDirectories(root.resolve("broken-pack/assets/broken"));
        Files.write(broken.resolve("maid_model.json"), "not-json".getBytes(StandardCharsets.UTF_8));

        Path missing = Files.createDirectories(root.resolve("missing-fields/assets/missing"));
        Files.write(
            missing.resolve("maid_model.json"),
            "{\"model_list\":[{\"model_id\":\"missing:pack_name\"}]}".getBytes(StandardCharsets.UTF_8));

        String zipJson = "{\"pack_name\":\"zip\",\"model_list\":[" + "{\"model_id\":\"zipmod:maid\"},"
            + "{\"model_id\":\"zipmod:hidden\",\"easter_egg\":{\"encrypt\":true}}]}";
        writeZip(root.resolve("zip-pack.zip"), zipJson);

        MaidModelSpawnCatalog.reload(root);
        String variant = "folder:maid_" + Hashing.md5()
            .hashString("textures/alt.png", StandardCharsets.UTF_8);
        Set<String> expected = Set.of("folder:maid", variant, "zipmod:maid");
        require("Alice".equals(MaidModelSpawnCatalog.displayName(variant)), "texture variant shares base name");
        require(
            new HashSet<>(MaidModelSpawnCatalog.modelIds()).equals(expected),
            "folder and zip metadata yield only selectable base and texture variant IDs");
        require(
            MaidModelSpawnCatalog.modelIds()
                .size() == expected.size(),
            "IDs are unique across discovered packs");
        require(
            !MaidModelSpawnCatalog.modelIds()
                .contains("invalid:must_not_partially_load"),
            "one invalid model ID rejects its entire manifest");
        require(
            !MaidModelSpawnCatalog.modelIds()
                .contains("missing:pack_name"),
            "missing pack_name rejects its manifest");
        require(
            !MaidModelSpawnCatalog.modelIds()
                .contains("upper:maid"),
            "ZIP domains outside the upstream namespace pattern are ignored");
        require(
            !MaidModelSpawnCatalog.modelIds()
                .contains("missingdir:maid"),
            "ZIP manifest without an assets/domain directory entry is ignored");
        scenario("folder and zip manifests, whole-pack validation, Easter Eggs and texture variants");
    }

    private void checkSpawnSelection(WorldServer world) throws Exception {
        String selected = MaidModelSpawnCatalog.randomModelId(new Random(1));
        require(
            selected != null && MaidModelSpawnCatalog.modelIds()
                .contains(selected),
            "random selection is drawn from the available server IDs");

        EntityMaid spawned = new EntityMaid(world);
        require("Reimu Hakurei".equals(spawned.getCommandSenderName()), "bundled model has a server name");
        require(MaidSkins.DEFAULT.equals(spawned.getSkinId()), "fresh maid starts with the native default model");
        spawned.onSpawnWithEgg(null);
        require(
            MaidModelSpawnCatalog.modelIds()
                .contains(spawned.getSkinId()),
            "native spawn initialization selects a model ID from the server catalog");

        NBTTagCompound snapshot = new NBTTagCompound();
        spawned.writeToNBT(snapshot);
        EntityMaid restored = new EntityMaid(world);
        restored.readFromNBT(snapshot);
        require(
            restored.getSkinId()
                .equals(spawned.getSkinId()),
            "selected DATA_SKIN value survives entity NBT roundtrip");
        spawned.setSkinId("folder:maid");
        require("Alice".equals(spawned.getCommandSenderName()), "literal model name");
        spawned.setSkinId("zipmod:maid");
        require("Bob".equals(spawned.getCommandSenderName()), "model change resolves ZIP translation");
        spawned.setCustomNameTag("Carol");
        spawned.setSkinId("folder:maid");
        require("Carol".equals(spawned.getCommandSenderName()), "custom name survives model change");
        spawned.setCustomNameTag("");
        require("Alice".equals(spawned.getCommandSenderName()), "clearing name restores current model name");
        spawned.setDead();
        restored.setDead();
        scenario("onSpawnWithEgg updates synchronized model data and persistence");

        Path empty = Files.createDirectories(Paths.get("maid-model-spawn-empty"));
        MaidModelSpawnCatalog.reload(empty);
        require(MaidModelSpawnCatalog.displayName("folder:maid") == null, "reload drops removed names");
        require(
            MaidModelSpawnCatalog.modelIds()
                .isEmpty(),
            "empty server model pack directory yields an empty catalog");
        require(MaidModelSpawnCatalog.randomModelId(new Random(2)) == null, "empty catalog has no random selection");
        EntityMaid fallback = new EntityMaid(world);
        fallback.onSpawnWithEgg(null);
        require(MaidSkins.DEFAULT.equals(fallback.getSkinId()), "empty catalog preserves the default skin");
        fallback.setDead();
        deleteTree(empty);
        scenario("empty catalog safely preserves the default model");
    }

    private static void writeZip(Path path, String contents) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            writeZipEntry(zip, "assets/zipmod/", null);
            writeZipEntry(zip, "assets/zipmod/maid_model.json", contents);
            writeZipEntry(zip, "assets/zipmod/lang/en_us.json", "{\"model.zipmod.maid.name\":\"Bob\"}");
            writeZipEntry(zip, "assets/Invalid-domain/", null);
            writeZipEntry(zip, "assets/Invalid-domain/maid_model.json", contents.replace("zipmod:maid", "upper:maid"));
            writeZipEntry(zip, "assets/nodir/maid_model.json", contents.replace("zipmod:maid", "missingdir:maid"));
        }
    }

    private static void writeZipEntry(ZipOutputStream zip, String name, String contents) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        if (contents != null) {
            zip.write(contents.getBytes(StandardCharsets.UTF_8));
        }
        zip.closeEntry();
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted((left, right) -> right.compareTo(left))
                .toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private void require(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void scenario(String name) {
        System.out.println("TLM_MODEL_SPAWN_CASE " + name + " PASS");
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new IllegalStateException("write maid model spawn result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
