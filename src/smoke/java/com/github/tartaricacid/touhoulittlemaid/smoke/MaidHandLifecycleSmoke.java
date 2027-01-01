package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.HexFormat;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidHandLifecycleChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Selectable server-only entry point; packaged controller contains no production implementation. */
@Mod(
    modid = "tlm_hand_lifecycle_smoke",
    name = "Maid hand lifecycle regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidHandLifecycleSmoke {

    private MaidHandLifecycleChecks checks;
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "actual dedicated server side");
        int major = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.handLifecycle.expectedJava", 0);
        require(
            major >= 17 && major <= 25 && (expectedJava == 0 || major == expectedJava),
            "actual requested Java runtime");
        Path release = localSource(EntityMaid.class);
        Path useState = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState"));
        Path homeMeal = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidHomeMeal"));
        Path itemUse = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidItemUse"));
        Path deathInventory = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidDeathInventory"));
        Path tombstone = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone"));
        require(
            useState.equals(release) && homeMeal.equals(release)
                && itemUse.equals(release)
                && deathInventory.equals(release)
                && tombstone.equals(release),
            "actual use, borrowing, death and tombstone classes come from the production input");
        // The old-production negative baseline has no hidden-memory class. Absence must not hide its actual defect.
        Path hiddenMemory = null;
        try {
            hiddenMemory = localSource(
                Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidHandItemMemory"));
            require(hiddenMemory.equals(release), "hidden-memory implementation comes from the production input");
        } catch (ClassNotFoundException absentBeforeFix) {
            // The packaged runner requires this source for positive acceptance, but permits old negative inputs.
        }
        Path controller = localSource(MaidHandLifecycleSmoke.class);
        Path helper = localSource(MaidHandLifecycleChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.handLifecycle.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.handLifecycle.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "production/controller loaded from separate JARs");
            require(helper.equals(controller), "regression helper loaded from the same controller JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "loaded JAR hashes match frozen inputs");
        }
        String mode = System.getProperty("tlm.handLifecycle.mode", "all");
        require(
            java.util.List
                .of(
                    "normal",
                    "cancel",
                    "nbt",
                    "death",
                    "rejected",
                    "all",
                    "aud111-direct",
                    "aud111-borrow",
                    "aud111-home",
                    "rejected-indexed",
                    "rejected-read",
                    "rejected-read-legacy",
                    "rejected-read-death",
                    "aud113-long-heal",
                    "aud114-equal-stack",
                    "aud115-noai")
                .contains(mode),
            "known supported hand-lifecycle mode");
        MaidHandLifecycleChecks.registerItems();
        JsonObject runtime = new JsonObject();
        runtime.addProperty("javaMajor", major);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("javaHome", System.getProperty("java.home"));
        runtime.addProperty("mode", mode);
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("useStateSource", useState.toString());
        runtime.addProperty("homeMealSource", homeMeal.toString());
        runtime.addProperty("itemUseSource", itemUse.toString());
        runtime.addProperty("deathInventorySource", deathInventory.toString());
        runtime.addProperty("tombstoneSource", tombstone.toString());
        runtime.addProperty("hiddenMemoryPresent", hiddenMemory != null);
        runtime.addProperty("hiddenMemorySource", hiddenMemory == null ? "" : hiddenMemory.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("helperSource", helper.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("hand-lifecycle-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_HAND_LIFECYCLE_RUNTIME_PASS javaMajor=" + major
                + " mode="
                + mode
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
    }

    private static Path localSource(Class<?> type) throws Exception {
        require(
            type.getProtectionDomain()
                .getCodeSource() != null,
            "inspectable class CodeSource: " + type.getName());
        URL location = type.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        if ("jar".equals(location.getProtocol())) {
            JarURLConnection connection = (JarURLConnection) location.openConnection();
            connection.setUseCaches(false);
            location = connection.getJarFileURL();
        }
        require("file".equals(location.getProtocol()), "class source is local: " + location);
        return Paths.get(location.toURI())
            .toRealPath();
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream stream = Files.newInputStream(path)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = stream.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return HexFormat.of()
            .withUpperCase()
            .formatHex(digest.digest());
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        this.checks = new MaidHandLifecycleChecks();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        try {
            if (++this.ticks < 40) return;
            if (this.ticks >= 1200) throw new AssertionError("hand lifecycle timeout");
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.checks.run(world, System.getProperty("tlm.handLifecycle.mode", "all"));
            complete("PASS");
        } catch (Throwable failure) {
            System.out.println(
                "MAID_HAND_LIFECYCLE_FAIL mode=" + System.getProperty("tlm.handLifecycle.mode", "all")
                    + " completedCases="
                    + this.checks.getCompletedCases()
                    + " "
                    + failure);
            failure.printStackTrace();
            complete("FAIL");
        }
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("hand-lifecycle-result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
