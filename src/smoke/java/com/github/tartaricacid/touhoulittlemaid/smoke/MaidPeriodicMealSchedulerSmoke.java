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
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedPeriodicMealSchedulerChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Thin natural scheduler adapter with actual Java, production and shared-helper source verification. */
@Mod(
    modid = "tlm_periodic_scheduler_smoke",
    name = "Maid periodic meal natural scheduler regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPeriodicMealSchedulerSmoke {

    private final DedicatedPeriodicMealSchedulerChecks checks = new DedicatedPeriodicMealSchedulerChecks();
    private final String mode = System.getProperty("tlm.periodicScheduler.mode", "all");
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        reportRuntime();
        DedicatedPeriodicMealSchedulerChecks.registerItemsAndRules();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (loaded, world) -> {
                for (ForgeChunkManager.Ticket ticket : loaded) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (checks.step(world, this, mode)) complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_PERIODIC_MEAL_SCHEDULER_FAIL " + checks.failureDetails() + " " + failure);
            complete("FAIL");
        }
    }

    private void complete(String result) {
        done = true;
        try {
            checks.close();
            Files.write(Paths.get("periodic-scheduler-result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private void reportRuntime() throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "actual dedicated server side");
        int actualJava = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.periodicScheduler.expectedJava", 0);
        require(
            actualJava >= 17 && actualJava <= 25 && (expectedJava == 0 || actualJava == expectedJava),
            "selected Java runtime");
        Path release = localSource(EntityMaid.class);
        Path brain = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain"));
        Path heal = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHealSelf"));
        Path use = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState"));
        Path meal = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager"));
        Path controller = localSource(getClass());
        Path helper = localSource(DedicatedPeriodicMealSchedulerChecks.class);
        require(helper.equals(controller), "shared helper loaded with standalone controller");
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.periodicScheduler.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.periodicScheduler.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "separate production and controller JARs");
            require(
                release.equals(brain) && release.equals(heal) && release.equals(use) && release.equals(meal),
                "actual production class sources");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "frozen production and controller SHA inputs");
        }
        JsonObject runtime = new JsonObject();
        runtime.addProperty("javaMajor", actualJava);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("mode", mode);
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("brainSource", brain.toString());
        runtime.addProperty("healSource", heal.toString());
        runtime.addProperty("useSource", use.toString());
        runtime.addProperty("mealSource", meal.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("helperSource", helper.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("periodic-scheduler-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_PERIODIC_MEAL_SCHEDULER_RUNTIME_PASS mode=" + mode
                + " javaMajor="
                + actualJava
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
    }

    private static Path localSource(Class<?> type) throws Exception {
        require(
            type.getProtectionDomain()
                .getCodeSource() != null,
            "inspectable CodeSource: " + type.getName());
        URL location = type.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        if ("jar".equals(location.getProtocol())) {
            JarURLConnection connection = (JarURLConnection) location.openConnection();
            connection.setUseCaches(false);
            location = connection.getJarFileURL();
        }
        require("file".equals(location.getProtocol()), "local CodeSource");
        return Paths.get(location.toURI())
            .toRealPath();
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream stream = Files.newInputStream(path)) {
            byte[] buffer = new byte[65536];
            int length;
            while ((length = stream.read(buffer)) != -1) digest.update(buffer, 0, length);
        }
        return HexFormat.of()
            .withUpperCase()
            .formatHex(digest.digest());
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
