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

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native player completion and completed-state extension events; no direct maid callback invocation. */
@Mod(
    modid = "tlm_native_completion_smoke",
    name = "Maid native taming and backpack completion smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidNativeCompletionSmoke {

    private final String mode = System.getProperty("tlm.nativeCompletion.mode", "all");
    private final DedicatedNativeCompletionChecks checks = new DedicatedNativeCompletionChecks(mode);
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        checks.registerItems();
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "dedicated server side");
        int actualJava = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.nativeCompletion.expectedJava", 0);
        require(
            actualJava >= 17 && actualJava <= 25 && (expectedJava == 0 || actualJava == expectedJava),
            "Java runtime");
        Path release = localSource(EntityMaid.class);
        Path taming = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInteraction"));
        Path backpack = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidBackpackInteraction"));
        Path controller = localSource(getClass());
        Path nativeChecks = localSource(DedicatedNativeCompletionChecks.class);
        require(nativeChecks.equals(controller), "native checks loaded with standalone controller");
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.nativeCompletion.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.nativeCompletion.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "separate production/controller JARs");
            require(release.equals(taming) && release.equals(backpack), "actual interaction classes in production JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "frozen SHA inputs");
        }
        JsonObject runtime = new JsonObject();
        runtime.addProperty("javaMajor", actualJava);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("mode", mode);
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("tamingSource", taming.toString());
        runtime.addProperty("backpackSource", backpack.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("nativeChecksSource", nativeChecks.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("native-completion-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_NATIVE_COMPLETION_RUNTIME_PASS mode=" + mode
                + " javaMajor="
                + actualJava
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        checks.registerBackpack();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        done = true;
        try {
            checks.run(
                MinecraftServer.getServer()
                    .worldServerForDimension(0));
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_NATIVE_COMPLETION_FAIL " + checks.failureDetails() + " " + failure);
            complete("FAIL");
        } finally {
            checks.close();
        }
    }

    private void complete(String result) {
        try {
            Files.write(Paths.get("native-completion-result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write native completion result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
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
