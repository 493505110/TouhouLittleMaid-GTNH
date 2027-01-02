package com.github.tartaricacid.touhoulittlemaid.proxy;

import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockManager;
import com.github.tartaricacid.touhoulittlemaid.command.CommandTLM;
import com.github.tartaricacid.touhoulittlemaid.compat.crafttweaker.AltarTweaker;
import com.github.tartaricacid.touhoulittlemaid.compat.immersivemelodies.ImmersiveMelodiesServerCompat;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidShield;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChairMount;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.FairySpawnHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInteraction;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidArrow;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidSnowball;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.event.AltarStepSoundHandler;
import com.github.tartaricacid.touhoulittlemaid.event.EntityJoinWorldEvent;
import com.github.tartaricacid.touhoulittlemaid.event.GarageKitPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.event.GiveGuideBookEvent;
import com.github.tartaricacid.touhoulittlemaid.event.MaidFollowChunkEvent;
import com.github.tartaricacid.touhoulittlemaid.event.MaidLivingEntityEvent;
import com.github.tartaricacid.touhoulittlemaid.event.PowerEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.ApplyGoldenAppleEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.ApplyPotionEffectEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.GetExpBottleEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.MaidAreaClickEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.SaddleMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.SlabClickEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.UseFavorabilityToolEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.UseNameTagEvent;
import com.github.tartaricacid.touhoulittlemaid.event.maid.UseSubstituteJizoEvent;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.init.MaidExtensions;
import com.github.tartaricacid.touhoulittlemaid.init.PowerAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ItemPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.bauble.UndyingTotemBauble;
import com.github.tartaricacid.touhoulittlemaid.loot.MaidChestLoot;
import com.github.tartaricacid.touhoulittlemaid.model.MaidModelSpawnCatalog;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiRequestHandler;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiRequestMessage;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiResponseHandler;
import com.github.tartaricacid.touhoulittlemaid.network.BoardGameAiResponseMessage;
import com.github.tartaricacid.touhoulittlemaid.network.BroomDismountMessage;
import com.github.tartaricacid.touhoulittlemaid.network.BroomInventoryMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ChairModelMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.EditMaidAttackListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.GomokuRankUpMessage;
import com.github.tartaricacid.touhoulittlemaid.network.HomeModeWarningMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ItemBreakMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ItemCooldownMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidAttackListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidBaubleMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidHealParticleMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidReleaseParticleMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskDataMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.OpenBroomRiderInventoryMessage;
import com.github.tartaricacid.touhoulittlemaid.network.PlayMaidSoundMessage;
import com.github.tartaricacid.touhoulittlemaid.network.SendNameTagMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ServantBellSetMessage;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidAreaMessage;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidCountMessage;
import com.github.tartaricacid.touhoulittlemaid.network.SyncPowerMessage;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOModeMessage;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOModeMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.WirelessIOSlotConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTasks;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;

/**
 * Server-side / common proxy. Client-only registrations live in
 * {@link com.github.tartaricacid.touhoulittlemaid.client.ClientProxy}.
 */
public class CommonProxy {

    public static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE
        .newSimpleChannel(TouhouLittleMaid.MOD_ID);

    public void preInit(FMLPreInitializationEvent event) {
        MaidExtensions.discover(event.getAsmData());
        GeneralConfig.load(event.getSuggestedConfigurationFile());
        PowerEvent powerEvent = new PowerEvent();
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(powerEvent);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(powerEvent);
        FMLCommonHandler.instance()
            .bus()
            .register(new GiveGuideBookEvent());
        FMLCommonHandler.instance()
            .bus()
            .register(new GarageKitPickupEvent());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(new com.github.tartaricacid.touhoulittlemaid.network.ServerTasks());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS
            .register(new com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData.Tracker());
        MinecraftForge.EVENT_BUS.register(new EntityJoinWorldEvent());
        MinecraftForge.EVENT_BUS.register(new MaidFollowChunkEvent());
        MinecraftForge.EVENT_BUS.register(new MaidShield.AttackListener());
        MinecraftForge.EVENT_BUS.register(new MaidLivingEntityEvent());
        MinecraftForge.EVENT_BUS.register(new AltarStepSoundHandler());
        MinecraftForge.EVENT_BUS.register(new ApplyGoldenAppleEvent());
        MinecraftForge.EVENT_BUS.register(new ApplyPotionEffectEvent());
        MinecraftForge.EVENT_BUS.register(new GetExpBottleEvent());
        MinecraftForge.EVENT_BUS.register(new MaidAreaClickEvent());
        MinecraftForge.EVENT_BUS.register(new SlabClickEvent());
        MinecraftForge.EVENT_BUS.register(new UseFavorabilityToolEvent());
        MinecraftForge.EVENT_BUS.register(new UseNameTagEvent());
        MinecraftForge.EVENT_BUS.register(new UseSubstituteJizoEvent());
        SaddleMaidEvent saddleMaid = new SaddleMaidEvent();
        MinecraftForge.EVENT_BUS.register(saddleMaid);
        MinecraftForge.EVENT_BUS.register(new MaidInteraction());
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(saddleMaid);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new MaidEquipmentMessage.Tracker());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new MaidTaskDataMessage.Tracker());
        com.github.tartaricacid.touhoulittlemaid.init.InitPainting.register();
        registerEntities();
        com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments.register();
        ModItems.register();
        MinecraftForge.EVENT_BUS.register(ModItems.CHAIR);
        MinecraftForge.EVENT_BUS.register(ModItems.ENTITY_ID_COPY);
        ModBlocks.register();
        MaidChestLoot.register();
        ItemPowerPoint.registerUseStat();
        PowerAchievements.register();
        MultiBlockManager.init();
        AltarRecipes.init();
        if (Loader.isModLoaded("MineTweaker3")) {
            AltarTweaker.register();
        }
        BackpackManager.init();
        com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager.init();
        com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager.init();
        MaidTasks.register();
        NETWORK.registerMessage(MaidTaskMessageHandler.class, MaidTaskMessage.class, 0, Side.SERVER);
        NETWORK.registerMessage(MaidConfigMessageHandler.class, MaidConfigMessage.class, 1, Side.SERVER);
        NETWORK.registerMessage(MaidToggleTabMessageHandler.class, MaidToggleTabMessage.class, 2, Side.SERVER);
        NETWORK.registerMessage(MaidSkinMessageHandler.class, MaidSkinMessage.class, 3, Side.SERVER);
        NETWORK.registerMessage(MaidSoundPackMessageHandler.class, MaidSoundPackMessage.class, 4, Side.SERVER);
        NETWORK.registerMessage(MaidEquipmentMessageHandler.class, MaidEquipmentMessage.class, 5, Side.CLIENT);
        NETWORK.registerMessage(ChairModelMessageHandler.class, ChairModelMessage.class, 6, Side.SERVER);
        NETWORK.registerMessage(WirelessIOModeMessageHandler.class, WirelessIOModeMessage.class, 7, Side.SERVER);
        NETWORK.registerMessage(
            com.github.tartaricacid.touhoulittlemaid.network.FoxScrollMessage.Handler.class,
            com.github.tartaricacid.touhoulittlemaid.network.FoxScrollMessage.class,
            8,
            Side.SERVER);
        NETWORK.registerMessage(
            com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage.Handler.class,
            com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage.class,
            9,
            Side.CLIENT);
        NETWORK.registerMessage(
            com.github.tartaricacid.touhoulittlemaid.network.ModelSwitcherMessage.Handler.class,
            com.github.tartaricacid.touhoulittlemaid.network.ModelSwitcherMessage.class,
            10,
            Side.SERVER);
        NETWORK.registerMessage(ItemCooldownMessage.Handler.class, ItemCooldownMessage.class, 34, Side.CLIENT);
        NETWORK.registerMessage(SyncMaidCountMessage.Handler.class, SyncMaidCountMessage.class, 33, Side.CLIENT);
        NETWORK.registerMessage(SyncPowerMessage.Handler.class, SyncPowerMessage.class, 11, Side.CLIENT);
        NETWORK.registerMessage(MaidStatusMessage.Handler.class, MaidStatusMessage.class, 12, Side.CLIENT);
        NETWORK.registerMessage(BoardGameAiRequestHandler.class, BoardGameAiRequestMessage.class, 13, Side.CLIENT);
        NETWORK.registerMessage(BoardGameAiResponseHandler.class, BoardGameAiResponseMessage.class, 14, Side.SERVER);
        NETWORK
            .registerMessage(EditMaidAttackListMessage.Handler.class, EditMaidAttackListMessage.class, 15, Side.SERVER);
        NETWORK.registerMessage(MaidAttackListMessage.Handler.class, MaidAttackListMessage.class, 16, Side.CLIENT);
        NETWORK.registerMessage(MaidBaubleMessage.Handler.class, MaidBaubleMessage.class, 17, Side.CLIENT);
        NETWORK.registerMessage(MaidTaskDataMessage.Handler.class, MaidTaskDataMessage.class, 28, Side.CLIENT);
        NETWORK.registerMessage(
            com.github.tartaricacid.touhoulittlemaid.network.OpenPatchouliBookMessage.Handler.class,
            com.github.tartaricacid.touhoulittlemaid.network.OpenPatchouliBookMessage.class,
            30,
            Side.CLIENT);
        NETWORK.registerMessage(MaidHealParticleMessage.Handler.class, MaidHealParticleMessage.class, 29, Side.CLIENT);
        NETWORK.registerMessage(PlayMaidSoundMessage.Handler.class, PlayMaidSoundMessage.class, 31, Side.CLIENT);
        NETWORK.registerMessage(
            MaidReleaseParticleMessage.Handler.class,
            MaidReleaseParticleMessage.class,
            32,
            Side.CLIENT);
        NETWORK.registerMessage(BroomInventoryMessage.Handler.class, BroomInventoryMessage.class, 18, Side.SERVER);
        NETWORK.registerMessage(BroomDismountMessage.Handler.class, BroomDismountMessage.class, 24, Side.SERVER);
        NETWORK.registerMessage(
            OpenBroomRiderInventoryMessage.Handler.class,
            OpenBroomRiderInventoryMessage.class,
            19,
            Side.CLIENT);
        NETWORK.registerMessage(SyncMaidAreaMessage.Handler.class, SyncMaidAreaMessage.class, 20, Side.CLIENT);
        NETWORK.registerMessage(SendNameTagMessage.Handler.class, SendNameTagMessage.class, 21, Side.SERVER);
        NETWORK.registerMessage(GomokuRankUpMessage.Handler.class, GomokuRankUpMessage.class, 22, Side.CLIENT);
        NETWORK.registerMessage(HomeModeWarningMessage.Handler.class, HomeModeWarningMessage.class, 23, Side.CLIENT);
        NETWORK.registerMessage(ItemBreakMessage.Handler.class, ItemBreakMessage.class, 25, Side.CLIENT);
        NETWORK.registerMessage(ServantBellSetMessage.Handler.class, ServantBellSetMessage.class, 26, Side.SERVER);
        NETWORK.registerMessage(
            WirelessIOSlotConfigMessage.Handler.class,
            WirelessIOSlotConfigMessage.class,
            27,
            Side.SERVER);
        NetworkRegistry.INSTANCE.registerGuiHandler(TouhouLittleMaid.INSTANCE, new MaidGuiHandler());
        TouhouLittleMaid.LOGGER.info("Touhou Little Maid {} (GTNH 1.7.10 port) preInit", Tags.VERSION);
    }

    public void copyToClipboard(String text) {}

    public void openBroomRiderInventory(int broomId) {}

    public void showGomokuRankUp(int maidId) {}

    public void showHomeModeWarning(String translationKey) {}

    public void showItemBreak(int entityId, ItemStack stack) {}

    public void showMaidHealParticles(int entityId, int delayTicks) {}

    public void showMaidReleaseParticles(double x, double y, double z) {}

    public void reloadClientMaidModelPacks() {}

    public String clientMaidModelName(String modelId) {
        return null;
    }

    public void playMaidSound(int entityId, String soundName) {}

    public void openServantBellSetGui(EntityMaid maid) {}

    public List<ItemChair.Data> customChairItems() {
        return List.of();
    }

    /** PORT: upstream ItemChair#getName falls back when client model metadata is unavailable. */
    public String chairModelName(String modelId) {
        return "";
    }

    public List<String> garageKitModelIds() {
        return List.of(MaidSkins.DEFAULT);
    }

    /** PORT: upstream ItemGarageKit#getName resolves client model metadata without loading it on a server. */
    public String garageKitModelName(String modelId) {
        String key = "skin.touhou_little_maid." + modelId;
        String name = StatCollector.translateToLocal(key);
        return name.equals(key) ? modelId : name;
    }

    protected void registerEntities() {
        // Forge 1.7.10 uses blocks. Upstream clientTrackingRange is in chunks.
        EntityRegistry.registerModEntity(EntityMaid.class, "maid", 0, TouhouLittleMaid.INSTANCE, 160, 3, true);
        EntityRegistry.registerModEntity(EntitySit.class, "sit", 1, TouhouLittleMaid.INSTANCE, 160, 1, false);
        EntityRegistry.registerModEntity(EntityChair.class, "chair", 2, TouhouLittleMaid.INSTANCE, 160, 1, false);
        // Forge 1.7.10 tracks in blocks; the upstream power entities use 6 and 4 chunks.
        EntityRegistry
            .registerModEntity(EntityPowerPoint.class, "power_point", 3, TouhouLittleMaid.INSTANCE, 96, 20, true);
        EntityRegistry.registerModEntity(
            EntityThrowPowerPoint.class,
            "throw_power_point",
            4,
            TouhouLittleMaid.INSTANCE,
            64,
            10,
            true);
        EntityRegistry.registerModEntity(EntityBroom.class, "broom", 5, TouhouLittleMaid.INSTANCE, 160, 3, true);
        EntityRegistry
            .registerModEntity(EntityBroomSeat.class, "broom_seat", 11, TouhouLittleMaid.INSTANCE, 160, 3, false);
        EntityRegistry.registerModEntity(EntityFairy.class, "fairy", 6, TouhouLittleMaid.INSTANCE, 160, 3, true);
        EntityRegistry
            .registerModEntity(EntityTombstone.class, "tombstone", 7, TouhouLittleMaid.INSTANCE, 160, 20, false);
        EntityRegistry.registerModEntity(EntityBox.class, "box", 8, TouhouLittleMaid.INSTANCE, 160, 3, true);
        EntityRegistry.registerModEntity(EntityDanmaku.class, "danmaku", 9, TouhouLittleMaid.INSTANCE, 96, 10, true);
        EntityRegistry.registerModEntity(
            com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook.class,
            "fishing_hook",
            10,
            TouhouLittleMaid.INSTANCE,
            64,
            5,
            false);
        EntityRegistry
            .registerModEntity(EntityMaidSnowball.class, "maid_snowball", 12, TouhouLittleMaid.INSTANCE, 64, 1, true);
        EntityRegistry.registerModEntity(
            com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent.class,
            "extinguishing_agent",
            13,
            TouhouLittleMaid.INSTANCE,
            160,
            5,
            false);
        EntityRegistry
            .registerModEntity(EntityMaidArrow.class, "maid_arrow", 14, TouhouLittleMaid.INSTANCE, 64, 1, true);
        EntityRegistry
            .registerModEntity(EntityChairMount.class, "chair_mount", 15, TouhouLittleMaid.INSTANCE, 160, 3, false);
    }

    public void init(FMLInitializationEvent event) {
        ImmersiveMelodiesServerCompat.register();
    }

    public void postInit(FMLPostInitializationEvent event) {
        MaidModelSpawnCatalog.reload();
        MaidChestLoot.registerVillageLoot();
        UndyingTotemBauble.register();
        com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager.registerNatura();
        MaidExtensions.init();
        GeneralConfig.registerCompatibilityRules();
        FairySpawnHandler.register();
        com.github.tartaricacid.touhoulittlemaid.compat.waila.WailaCompat.register();
    }

    public void openGuideBook() {}

    public void openPatchouliBook(net.minecraft.util.ResourceLocation book, String entry, int page) {}

    public void showAltarRecipe(String id) {}

    public void showFoxScroll(com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage message) {}

    public void applyMaidEquipment(MaidEquipmentMessage message) {}

    public void applyMaidTaskData(MaidTaskDataMessage message) {}

    public void applyMaidBaubles(MaidBaubleMessage message) {}

    public void applyMaidStatus(MaidStatusMessage message) {}

    public void showMaidArea(SyncMaidAreaMessage message) {}

    public void openMaidNameTag(EntityMaid maid) {}

    public void applyMaidAttackList(MaidAttackListMessage message) {}

    public void applyItemCooldown(int itemId, int ticks) {}

    public void applyMaidCount(int count, int limit) {}

    public void applyPlayerPower(float power) {}

    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandTLM());
    }
}
