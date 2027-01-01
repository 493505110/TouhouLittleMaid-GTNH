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

import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedMealFollowupChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.gson.JsonObject;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Thin packaged adapter for the shared AUD121/122 production checks. */
@Mod(
    modid = "tlm_meal_followup_smoke",
    name = "Meal followup",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMealFollowupSmoke {

    private final String mode = System.getProperty("tlm.mealFollowup.mode", "all");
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
        int expectedJava = Integer.getInteger("tlm.mealFollowup.expectedJava", 0);
        require(
            actualJava >= 17 && actualJava <= 25 && (expectedJava == 0 || actualJava == expectedJava),
            "Java runtime");
        Path release = localSource(EntityMaid.class);
        Path controller = localSource(getClass());
        Path helper = localSource(DedicatedMealFollowupChecks.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.mealFollowup.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.mealFollowup.expectedControllerSha256", "");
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
        String[][] classes = { { "useStateSource", "entity.passive.MaidUseItemState" },
            { "managerSource", "entity.task.meal.MaidMealManager" }, { "apiSource", "api.task.meal.IMaidMeal" },
            { "breathSource", "entity.ai.EntityAIMaidBreath" },
            { "foodEffectsSource", "entity.task.meal.MaidFoodEffects" }, { "homeMealSource", "entity.ai.MaidHomeMeal" },
            { "inventorySource", "entity.passive.MaidInventory" }, { "seatSource", "entity.item.EntitySit" } };
        for (String[] type : classes) {
            Path source = localSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + type[1]));
            runtime.addProperty(type[0], source.toString());
            if (!expectedRelease.isEmpty() || !expectedController.isEmpty())
                require(source.equals(release), "production source " + type[1]);
        }
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "separate production/controller JARs");
            require(helper.equals(controller), "shared helper in controller JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "frozen SHA inputs");
        }
        Files.write(
            Paths.get("meal-followup-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_MEAL_FOLLOWUP_RUNTIME_PASS mode=" + this.mode
                + " javaMajor="
                + actualJava
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
        DedicatedMealFollowupChecks.register();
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
        DedicatedMealFollowupChecks checks = new DedicatedMealFollowupChecks();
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
                "MAID_MEAL_FOLLOWUP_FAIL mode=" + this.mode
                    + " completedCases="
                    + checks.completedCases()
                    + " "
                    + failure);
        } finally {
            checks.close();
            try {
                Files.write(Paths.get("meal-followup-result.txt"), result.getBytes(StandardCharsets.UTF_8));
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
