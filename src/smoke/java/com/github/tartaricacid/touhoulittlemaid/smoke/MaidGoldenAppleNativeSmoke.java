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

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.event.maid.ApplyGoldenAppleEvent;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native player completion, including vanilla creative stack restoration after the maid callback. */
@Mod(
    modid = "tlm_golden_apple_native_smoke",
    name = "Native maid golden apple regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidGoldenAppleNativeSmoke {

    private final String mode = System.getProperty("tlm.goldenAppleNative.mode", "all");
    private final DedicatedGoldenAppleNativeChecks checks = new DedicatedGoldenAppleNativeChecks(this.mode);
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "actual dedicated server side");
        int javaMajor = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.goldenAppleNative.expectedJava", 0);
        require(
            javaMajor >= 17 && javaMajor <= 25 && (expectedJava == 0 || javaMajor == expectedJava),
            "actual requested Java runtime");
        Path release = localSource(EntityMaid.class);
        Path eventSource = localSource(ApplyGoldenAppleEvent.class);
        Path controller = localSource(MaidGoldenAppleNativeSmoke.class);
        Path helper = localSource(DedicatedGoldenAppleNativeChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.goldenAppleNative.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.goldenAppleNative.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "production/controller loaded from separate JARs");
            require(eventSource.equals(release), "actual golden apple handler loaded from the production JAR");
            require(helper.equals(controller), "shared golden apple checks loaded from the controller JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "loaded production/controller hashes match frozen inputs");
        }
        JsonObject runtime = new JsonObject();
        runtime.addProperty("mode", mode);
        runtime.addProperty("javaMajor", javaMajor);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("javaHome", System.getProperty("java.home"));
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("eventSource", eventSource.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("helperSource", helper.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("golden-apple-native-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_GOLDEN_APPLE_NATIVE_RUNTIME_PASS javaMajor=" + javaMajor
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
        require("file".equals(location.getProtocol()), "local class source: " + location);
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

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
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
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.checks.run(world);
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println(
                "MAID_GOLDEN_APPLE_NATIVE_FAIL mode=" + this.mode
                    + " completedCases="
                    + this.checks.completedCases()
                    + " "
                    + failure);
            complete("FAIL");
        }
    }

    private void complete(String result) {
        this.done = true;
        this.checks.close();
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write native golden apple result", failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
