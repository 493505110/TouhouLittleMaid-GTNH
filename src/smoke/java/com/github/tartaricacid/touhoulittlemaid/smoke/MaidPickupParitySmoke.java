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

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.sensor.MaidPickupEntitiesSensor;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Thin adapter for shared AUD123/AUD124/AUD128 pickup parity checks. */
@Mod(
    modid = "tlm_pickup_parity_smoke",
    name = "Pickup parity",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPickupParitySmoke {

    private final String mode = System.getProperty("tlm.pickupParity.mode", "all");
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "dedicated server side");
        int actualJava = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.pickupParity.expectedJava", 0);
        require(
            actualJava >= 17 && actualJava <= 25 && (expectedJava == 0 || actualJava == expectedJava),
            "Java runtime");
        Path release = localSource(EntityMaid.class);
        Path controller = localSource(getClass());
        Path helper = localSource(DedicatedPickupParityChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.pickupParity.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.pickupParity.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "separate production/controller JARs");
            require(helper.equals(controller), "shared pickup helper in controller JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "frozen SHA inputs");
        }
        JsonObject runtime = new JsonObject();
        runtime.addProperty("javaMajor", actualJava);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("mode", this.mode);
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("checksSource", helper.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        runtime.addProperty("sensorSource", localSource(MaidPickupEntitiesSensor.class).toString());
        runtime.addProperty("powerSource", localSource(EntityPowerPoint.class).toString());
        require(
            expectedRelease.isEmpty() || runtime.get("sensorSource")
                .getAsString()
                .equals(release.toString()),
            "production sensor source");
        require(
            expectedRelease.isEmpty() || runtime.get("powerSource")
                .getAsString()
                .equals(release.toString()),
            "production power source");
        Files.write(
            Paths.get("pickup-parity-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_PICKUP_PARITY_RUNTIME_PASS mode=" + this.mode
                + " javaMajor="
                + actualJava
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
        DedicatedPickupParityChecks.register();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        this.done = true;
        DedicatedPickupParityChecks checks = new DedicatedPickupParityChecks();
        String result = "FAIL";
        try {
            checks.run(
                MinecraftServer.getServer()
                    .worldServerForDimension(0),
                this.mode);
            result = "PASS";
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println(
                "MAID_PICKUP_PARITY_FAIL mode=" + this.mode
                    + " completedCases="
                    + checks.completedCases()
                    + " "
                    + failure);
        } finally {
            checks.close();
            try {
                Files.write(Paths.get("pickup-parity-result.txt"), result.getBytes(StandardCharsets.UTF_8));
            } catch (Exception failure) {
                throw new RuntimeException(failure);
            } finally {
                MinecraftServer.getServer()
                    .initiateShutdown();
            }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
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
}
