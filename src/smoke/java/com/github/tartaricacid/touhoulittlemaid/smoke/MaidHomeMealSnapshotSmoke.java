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

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated development adapter for the AUD-119 HOME start snapshot fixture. */
@Mod(
    modid = "tlm_home_meal_snapshot_smoke",
    name = "HOME meal start snapshots",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidHomeMealSnapshotSmoke {

    private int ticks;
    private boolean done;
    private final String mode = System.getProperty("tlm.homeMealSnapshot.mode", "all");

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "dedicated server side");
        int actualJava = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.homeMealSnapshot.expectedJava", 0);
        require(
            actualJava >= 17 && actualJava <= 25 && (expectedJava == 0 || actualJava == expectedJava),
            "Java runtime");
        Path release = localSource(EntityMaid.class);
        Path useState = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState"));
        Path manager = localSource(MaidMealManager.class);
        Path api = localSource(IMaidMeal.class);
        Path seat = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit"));
        Path bauble = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid.util.MaidBaubleHelper"));
        Path cooldown = localSource(
            Class.forName("com.github.tartaricacid.touhoulittlemaid.entity.favorability.FavorabilityCooldowns"));
        Path controller = localSource(getClass());
        Path checks = localSource(DedicatedHomeMealSnapshotChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.homeMealSnapshot.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.homeMealSnapshot.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "separate production/controller JARs");
            require(
                release.equals(useState) && release.equals(manager)
                    && release.equals(api)
                    && release.equals(seat)
                    && release.equals(bauble)
                    && release.equals(cooldown),
                "actual HOME classes in production JAR");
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
        runtime.addProperty("useStateSource", useState.toString());
        runtime.addProperty("managerSource", manager.toString());
        runtime.addProperty("apiSource", api.toString());
        runtime.addProperty("seatSource", seat.toString());
        runtime.addProperty("baubleSource", bauble.toString());
        runtime.addProperty("cooldownSource", cooldown.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("checksSource", checks.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("home-meal-snapshot-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_HOME_MEAL_SNAPSHOT_RUNTIME_PASS mode=" + this.mode
                + " javaMajor="
                + actualJava
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
        DedicatedHomeMealSnapshotChecks.register();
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
        DedicatedHomeMealSnapshotChecks checks = new DedicatedHomeMealSnapshotChecks();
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
                "MAID_HOME_MEAL_SNAPSHOT_FAIL mode=" + this.mode
                    + " completedCases="
                    + checks.completedCases()
                    + " "
                    + failure);
        } finally {
            checks.close();
            try {
                Files.write(Paths.get("home-meal-snapshot-result.txt"), result.getBytes(StandardCharsets.UTF_8));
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
