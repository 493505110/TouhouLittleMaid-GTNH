package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedMealEquipChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedMealFollowupChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedMealRemainderChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.DedicatedPeriodicMealSchedulerChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidHandLifecycleChecks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;
import com.github.tartaricacid.touhoulittlemaid.world.backups.MaidBackupsManager;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. One dedicated JVM sequences addon, backup and actual altar; second JVM reads Anvil. */
@Mod(
    modid = "tlm_dedicated_acceptance",
    name = "Dedicated acceptance controller",
    version = "1",
    dependencies = "required-after:touhou_little_maid;required-after:tlm_independent_backpack_addon;required-after:TwilightForest")
public final class DedicatedAcceptanceSmoke {

    private final DedicatedNativeCompletionChecks nativeCompletion = new DedicatedNativeCompletionChecks("all");
    private boolean nativeCompletionChecked;
    private boolean potionContainerChecked;
    private DedicatedBackpackChecks backpack;
    private DedicatedBackupChecks backup;
    private final DedicatedEntityChecks entity = new DedicatedEntityChecks();
    private final DedicatedBehaviorChecks behavior = new DedicatedBehaviorChecks();
    private final DedicatedBedPistonChecks bedPiston = new DedicatedBedPistonChecks(false);
    private final DedicatedStoredMaidMotionChecks storedMotion = new DedicatedStoredMaidMotionChecks("all");
    private final DedicatedXpBottlingNativeChecks xpBottling = new DedicatedXpBottlingNativeChecks();
    private boolean xpBottlingChecked;
    private final DedicatedGoldenAppleNativeChecks goldenApple = new DedicatedGoldenAppleNativeChecks("all");
    private final DedicatedFairyLookChecks fairyLook = new DedicatedFairyLookChecks();
    private final DedicatedTrumpetParityChecks trumpet = new DedicatedTrumpetParityChecks();
    private boolean goldenAppleChecked;
    private boolean jizoNativeChecked;
    private boolean fairyLookChecked;
    private boolean trumpetChecked;
    private boolean behaviorChecked;
    private final DedicatedPeriodicMealSchedulerChecks periodicScheduler = new DedicatedPeriodicMealSchedulerChecks();
    private boolean periodicSchedulerChecked;
    private int stage;
    private int ticks;
    private boolean done;
    private int backupIntervalBeforePause;
    private boolean backupCapturePaused;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        MaidMealRuleBoundaryChecks.register();
        verifyMealRuleBoundarySources();
        int major = Runtime.version()
            .feature();
        DedicatedHomeMealSnapshotChecks.register();
        verifyHomeMealSnapshotSources();
        int expected = Integer.getInteger("tlm.dedicated.expectedJava", 0);
        MaidHandLifecycleChecks.registerItems();
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "actual dedicated physical side");
        require(
            major >= 17 && major <= 25 && major == expected,
            "actual selected Java runtime=" + major + ", expected=" + expected);
        require("write".equals(phase()) || "read".equals(phase()), "explicit dedicated write/read phase");
        DedicatedMealRemainderChecks.registerItems();
        DedicatedMealDispatchChecks.register();
        verifyMealDispatchSources();
        verifyOwnerFeedPrioritySources();
        verifyPotionContainerSources();
        DedicatedMealFollowupChecks.register();
        verifyMealFollowupSources();
        DedicatedPickupParityChecks.register();
        verifyPickupParitySources();
        verifyPickupApiSources();
        verifyGoheiMainhandSources();
        verifyPickupBatchSources();
        DedicatedServantBellParityChecks.verifySources();
        DedicatedTrumpetParityChecks.verifySources();
        verifyJizoNativeSources();
        DedicatedFairyLookChecks.verifySources();
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(getClass());
        DedicatedPeriodicMealSchedulerChecks.registerItemsAndRules();
        require(
            localJarSource(DedicatedPeriodicMealSchedulerChecks.class).equals(controller),
            "natural scheduler helper in formal controller JAR");
        for (String className : new String[] { "com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain",
            "com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHealSelf",
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState",
            "com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager" }) {
            require(
                localJarSource(Class.forName(className)).equals(production),
                "natural scheduler production source " + className);
        }
        System.out
            .println("DEDICATED_PERIODIC_SCHEDULER_SOURCE_PASS helper=" + controller + " production=" + production);
        require(
            Files.isRegularFile(production) && !production.equals(controller),
            "production maid loaded from separate release JAR");
        require(
            localJarSource(DedicatedMealEquipChecks.class).equals(controller),
            "meal equipment helper in formal controller JAR");
        for (String className : new String[] {
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState",
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory",
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidHandItemMemory" }) {
            require(
                localJarSource(Class.forName(className)).equals(production),
                "meal equipment production source " + className);
        }
        System.out.println("DEDICATED_MEAL_EQUIP_SOURCE_PASS helper=" + controller + " production=" + production);
        verifyIndependentAddon();
        DedicatedMealEquipChecks.registerItems();
        this.nativeCompletion.registerItems();
        this.nativeCompletion.registerBackpack();
        System.out.println(
            "DEDICATED_ACCEPTANCE_RUNTIME_PASS java=" + System.getProperty("java.version")
                + " side="
                + FMLCommonHandler.instance()
                    .getSide()
                + " release="
                + production);
        require(
            localJarSource(MaidHandLifecycleChecks.class).equals(controller),
            "hand lifecycle helper in formal controller JAR");
        for (String className : new String[] {
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState",
            "com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidItemUse",
            "com.github.tartaricacid.touhoulittlemaid.entity.ai.MaidHomeMeal",
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidDeathInventory",
            "com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone",
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidHandItemMemory" }) {
            require(
                localJarSource(Class.forName(className)).equals(production),
                "hand lifecycle production source " + className);
        }
        System.out.println("DEDICATED_HAND_LIFECYCLE_SOURCE_PASS helper=" + controller + " production=" + production);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this.entity);
        MinecraftForge.EVENT_BUS.register(this.behavior);
        this.backup = new DedicatedBackupChecks(this);
        this.backup.init(event);
        if ("write".equals(phase())) {
            MinecraftForge.EVENT_BUS.register(this.bedPiston);
            this.backpack = new DedicatedBackpackChecks();
            this.backpack.init(event);
        } else {
            this.backup.start();
            this.stage = 1;
        }
    }

    private static void verifyMealRuleBoundarySources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!controller.equals(production), "meal rule boundary production/controller separation");
        require(
            localJarSource(MaidMealRuleBoundaryChecks.class).equals(controller),
            "meal rule boundary helper in formal controller JAR");
        for (String className : new String[] {
            "com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidUseItemState",
            "com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager",
            "com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal" }) {
            require(
                localJarSource(Class.forName(className)).equals(production),
                "meal rule boundary production source " + className);
        }
        System.out.println(
            "DEDICATED_MEAL_RULE_BOUNDARY_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealRuleBoundarySha256(controller)
                + " productionSha256="
                + mealRuleBoundarySha256(production));
    }

    private static String mealRuleBoundarySha256(Path path) throws Exception {
        return java.util.HexFormat.of()
            .withUpperCase()
            .formatHex(
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(path)));
    }

    private static void verifyJizoNativeSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!controller.equals(production), "Jizo native production/controller separation");
        require(
            localJarSource(DedicatedJizoNativeChecks.class).equals(controller),
            "Jizo native helper in formal controller JAR");
        for (String name : new String[] { "api.event.InteractMaidEvent", "entity.passive.MaidInteraction",
            "event.maid.UseSubstituteJizoEvent", "item.ItemSubstituteJizo", "item.ModItems" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "Jizo native production source " + name);
        }
        System.out.println(
            "DEDICATED_JIZO_NATIVE_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealRuleBoundarySha256(controller)
                + " productionSha256="
                + mealRuleBoundarySha256(production));
    }

    private static void verifyMealDispatchSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!controller.equals(production), "meal dispatch production/controller separation");
        require(
            localJarSource(DedicatedMealDispatchChecks.class).equals(controller),
            "meal dispatch helper in formal controller JAR");
        for (String name : new String[] { "entity.passive.MaidUseItemState", "entity.task.meal.MaidMealManager",
            "api.task.meal.IMaidMeal", "util.MaidBaubleHelper", "api.bauble.BaubleManager", "entity.item.EntitySit" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "meal dispatch production source " + name);
        }
        System.out.println(
            "DEDICATED_MEAL_DISPATCH_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    private static void verifyMealFollowupSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!controller.equals(production), "meal followup production/controller separation");
        require(
            localJarSource(DedicatedMealFollowupChecks.class).equals(controller),
            "meal followup helper in formal controller JAR");
        for (String name : new String[] { "entity.passive.MaidUseItemState", "entity.task.meal.MaidMealManager",
            "api.task.meal.IMaidMeal", "entity.ai.EntityAIMaidBreath", "entity.task.meal.MaidFoodEffects",
            "entity.ai.MaidHomeMeal", "entity.passive.MaidInventory", "entity.item.EntitySit" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "meal followup production source " + name);
        }
        System.out.println(
            "DEDICATED_MEAL_FOLLOWUP_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    private static void verifyPickupApiSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!production.equals(controller), "pickup API production/controller separation");
        require(localJarSource(DedicatedPickupApiChecks.class).equals(controller), "pickup API shared helper source");
        for (String name : new String[] { "entity.passive.MaidInventory",
            "entity.ai.brain.sensor.MaidPickupEntitiesSensor", "entity.item.EntityPowerPoint",
            "api.event.MaidPickupEvent" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "pickup API production source " + name);
        }
        System.out.println(
            "DEDICATED_PICKUP_API_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    private static void verifyPickupBatchSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!production.equals(controller), "pickup batch production/controller separation");
        require(
            localJarSource(DedicatedPickupBatchChecks.class).equals(controller),
            "pickup batch helper in formal controller JAR");
        for (String name : new String[] { "util.MaidBaubleHelper", "entity.passive.MaidInventory",
            "entity.ai.brain.sensor.MaidPickupEntitiesSensor", "entity.item.EntityPowerPoint",
            "api.event.MaidPickupEvent" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "pickup batch production source " + name);
        }
        System.out.println(
            "DEDICATED_PICKUP_BATCH_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    private static void verifyGoheiMainhandSources() throws Exception {
        Path production = localJarSource(ItemGohei.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(Loader.isModLoaded("backhand"), "Backhand runtime loaded for gohei mainhand acceptance");
        require(
            localJarSource(DedicatedGoheiMainhandChecks.class).equals(controller),
            "gohei mainhand helper source is the frozen controller JAR");
        require(production.equals(localJarSource(EntityMaid.class)), "gohei production source matches release JAR");
        System.out.println(
            "DEDICATED_GOHEI_MAINHAND_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production)
                + " backhandLoaded=true");
    }

    private static void verifyPickupParitySources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!production.equals(controller), "pickup parity production/controller separation");
        require(
            localJarSource(DedicatedPickupParityChecks.class).equals(controller),
            "pickup parity shared helper source");
        for (String name : new String[] { "entity.passive.MaidInventory",
            "entity.ai.brain.sensor.MaidPickupEntitiesSensor", "entity.item.EntityPowerPoint",
            "api.event.MaidPickupEvent" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "pickup parity production source " + name);
        }
        System.out.println(
            "DEDICATED_PICKUP_PARITY_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    static String mealDispatchSha256(Path path) throws Exception {
        return java.util.HexFormat.of()
            .withUpperCase()
            .formatHex(
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(path)));
    }

    private static void verifyOwnerFeedPrioritySources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!production.equals(controller), "owner priority production/controller separation");
        require(
            localJarSource(DedicatedOwnerFeedPriorityChecks.class).equals(controller),
            "owner priority shared helper in formal controller JAR");
        for (String name : new String[] { "task.TaskFeedOwner", "entity.ai.EntityAIMaidFeedOwner",
            "task.MaidTaskManager", "entity.passive.MaidInventory", "api.task.IFeedTask",
            "entity.task.meal.MaidFoodEffects" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "owner priority production source " + name);
        }
        System.out.println(
            "DEDICATED_OWNER_FEED_PRIORITY_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    private static void verifyPotionContainerSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
        require(!production.equals(controller), "Potion container production/controller separation");
        require(
            localJarSource(DedicatedPotionContainerChecks.class).equals(controller),
            "Potion container shared helper source");
        for (String name : new String[] { "entity.passive.MaidInteraction", "event.maid.ApplyPotionEffectEvent",
            "api.event.InteractMaidEvent", "util.MaidPotionContainerBridge", "util.MaidPotionContainerBridge$Scope" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "Potion container production source " + name);
        }
        require(potionContainerMixinSource().equals(production), "Potion container mixin resource source");
        System.out.println(
            "DEDICATED_POTION_CONTAINER_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + mealDispatchSha256(controller)
                + " productionSha256="
                + mealDispatchSha256(production));
    }

    private static Path potionContainerMixinSource() throws Exception {
        // Inspect its resource without trying to define a configured mixin class.
        URL resource = DedicatedAcceptanceSmoke.class.getClassLoader()
            .getResource("com/github/tartaricacid/touhoulittlemaid/mixin/MaidPotionContainerMixin.class");
        require(resource != null && "jar".equals(resource.getProtocol()), "packaged Potion container mixin resource");
        JarURLConnection connection = (JarURLConnection) resource.openConnection();
        connection.setUseCaches(false);
        URL location = connection.getJarFileURL();
        require("file".equals(location.getProtocol()), "local Potion container mixin resource");
        return Paths.get(location.toURI())
            .toRealPath();
    }

    static void verifyIndependentAddon() {
        try {
            require(Loader.isModLoaded("tlm_independent_backpack_addon"), "actual independent addon mod loaded");
            Path addon = localJarSource(BackpackExtensionFixture.class);
            Path controller = localJarSource(DedicatedAcceptanceSmoke.class);
            require(
                Files.isRegularFile(addon) && addon.getFileName()
                    .toString()
                    .equals("tlm-independent-backpack-addon.jar") && !addon.equals(controller),
                "independent addon/controller JAR boundary");
            System.out.println("DEDICATED_INDEPENDENT_ADDON_JAR_PASS source=" + addon);
        } catch (Exception failure) {
            throw new AssertionError("Independent dedicated addon JAR", failure);
        }
    }

    static Path localJarSource(Class<?> type) throws Exception {
        require(
            type.getProtectionDomain()
                .getCodeSource() != null,
            "class has an inspectable CodeSource: " + type.getName());
        URL location = type.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        if ("jar".equals(location.getProtocol())) {
            // RFB may expose a jar-entry CodeSource; validate the outer local JAR instead.
            JarURLConnection connection = (JarURLConnection) location.openConnection();
            connection.setUseCaches(false);
            location = connection.getJarFileURL();
        }
        require("file".equals(location.getProtocol()), "class source resolves to a local JAR: " + location);
        Path source = Paths.get(location.toURI())
            .toRealPath();
        require(
            Files.isRegularFile(source) && source.getFileName()
                .toString()
                .endsWith(".jar"),
            "class loaded from a real JAR: " + source);
        return source;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        boolean stopping = false;
        try {
            require(++this.ticks < 3000, "combined dedicated acceptance timeout stage=" + this.stage);
            if (this.stage == 0 && this.backpack.isDone()) {
                require(this.backpack.successful(), "independent addon checks failed: " + this.backpack.failure());
                FMLCommonHandler.instance()
                    .bus()
                    .unregister(this.backpack);
                MinecraftForge.EVENT_BUS.unregister(this.backpack);
                this.backup.start();
                this.stage = 1;
                System.out.println("DEDICATED_INDEPENDENT_BACKPACK_COMPLETE_PASS");
            }
            if (this.stage == 1 && this.backup.isDone()) {
                require(this.backup.successful(), "backup/save checks failed: " + this.backup.failure());
                if ("write".equals(phase())) {
                    // The natural meal suite adds hundreds of world ticks after backup rotation is verified.
                    // Keep its frozen revision file for the second JVM, using the read fixture's long interval.
                    this.backupIntervalBeforePause = GeneralConfig.maidBackupIntervalSeconds;
                    GeneralConfig.maidBackupIntervalSeconds = Integer.MAX_VALUE;
                    this.backupCapturePaused = true;
                    System.out.println(
                        "DEDICATED_BACKUP_POST_WRITE_CAPTURE_PAUSE_PASS previousIntervalSeconds="
                            + this.backupIntervalBeforePause
                            + " intervalSeconds="
                            + Integer.MAX_VALUE);
                }
                this.stage = 2;
                System.out.println("DEDICATED_BACKUP_SAVE_COMPLETE_PASS phase=" + phase());
            }
            if (this.stage == 2) {
                WorldServer world = MinecraftServer.getServer()
                    .worldServerForDimension(0);
                if ("write".equals(phase()) && !this.periodicSchedulerChecked) {
                    if (!this.periodicScheduler.step(world, this, "all")) return;
                    this.periodicScheduler.close();
                    this.periodicSchedulerChecked = true;
                }
                if (!this.behaviorChecked) {
                    this.behavior.check(world, phase());
                    if ("write".equals(phase())) {
                        // Construct here so all six blacklist snapshots reflect the actual runtime configuration.
                        try (MaidMealRuleBoundaryChecks checks = new MaidMealRuleBoundaryChecks()) {
                            checks.run(world, "all");
                        }
                        try (DedicatedMealFollowupChecks checks = new DedicatedMealFollowupChecks()) {
                            checks.run(world, "all");
                        }
                        try (DedicatedPickupParityChecks checks = new DedicatedPickupParityChecks()) {
                            checks.run(world, "all");
                        }
                        try (DedicatedPickupApiChecks checks = new DedicatedPickupApiChecks()) {
                            checks.run(world, "all");
                        }
                        try (DedicatedPickupBatchChecks checks = new DedicatedPickupBatchChecks()) {
                            checks.run(world, "all");
                        }
                        new DedicatedServantBellParityChecks().run(world);
                        try (DedicatedOwnerFeedPriorityChecks checks = new DedicatedOwnerFeedPriorityChecks()) {
                            checks.run(world, "all");
                        }
                        int arrowCases = MaidArrowProtectionChecks.run(world);
                        try (DedicatedMealDispatchChecks checks = new DedicatedMealDispatchChecks()) {
                            checks.run(world, "all");
                        }
                        System.out.println("DEDICATED_ARROW_PROTECTION_PASS cases=" + arrowCases);
                        DedicatedAltarRebornChecks.run(world);
                        DedicatedGoheiMainhandChecks.run(world);
                        new MaidHandLifecycleChecks().run(world, "all");
                        new MaidHandLifecycleChecks().run(world, "aud114-equal-stack");
                        new MaidHandLifecycleChecks().run(world, "aud115-noai");
                    }
                    this.behaviorChecked = true;
                }
                if ("write".equals(phase()) && !this.storedMotion.step(world)) return;
                if ("write".equals(phase()) && !this.fairyLookChecked) {
                    if (!this.fairyLook.step(world, this)) return;
                    this.fairyLookChecked = true;
                }
                if ("write".equals(phase()) && !this.trumpetChecked) {
                    if (!this.trumpet.step(world)) return;
                    this.trumpetChecked = true;
                }
                if ("write".equals(phase()) && !this.xpBottlingChecked) {
                    try {
                        this.xpBottling.run(world);
                        new DedicatedMealRemainderChecks().run(world, "all");
                        new DedicatedMealEquipChecks().run(world, "all");
                        this.xpBottlingChecked = true;
                    } finally {
                        this.xpBottling.close();
                    }
                }
                if ("write".equals(phase()) && !this.goldenAppleChecked) {
                    try {
                        this.goldenApple.run(world);
                        this.goldenAppleChecked = true;
                    } finally {
                        this.goldenApple.close();
                    }
                }
                if ("write".equals(phase()) && !this.jizoNativeChecked) {
                    try (DedicatedJizoNativeChecks checks = new DedicatedJizoNativeChecks()) {
                        checks.run(world, "all");
                        this.jizoNativeChecked = true;
                    }
                }
                if ("write".equals(phase()) && !this.bedPiston.step(world)) return;
                if (!this.entity.check(world, phase())) return;
                if ("write".equals(phase()) && !this.nativeCompletionChecked) {
                    try {
                        this.nativeCompletion.run(world);
                        this.nativeCompletionChecked = true;
                    } finally {
                        this.nativeCompletion.close();
                    }
                }
                if ("write".equals(phase()) && !this.potionContainerChecked) {
                    try (DedicatedPotionContainerChecks checks = new DedicatedPotionContainerChecks()) {
                        checks.run(world, "all");
                        this.potionContainerChecked = true;
                    }
                }
                MaidBackupsManager.awaitPendingWrites();
                for (WorldServer loaded : MinecraftServer.getServer().worldServers)
                    if (loaded != null) loaded.saveAllChunks(true, null);
                if ("write".equals(phase())) {
                    try (DedicatedHomeMealSnapshotChecks checks = new DedicatedHomeMealSnapshotChecks()) {
                        checks.run(world, "all");
                    }
                }
                Files.write(Paths.get("dedicated-result-" + phase() + ".txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                System.out.println(
                    "DEDICATED_ACCEPTANCE_COMPLETE_PASS phase=" + phase()
                        + " java="
                        + System.getProperty("java.version"));
                stopping = true;
                stop();
            }
        } catch (Throwable failure) {
            System.out.println("DEDICATED_ACCEPTANCE_FAIL phase=" + phase() + " stage=" + this.stage);
            failure.printStackTrace();
            stopping = true;
            stop();
        } finally {
            // Restore even if a later helper fails while the controller is closing.
            if (stopping && this.backupCapturePaused) {
                GeneralConfig.maidBackupIntervalSeconds = this.backupIntervalBeforePause;
                this.backupCapturePaused = false;
                System.out.println(
                    "DEDICATED_BACKUP_POST_WRITE_CAPTURE_RESTORE_PASS intervalSeconds="
                        + this.backupIntervalBeforePause);
            }
        }
    }

    private void stop() {
        this.goldenApple.close();
        this.fairyLook.close();
        this.storedMotion.close();
        this.xpBottling.close();
        this.nativeCompletion.close();
        this.done = true;
        MinecraftServer.getServer()
            .initiateShutdown();
        this.periodicScheduler.close();
    }

    private void verifyHomeMealSnapshotSources() throws Exception {
        Path production = localJarSource(EntityMaid.class);
        Path controller = localJarSource(getClass());
        require(
            localJarSource(DedicatedHomeMealSnapshotChecks.class).equals(controller),
            "HOME snapshot helper in formal controller");
        for (String name : new String[] { "entity.passive.MaidUseItemState", "entity.task.meal.MaidMealManager",
            "api.task.meal.IMaidMeal", "entity.item.EntitySit", "util.MaidBaubleHelper",
            "entity.favorability.FavorabilityCooldowns" }) {
            require(
                localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name)).equals(production),
                "HOME snapshot class in production: " + name);
        }
        System.out
            .println("DEDICATED_HOME_MEAL_SNAPSHOT_SOURCE_PASS helper=" + controller + " production=" + production);
    }

    static String phase() {
        return System.getProperty("tlm.backup.phase", "");
    }

    static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
