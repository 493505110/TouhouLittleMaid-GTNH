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

import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedMealRemainderChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Selectable server-only entry point; packaged controller contains no production implementation. */
@Mod(
    modid = "tlm_meal_remainder_smoke",
    name = "Maid meal remainder and home nutrition regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMealRemainderSmoke {

    private DedicatedMealRemainderChecks checks;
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
        int expectedJava = Integer.getInteger("tlm.mealRemainder.expectedJava", 0);
        require(
            major >= 17 && major <= 25 && (expectedJava == 0 || major == expectedJava),
            "actual requested Java runtime");
        Path release = localSource(EntityMaid.class);
        Path useState = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState"));
        Path homeMeal = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidHomeMeal"));
        Path mealManager = localSource(MaidMealManager.class);
        require(
            useState.equals(release) && homeMeal.equals(release) && mealManager.equals(release),
            "actual use, home and default-rule classes come from the production input");
        Path controller = localSource(MaidMealRemainderSmoke.class);
        Path helper = localSource(DedicatedMealRemainderChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.mealRemainder.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.mealRemainder.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "production/controller loaded from separate JARs");
            require(helper.equals(controller), "regression helper loaded from the same controller JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "loaded JAR hashes match frozen inputs");
        }
        String mode = System.getProperty("tlm.mealRemainder.mode", "all");
        require("remainder".equals(mode) || "home-health".equals(mode) || "all".equals(mode), "known meal mode");
        DedicatedMealRemainderChecks.registerItems();
        JsonObject runtime = new JsonObject();
        runtime.addProperty("javaMajor", major);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("javaHome", System.getProperty("java.home"));
        runtime.addProperty("mode", mode);
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("useStateSource", useState.toString());
        runtime.addProperty("homeMealSource", homeMeal.toString());
        runtime.addProperty("mealManagerSource", mealManager.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("helperSource", helper.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("meal-remainder-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_MEAL_REMAINDER_RUNTIME_PASS javaMajor=" + major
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
        this.checks = new DedicatedMealRemainderChecks();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        try {
            if (++this.ticks < 40) return;
            if (this.ticks >= 1200) throw new AssertionError("meal remainder timeout");
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.checks.run(world, System.getProperty("tlm.mealRemainder.mode", "all"));
            complete("PASS");
        } catch (Throwable failure) {
            System.out.println(
                "MAID_MEAL_REMAINDER_FAIL mode=" + System.getProperty("tlm.mealRemainder.mode", "all")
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
        this.checks.close();
        try {
            Files.write(Paths.get("meal-remainder-result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
