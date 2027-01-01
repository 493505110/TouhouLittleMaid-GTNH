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
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated development adapter for the AUD-127 Potion container fixture. */
@Mod(
    modid = "tlm_potion_container_smoke",
    name = "Potion container interaction completion",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPotionContainerSmoke {

    private int ticks;
    private boolean done;
    private final String mode = System.getProperty("tlm.potionContainer.mode", "all");

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "dedicated server side");
        int actualJava = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.potionContainer.expectedJava", 0);
        require(
            actualJava >= 17 && actualJava <= 25 && (expectedJava == 0 || actualJava == expectedJava),
            "Java runtime");
        Path release = localSource(EntityMaid.class);
        Path interaction = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInteraction"));
        Path handler = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.event.maid.ApplyPotionEffectEvent"));
        Path api = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent"));
        boolean negative = Boolean.getBoolean("tlm.potionContainer.expectNegativeBaseline");
        require(!negative || !"all".equals(this.mode), "negative baseline selects one independent defect mode");
        Path bridge = optionalSource(
            "com.github.tartaricacid.touhoulittlemaid.util.MaidPotionContainerBridge",
            negative);
        Path scope = optionalSource(
            "com.github.tartaricacid.touhoulittlemaid.util.MaidPotionContainerBridge$Scope",
            negative);
        Path mixin = optionalResourceSource(
            "com/github/tartaricacid/touhoulittlemaid/mixin/MaidPotionContainerMixin.class",
            negative);
        require(
            (bridge == null) == (scope == null) && (bridge == null) == (mixin == null),
            "bridge classes all present or absent");
        Path controller = localSource(getClass());
        Path checks = localSource(DedicatedPotionContainerChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.potionContainer.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.potionContainer.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "separate production/controller JARs");
            require(
                release.equals(interaction) && release.equals(handler)
                    && release.equals(api)
                    && (bridge == null || release.equals(bridge) && release.equals(scope) && release.equals(mixin)),
                "actual potion container interaction classes in production JAR");
            require(controller.equals(checks), "actual helper in controller JAR");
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
        runtime.addProperty("interactionSource", interaction.toString());
        runtime.addProperty("handlerSource", handler.toString());
        runtime.addProperty("apiSource", api.toString());
        runtime.addProperty("bridgePresent", bridge != null);
        runtime.addProperty("bridgeSource", bridge == null ? "ABSENT" : bridge.toString());
        runtime.addProperty("scopeSource", scope == null ? "ABSENT" : scope.toString());
        runtime.addProperty("mixinSource", mixin == null ? "ABSENT" : mixin.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("checksSource", checks.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("potion-container-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_POTION_CONTAINER_RUNTIME_PASS mode=" + this.mode
                + " javaMajor="
                + actualJava
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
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
        DedicatedPotionContainerChecks checks = new DedicatedPotionContainerChecks();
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
                "MAID_POTION_CONTAINER_FAIL mode=" + this.mode
                    + " completedCases="
                    + checks.completedCases()
                    + " "
                    + failure);
        } finally {
            checks.close();
            try {
                Files.write(Paths.get("potion-container-result.txt"), result.getBytes(StandardCharsets.UTF_8));
            } catch (Exception failure) {
                throw new RuntimeException(failure);
            } finally {
                MinecraftServer.getServer()
                    .initiateShutdown();
            }
        }
    }

    private static Path optionalSource(String className, boolean allowMissing) throws Exception {
        try {
            return localSource(Class.forName(className));
        } catch (ClassNotFoundException absent) {
            if (!allowMissing) throw absent;
            return null;
        }
    }

    private static Path optionalResourceSource(String resourceName, boolean allowMissing) throws Exception {
        // Loading a configured mixin with Class.forName is forbidden by MixinTransformer.
        URL resource = MaidPotionContainerSmoke.class.getClassLoader()
            .getResource(resourceName);
        if (resource == null) {
            require(allowMissing, "required production mixin resource: " + resourceName);
            return null;
        }
        require("jar".equals(resource.getProtocol()), "mixin resource has a packaged JAR source");
        JarURLConnection connection = (JarURLConnection) resource.openConnection();
        connection.setUseCaches(false);
        URL location = connection.getJarFileURL();
        require("file".equals(location.getProtocol()), "local mixin resource source");
        return Paths.get(location.toURI())
            .toRealPath();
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
