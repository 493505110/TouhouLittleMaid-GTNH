package com.github.tartaricacid.touhoulittlemaid.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.entity.RenderArrow;
import net.minecraft.client.renderer.entity.RenderSnowball;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.block.BlockScarecrow;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.AnimationManager;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.AnimationRegister;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.client.event.BellHighlight;
import com.github.tartaricacid.touhoulittlemaid.client.event.BoardStateTooltip;
import com.github.tartaricacid.touhoulittlemaid.client.event.BroomDismountKey;
import com.github.tartaricacid.touhoulittlemaid.client.event.BroomInventoryKey;
import com.github.tartaricacid.touhoulittlemaid.client.event.CarryMaidHideArmEvent;
import com.github.tartaricacid.touhoulittlemaid.client.event.ItemCooldownOverlay;
import com.github.tartaricacid.touhoulittlemaid.client.event.MaidAreaRenderEvent;
import com.github.tartaricacid.touhoulittlemaid.client.event.MaidCarryHint;
import com.github.tartaricacid.touhoulittlemaid.client.event.MaidSoundFreqEvent;
import com.github.tartaricacid.touhoulittlemaid.client.event.ScrollRenderEvent;
import com.github.tartaricacid.touhoulittlemaid.client.event.ShowPowerEvent;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiFoxScroll;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.gui.item.NameTagGui;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.overlay.BroomTipsOverlay;
import com.github.tartaricacid.touhoulittlemaid.client.overlay.MaidTipsOverlay;
import com.github.tartaricacid.touhoulittlemaid.client.particle.MaidHealParticles;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.block.ScarecrowRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderDanmaku;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityBox;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityBroom;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityFairy;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntitySit;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderPointExperienceOrb;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderYukkuriSlime;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.ChairItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.GarageKitItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.GeoBlockItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.HeldModelItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.ItemEntityPlaceholderRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.MaidBeaconItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.PicnicBasketItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.BlockJoyRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityAltarRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityCChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGarageKitRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGomokuRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityMaidBedRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityPicnicMatRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityShrineRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntitySnackCabinetRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityStatueRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityWChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.EmojiResources;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.VanillaAppearancePack;
import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidSoundInstance;
import com.github.tartaricacid.touhoulittlemaid.client.tooltip.ClientItemContainerTooltip;
import com.github.tartaricacid.touhoulittlemaid.client.tooltip.ClientStoredMaidTooltip;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChairMount;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidArrow;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidSnowball;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainerGui;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidAttackConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiSchedulePosWarning;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiServantBellSet;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.PlayerItemCooldowns;
import com.github.tartaricacid.touhoulittlemaid.network.MaidAttackListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidBaubleMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidStatusMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskDataMessage;
import com.github.tartaricacid.touhoulittlemaid.network.SyncMaidAreaMessage;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBookshelf;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityKeyboard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;
import com.gtnewhorizon.gtnhlib.blockstate.registry.BlockPropertyRegistry;
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelRegistry;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Client-only proxy. Rendering, model loading and client key bindings are
 * registered here.
 */
public class ClientProxy extends CommonProxy {

    private MaidTipsOverlay maidTips;
    private RenderMaid maidRenderer;

    @Override
    public List<ItemChair.Data> customChairItems() {
        return ChairModelLoader.getCustomItems();
    }

    @Override
    public String chairModelName(String modelId) {
        return ChairModelLoader.getDisplayName(modelId);
    }

    @Override
    public List<String> garageKitModelIds() {
        return List.copyOf(MaidModelPacks.ids());
    }

    @Override
    public String clientMaidModelName(String modelId) {
        return MaidModelPacks.exists(modelId) ? MaidModelPacks.getDisplayName(modelId) : null;
    }

    @Override
    public String garageKitModelName(String modelId) {
        if (!MaidModelPacks.exists(modelId)) {
            return super.garageKitModelName(modelId);
        }
        return MaidModelPacks.getDisplayName(modelId);
    }

    @Override
    public void openGuideBook() {
        GuiBook.open(false);
    }

    @Override
    public void openPatchouliBook(net.minecraft.util.ResourceLocation book, String entry, int page) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> GuiBook.open(book, entry, page));
    }

    @Override
    public void openServantBellSetGui(EntityMaid maid) {
        Minecraft.getMinecraft()
            .displayGuiScreen(new GuiServantBellSet(maid));
    }

    @Override
    public void showAltarRecipe(String id) {
        if (cpw.mods.fml.common.Loader.isModLoaded("NotEnoughItems")) {
            com.github.tartaricacid.touhoulittlemaid.compat.nei.NEIAltarAccess.open(id);
        }
    }

    @Override
    public void showFoxScroll(com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (message.data.hasKey("RequestId") && (!(mc.currentScreen instanceof GuiFoxScroll scroll)
                || !scroll.acceptsPage(message.data.getInteger("RequestId"), message.data.getBoolean("Tombstones")))) {
                return;
            }
            mc.displayGuiScreen(new GuiFoxScroll(message));
        });
    }

    @Override
    public void applyMaidEquipment(MaidEquipmentMessage message) {
        Minecraft.getMinecraft()
            .func_152344_a(() -> applyMaidEquipmentOnClient(message));
    }

    @Override
    public void applyMaidTaskData(MaidTaskDataMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.theWorld != null && mc.theWorld.getEntityByID(message.getEntityId()) instanceof EntityMaid maid) {
                maid.applySyncedTaskData(message.getData());
            }
        });
    }

    @Override
    public void showGomokuRankUp(int maidId) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.theWorld == null || mc.thePlayer == null
                || !(mc.theWorld.getEntityByID(maidId) instanceof EntityMaid maid)
                || !maid.isEntityAlive()) {
                return;
            }
            for (int i = 0; i < 30; i++) {
                mc.theWorld.spawnParticle(
                    "happyVillager",
                    maid.posX + (mc.theWorld.rand.nextDouble() - 0.5D) * maid.width,
                    maid.posY + mc.theWorld.rand.nextDouble() * maid.height,
                    maid.posZ + (mc.theWorld.rand.nextDouble() - 0.5D) * maid.width,
                    0.0D,
                    0.1D,
                    0.0D);
            }
            mc.theWorld.playSound(maid.posX, maid.posY, maid.posZ, "random.levelup", 1.0F, 1.0F, false);
            mc.thePlayer.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation("message.touhou_little_maid.gomoku.rank_up"));
        });
    }

    @Override
    public void showHomeModeWarning(String translationKey) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.currentScreen instanceof AbstractMaidContainerGui parent) {
                mc.displayGuiScreen(new GuiSchedulePosWarning(parent, translationKey));
            }
        });
    }

    @Override
    public void showItemBreak(int entityId, ItemStack stack) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.theWorld == null || stack == null) {
                return;
            }
            Entity entity = mc.theWorld.getEntityByID(entityId);
            if (entity instanceof EntityLivingBase living && living.isEntityAlive()) {
                living.renderBrokenItemStack(stack);
            }
        });
    }

    @Override
    public void showMaidHealParticles(int entityId, int delayTicks) {
        MaidHealParticles.schedule(entityId, delayTicks);
    }

    @Override
    public void showMaidReleaseParticles(double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.theWorld != null) {
                AbstractStoreMaidItem.spawnMaidReleaseParticles(mc.theWorld, x, y, z);
            }
        });
    }

    @Override
    public void reloadClientMaidModelPacks() {
        Minecraft.getMinecraft()
            .func_152344_a(MaidModelPacks::reload);
    }

    @Override
    public void playMaidSound(int entityId, String soundName) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.theWorld != null && mc.theWorld.getEntityByID(entityId) instanceof EntityMaid maid) {
                MaidSoundInstance.play(soundName, maid, false);
            }
        });
    }

    @Override
    public void applyMaidBaubles(MaidBaubleMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.theWorld != null && mc.theWorld.getEntityByID(message.entityId) instanceof EntityMaid maid) {
                maid.getBaubleInventory()
                    .applyDisplayStacks(message.stacks);
            }
        });
    }

    @Override
    public void applyMaidStatus(MaidStatusMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.currentScreen instanceof AbstractMaidContainerGui screen) {
                screen.applyMaidStatus(message);
            }
        });
    }

    @Override
    public void showMaidArea(SyncMaidAreaMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> MaidAreaRenderEvent.show(message));
    }

    @Override
    public void openMaidNameTag(EntityMaid maid) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null && maid.worldObj == mc.theWorld && maid.isOwnedBy(mc.thePlayer)) {
            mc.displayGuiScreen(new NameTagGui(maid.getEntityId()));
        }
    }

    @Override
    public void applyMaidAttackList(MaidAttackListMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.currentScreen instanceof GuiMaidAttackConfig screen) {
                screen.applyAttackList(message);
            }
        });
    }

    @Override
    public void applyItemCooldown(int itemId, int ticks) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            Item item = Item.getItemById(itemId);
            if (mc.thePlayer != null && item != null) PlayerItemCooldowns.start(mc.thePlayer, item, ticks);
        });
    }

    @Override
    public void applyMaidCount(int count, int limit) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(
            () -> { if (mc.thePlayer != null) MaidNumCapability.applyClientSnapshot(mc.thePlayer, count, limit); });
    }

    @Override
    public void applyPlayerPower(float power) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.thePlayer != null) {
                PowerCapability.set(mc.thePlayer, power);
            }
        });
    }

    private void applyMaidEquipmentOnClient(MaidEquipmentMessage message) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player != null && player.worldObj != null
            && player.worldObj.getEntityByID(message.entityId) instanceof EntityMaid maid) {
            MaidInventory inventory = maid.getMaidInventory();
            for (int slot = 0; slot < MaidInventory.EQUIPMENT_SLOTS; slot++) {
                inventory.setInventorySlotContents(slot, message.stacks[slot]);
            }
        }
    }

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        MaidSoundResourcePack.install();
        VanillaAppearancePack.install();
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        MinecraftForge.EVENT_BUS.register(new MaidSoundFreqEvent());
        MinecraftForge.EVENT_BUS.register(new ShowPowerEvent());
        MinecraftForge.EVENT_BUS.register(new ItemCooldownOverlay());
        this.maidTips = new MaidTipsOverlay();
        MinecraftForge.EVENT_BUS.register(this.maidTips);
        MinecraftForge.EVENT_BUS.register(new BroomTipsOverlay());
        MinecraftForge.EVENT_BUS.register(new MaidAreaRenderEvent());
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection.register();
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookLookupHandler.register();
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookToastHandler.register();
        MinecraftForge.EVENT_BUS.register(new CarryMaidHideArmEvent());
        MinecraftForge.EVENT_BUS.register(new ScrollRenderEvent());
        MinecraftForge.EVENT_BUS.register(new BellHighlight());
        MinecraftForge.EVENT_BUS.register(new BoardStateTooltip());
        MinecraftForge.EVENT_BUS.register(new ClientItemContainerTooltip());
        MinecraftForge.EVENT_BUS.register(new ClientStoredMaidTooltip());
        FMLCommonHandler.instance()
            .bus()
            .register(new BroomInventoryKey());
        BroomDismountKey.register();
        FMLCommonHandler.instance()
            .bus()
            .register(new BroomDismountKey());
        FMLCommonHandler.instance()
            .bus()
            .register(new MaidCarryHint());
        ModelRegistry.registerModid(TouhouLittleMaid.MOD_ID);
        ItemEntityPlaceholderRenderer placeholderRenderer = new ItemEntityPlaceholderRenderer();
        MinecraftForge.EVENT_BUS.register(placeholderRenderer);
        MinecraftForgeClient.registerItemRenderer(ModItems.ENTITY_PLACEHOLDER, placeholderRenderer);
        ((IReloadableResourceManager) Minecraft.getMinecraft()
            .getResourceManager()).registerReloadListener(placeholderRenderer);
        // Position 4 exists only for items since the two world metadata bits give positions 0 through 3.
        BlockPropertyRegistry.registerBlockItemProperty(ModBlocks.MAID_BEACON, BlockMaidBeacon.MODEL_POSITION, 4);
        BlockScarecrow.renderId = RenderingRegistry.getNextAvailableRenderId();
        RenderingRegistry.registerBlockHandler(new ScarecrowRenderer());
        // PORT: upstream CustomPackLoader#reloadPacks; installs the bundled
        // pack, then scans tlm_custom_pack for Gecko and legacy model packs.
        ((IReloadableResourceManager) Minecraft.getMinecraft()
            .getResourceManager()).registerReloadListener(manager -> MaidModelPacks.reload());
        AnimationRegister.registerAnimationState();
        this.maidRenderer = new RenderMaid();
        RenderingRegistry.registerEntityRenderingHandler(EntityMaid.class, this.maidRenderer);
        if (GeneralConfig.replaceSlimeModel) {
            RenderingRegistry.registerEntityRenderingHandler(EntitySlime.class, new RenderYukkuriSlime(false));
            RenderingRegistry.registerEntityRenderingHandler(EntityMagmaCube.class, new RenderYukkuriSlime(true));
        }
        if (GeneralConfig.replaceXpTexture) {
            RenderingRegistry.registerEntityRenderingHandler(EntityXPOrb.class, new RenderPointExperienceOrb());
        }
        RenderingRegistry.registerEntityRenderingHandler(EntitySit.class, new RenderEntitySit());
        var chairRenderer = new RenderEntityChair();
        RenderingRegistry.registerEntityRenderingHandler(EntityChair.class, chairRenderer);
        RenderingRegistry.registerEntityRenderingHandler(
            com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent.class,
            new RenderEntitySit());
        RenderingRegistry.registerEntityRenderingHandler(EntityBroom.class, new RenderEntityBroom());
        RenderingRegistry.registerEntityRenderingHandler(EntityBroomSeat.class, new RenderEntitySit());
        RenderingRegistry.registerEntityRenderingHandler(EntityChairMount.class, new RenderEntitySit());
        RenderingRegistry.registerEntityRenderingHandler(EntityBox.class, new RenderEntityBox());
        RenderingRegistry.registerEntityRenderingHandler(EntityDanmaku.class, new RenderDanmaku());
        RenderingRegistry.registerEntityRenderingHandler(EntityMaidArrow.class, new RenderArrow());
        RenderingRegistry.registerEntityRenderingHandler(EntityMaidSnowball.class, new RenderSnowball(Items.snowball));
        RenderingRegistry.registerEntityRenderingHandler(
            com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook.class,
            new com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.MaidFishingHookRenderer());
        RenderingRegistry.registerEntityRenderingHandler(EntityFairy.class, new RenderEntityFairy());
        RenderingRegistry.registerEntityRenderingHandler(EntityTombstone.class, new RenderEntityTombstone());
        RenderingRegistry.registerEntityRenderingHandler(EntityPowerPoint.class, new RenderEntityPowerPoint());
        RenderingRegistry
            .registerEntityRenderingHandler(EntityThrowPowerPoint.class, new RenderSnowball(ModItems.POWER_POINT));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityKeyboard.class, new BlockJoyRenderer("keyboard"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityBookshelf.class, new BlockJoyRenderer("bookshelf"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityComputer.class, new BlockJoyRenderer("computer"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityGomoku.class, new TileEntityGomokuRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityCChess.class, new TileEntityCChessRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityWChess.class, new TileEntityWChessRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityMaidBed.class, new TileEntityMaidBedRenderer());
        ClientRegistry
            .bindTileEntitySpecialRenderer(TileEntitySnackCabinet.class, new TileEntitySnackCabinetRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityPicnicMat.class, new TileEntityPicnicMatRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityStatue.class, new TileEntityStatueRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityGarageKit.class, new TileEntityGarageKitRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityShrine.class, new TileEntityShrineRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityAltar.class, new TileEntityAltarRenderer());

        MinecraftForgeClient
            .registerItemRenderer(Item.getItemFromBlock(ModBlocks.GARAGE_KIT), new GarageKitItemRenderer());
        var chairItemRenderer = new ChairItemRenderer(chairRenderer);
        MinecraftForgeClient.registerItemRenderer(ModItems.CHAIR, chairItemRenderer);
        MinecraftForge.EVENT_BUS.register(chairItemRenderer);
        registerBlockItemIcon(ModBlocks.SHRINE, "items/shrine");
        registerBlockItemIcon(ModBlocks.KEYBOARD, "blocks/keyboard");
        registerBlockItemIcon(ModBlocks.BOOKSHELF, "blocks/bookshelf");
        registerBlockItemIcon(ModBlocks.COMPUTER, "blocks/computer");
        registerBlockItemIcon(ModBlocks.GOMOKU, "items/gomoku");
        registerBlockItemIcon(ModBlocks.CCHESS, "items/cchess");
        registerBlockItemIcon(ModBlocks.WCHESS, "items/wchess");
        registerBlockItemIcon(ModBlocks.MAID_BED, "blocks/maid_bed");
        registerBlockItemIcon(ModBlocks.SCARECROW, "blocks/scarecrow");
        MinecraftForgeClient.registerItemRenderer(ModItems.PICNIC_BASKET, new PicnicBasketItemRenderer());
    }

    @Override
    public void postInit(FMLPostInitializationEvent event) {
        super.postInit(event);
        TouhouLittleMaid.EXTENSIONS.forEach(extension -> {
            extension.addAdditionMaidLayer(this.maidRenderer);
            extension.addHardcodeAnimation(AnimationManager.getInstance());
            extension.addMaidTips(this.maidTips);
        });
        var resources = (IReloadableResourceManager) Minecraft.getMinecraft()
            .getResourceManager();
        resources.registerReloadListener(manager -> MaidThumbnailCache.clear());
        resources.registerReloadListener(manager -> ConditionManager.clearEntityTags());
        resources.registerReloadListener(manager -> StaticGeoModelLoader.clearCache());
        resources.registerReloadListener(manager -> {
            com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry.reload();
            com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookLookupHandler.reload();
            com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookToastHandler.reload();
            com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection.clear();
            if (Minecraft.getMinecraft().currentScreen instanceof GuiBook gui) gui.resourceReload();
        });
        resources.registerReloadListener(EmojiResources.INSTANCE);
        resources.registerReloadListener(
            com.github.tartaricacid.touhoulittlemaid.client.resource.WineFoxPaintingTexture.INSTANCE);
        var renderer = new MaidBeaconItemRenderer();
        // GTNHLib registers its default item renderer when it reloads the blockstate model.
        resources.registerReloadListener(
            manager -> MinecraftForgeClient
                .registerItemRenderer(Item.getItemFromBlock(ModBlocks.MAID_BEACON), renderer));
        registerHeldModel(resources, ModItems.CAMERA, "camera", null);
        registerHeldModel(resources, ModItems.EXTINGUISHER, "extinguisher", null);
        registerHeldModel(resources, ModItems.HAKUREI_GOHEI, "hakurei_gohei", null);
        registerHeldModel(resources, ModItems.SANAE_GOHEI, "sanae_gohei", null);
        registerHeldModel(
            resources,
            Item.getItemFromBlock(ModBlocks.SNACK_CABINET),
            "snack_cabinet",
            new GeoBlockItemRenderer("blocks/snack_cabinet"));
    }

    private static void registerHeldModel(IReloadableResourceManager resources, Item item, String name,
        GeoBlockItemRenderer flatIcon) {
        HeldModelItemRenderer renderer = new HeldModelItemRenderer(name, flatIcon);
        resources.registerReloadListener(renderer);
        MinecraftForgeClient.registerItemRenderer(item, renderer);
    }

    @Override
    public void copyToClipboard(String text) {
        GuiScreen.setClipboardString(text);
    }

    @Override
    public void openBroomRiderInventory(int broomId) {
        Minecraft client = Minecraft.getMinecraft();
        var connection = client.getNetHandler();
        client.func_152344_a(() -> {
            EntityPlayer player = client.thePlayer;
            if (client.currentScreen == null && player != null
                && player.isEntityAlive()
                && connection != null
                && client.getNetHandler() == connection
                && player.ridingEntity instanceof EntityBroom broom
                && !broom.isDead
                && broom.getEntityId() == broomId) {
                connection.addToSendQueue(
                    new C16PacketClientStatus(C16PacketClientStatus.EnumState.OPEN_INVENTORY_ACHIEVEMENT));
                client.displayGuiScreen(new GuiInventory(player));
            }
        });
    }

    private static void registerBlockItemIcon(net.minecraft.block.Block block, String name) {
        Item item = Item.getItemFromBlock(block);
        if (item != null) {
            MinecraftForgeClient.registerItemRenderer(item, new GeoBlockItemRenderer(name));
        }
    }
}
