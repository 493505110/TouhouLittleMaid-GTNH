package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ItemModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Dedicated-server regression for upstream held-item-before-GUI interaction order. */
@Mod(
    modid = "tlm_maid_item_interaction_smoke",
    name = "Maid item interaction smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidItemInteractionSmoke {

    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) {
            return;
        }
        try {
            verifyInteractions();
            complete("PASS");
            System.out.println(
                "MAID_ITEM_INTERACTION_PASS callback=before-gui compass=write/clear/no-data creative=real-stack/count/durability/nbt switcher=survival-rebind/creative-bind/presets/placement fallback=gui");
        } catch (Throwable failure) {
            failure.printStackTrace();
            complete("FAIL");
            System.err.println("MAID_ITEM_INTERACTION_FAIL " + failure);
        }
    }

    private void verifyInteractions() {
        WorldServer world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.theChunkProviderServer.loadChunk(2, 2);
        for (int x = 32; x <= 39; x++) {
            for (int z = 32; z <= 39; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
            }
        }

        TrackingPlayer owner = player(world, "ItemInteractionOwner");
        EntityMaid maid = maid(world, owner, 33.5D, 33.5D);

        ItemStack bread = new ItemStack(Items.bread, 2);
        owner.inventory.setInventorySlotContents(0, bread);
        world.isRemote = true;
        try {
            // Minecraft only sends the follow-up use-item packet when interactWith returns false.
            require(owner.interactWith(maid), "client must consume owner interaction before bread use");
            require(owner.guiOpens == 0, "only the server opens the maid GUI");
            require(owner.getHeldItem() == bread && bread.stackSize == 2, "client leaves bread untouched");
        } finally {
            world.isRemote = false;
        }

        ItemInteractionProbe handled = new ItemInteractionProbe(true, false);
        owner.inventory.setInventorySlotContents(0, new ItemStack(handled));
        require(owner.interactWith(maid), "handled custom item consumes owner interaction");
        require(handled.calls == 1, "handled custom item callback runs once");
        require(owner.guiOpens == 0, "handled custom item prevents the maid GUI");

        ItemInteractionProbe declined = new ItemInteractionProbe(false, false);
        owner.inventory.setInventorySlotContents(0, new ItemStack(declined));
        require(owner.interactWith(maid), "declined custom item falls through to the maid GUI");
        require(declined.calls == 1, "declined custom item callback runs once");
        require(owner.guiOpens == 1, "declined custom item opens the maid GUI");

        owner.capabilities.isCreativeMode = true;
        ItemInteractionProbe creative = new ItemInteractionProbe(true, true);
        ItemStack creativeHeld = new ItemStack(creative, 2);
        creativeHeld.setItemDamage(6);
        owner.inventory.setInventorySlotContents(0, creativeHeld);
        require(owner.interactWith(maid), "creative owner item callback consumes interaction");
        require(
            creative.calls == 1 && creative.stack == creativeHeld,
            "creative item callback receives the real held stack");
        require(creativeHeld.stackSize == 2, "creative callback preserves the held stack count");
        require(creativeHeld.getItemDamage() == 6, "native damageItem does not damage a creative held stack");
        require(
            creativeHeld.getTagCompound()
                .getBoolean("CallbackNbt"),
            "creative callback keeps its NBT mutation");
        require(owner.guiOpens == 1, "creative handled item prevents the maid GUI");
        owner.capabilities.isCreativeMode = false;

        ItemInteractionProbe survival = new ItemInteractionProbe(true, true);
        ItemStack survivalHeld = new ItemStack(survival, 3);
        survivalHeld.setItemDamage(6);
        owner.inventory.setInventorySlotContents(0, survivalHeld);
        require(owner.interactWith(maid), "survival owner item callback consumes interaction");
        require(
            survival.calls == 1 && survival.stack == survivalHeld,
            "survival callback receives the real held stack once");
        require(
            survivalHeld.stackSize == 2 && survivalHeld.getItemDamage() == 10,
            "survival callback applies native consumption and durability loss");
        require(
            survivalHeld.getTagCompound()
                .getBoolean("CallbackNbt"),
            "survival callback keeps its NBT mutation");

        ItemStack compass = new ItemStack(ModItems.KAPPA_COMPASS);
        ItemKappaCompass.addPoint(ItemKappaCompass.WORK, 35, 80, 34, compass);
        ItemKappaCompass.addPoint(ItemKappaCompass.IDLE, 36, 80, 34, compass);
        ItemKappaCompass.addPoint(ItemKappaCompass.REST, 37, 80, 34, compass);
        ItemKappaCompass.addDimension(world.provider.dimensionId, compass);
        owner.inventory.setInventorySlotContents(0, compass);
        require(owner.interactWith(maid), "non-sneaking compass interaction is handled");
        require(maid.isScheduleConfigured(), "compass configures the maid schedule");
        require(maid.getScheduleDimension() == world.provider.dimensionId, "compass writes the schedule dimension");
        assertPoint(maid, ItemKappaCompass.WORK, 35, 80, 34);
        assertPoint(maid, ItemKappaCompass.IDLE, 36, 80, 34);
        assertPoint(maid, ItemKappaCompass.REST, 37, 80, 34);
        require(owner.guiOpens == 1, "non-sneaking compass prevents the maid GUI");

        owner.setSneaking(true);
        owner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.KAPPA_COMPASS));
        require(owner.interactWith(maid), "sneaking compass interaction is handled");
        require(
            !maid.isScheduleConfigured() && maid.getScheduleDimension() == world.provider.dimensionId,
            "sneaking compass resets configuration in the current dimension");
        assertPoint(maid, ItemKappaCompass.WORK, 35, 80, 34);
        assertPoint(maid, ItemKappaCompass.IDLE, 35, 80, 34);
        assertPoint(maid, ItemKappaCompass.REST, 35, 80, 34);
        require(owner.guiOpens == 1, "sneaking compass prevents sit toggle and GUI");

        owner.setSneaking(false);
        owner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.KAPPA_COMPASS));
        require(owner.interactWith(maid), "empty compass interaction is consumed");
        require(owner.guiOpens == 1, "empty compass reports its state without opening the GUI");

        verifySwitcherRebinding(world, owner, maid);
    }

    private static void verifySwitcherRebinding(WorldServer world, TrackingPlayer owner, EntityMaid maid) {
        require(world.setBlock(36, 80, 35, ModBlocks.MODEL_SWITCHER), "place source model switcher");
        TileEntityModelSwitcher source = (TileEntityModelSwitcher) world.getTileEntity(36, 80, 35);
        source.setUuid(UUID.randomUUID());
        source.setOwner(
            owner.getUniqueID()
                .toString());
        source.savePreset(0, new TileEntityModelSwitcher.Preset("touhou_little_maid:hakurei_reimu", "First", 1));
        source.savePreset(1, new TileEntityModelSwitcher.Preset("geckolib:hakurei_reimu", "Second", 3));
        require(world.setBlockToAir(36, 80, 35), "remove the configured switcher through native block removal");
        ItemStack rebind = null;
        for (Object object : world.loadedEntityList) {
            if (object instanceof EntityItem) {
                EntityItem item = (EntityItem) object;
                ItemStack dropped = item.getEntityItem();
                if (!item.isDead && dropped != null
                    && dropped.getItem() == Item.getItemFromBlock(ModBlocks.MODEL_SWITCHER)) {
                    require(rebind == null, "source switcher drops once");
                    rebind = dropped.copy();
                    item.setDead();
                }
            }
        }
        require(rebind != null && rebind.stackSize == 1, "configured switcher produces its saved item");
        rebind.setStackDisplayName("Rebound Switcher");
        NBTTagCompound root = rebind.getTagCompound();
        root.setString("RootSentinel", "root");
        NBTTagCompound storage = root.getCompoundTag("StorageData");
        storage.setString("StorageSentinel", "storage");
        NBTTagCompound settings = storage.getCompoundTag("ForgeData");
        settings.setString("SettingsSentinel", "settings");
        NBTTagCompound before = (NBTTagCompound) settings.copy();
        owner.inventory.setInventorySlotContents(0, rebind);
        require(owner.interactWith(maid), "survival native player interaction rebinds the saved switcher");
        require(
            maid.getUniqueID()
                .equals(ItemModelSwitcher.getBoundUuid(rebind)),
            "survival rebinding writes the maid UUID");
        before.setString(
            TileEntityModelSwitcher.ENTITY_UUID,
            maid.getUniqueID()
                .toString());
        require(
            before.equals(
                rebind.getTagCompound()
                    .getCompoundTag("StorageData")
                    .getCompoundTag("ForgeData")),
            "rebinding changes only UUID inside saved settings, keeping all presets and the selected index");
        require(
            "root".equals(root.getString("RootSentinel")) && "storage".equals(
                root.getCompoundTag("StorageData")
                    .getString("StorageSentinel"))
                && "Rebound Switcher".equals(rebind.getDisplayName()),
            "rebinding preserves root, storage and display NBT");
        require(
            rebind.stackSize == 1 && owner.guiOpens == 1,
            "survival rebinding consumes no item and opens no maid GUI");

        require(
            owner.theItemInWorldManager.activateBlockOrUseItem(owner, world, rebind, 37, 79, 35, 1, 0.5F, 1.0F, 0.5F),
            "native player block interaction places the rebound switcher");
        TileEntityModelSwitcher restored = (TileEntityModelSwitcher) world.getTileEntity(37, 80, 35);
        require(
            restored != null && restored.getPresets()
                .size() == 2 && restored.getIndex() == 1,
            "replaced block retains two presets and the selected second preset");
        require(
            "First".equals(
                restored.getPresets()
                    .get(0)
                    .name())
                && restored.getPresets()
                    .get(1)
                    .facing() == 3
                && maid.getUniqueID()
                    .equals(restored.getUuid()),
            "replaced block retains names, facing and new binding");

        owner.capabilities.isCreativeMode = true;
        ItemStack creative = new ItemStack(ModBlocks.MODEL_SWITCHER);
        creative.setTagCompound(new NBTTagCompound());
        creative.getTagCompound()
            .setString("CreativeSentinel", "kept");
        owner.inventory.setInventorySlotContents(0, creative);
        require(owner.interactWith(maid), "creative native player interaction binds a new switcher");
        require(
            owner.getHeldItem() == creative && maid.getUniqueID()
                .equals(ItemModelSwitcher.getBoundUuid(creative)),
            "creative binding updates the real held item");
        require(
            creative.stackSize == 1 && "kept".equals(
                creative.getTagCompound()
                    .getString("CreativeSentinel")),
            "creative binding retains item count and unrelated NBT");
        require(owner.guiOpens == 1, "creative binding prevents the maid GUI");
        owner.capabilities.isCreativeMode = false;
    }

    private static void assertPoint(EntityMaid maid, String type, int x, int y, int z) {
        int[] point = maid.getSchedulePoint(type);
        require(point != null && point[0] == x && point[1] == y && point[2] == z, type + " schedule point");
    }

    private static EntityMaid maid(WorldServer world, EntityPlayerMP owner, double x, double z) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x, 80.0D, z);
        maid.setMaidOwner(owner);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        require(world.spawnEntityInWorld(maid), "spawn test maid");
        return maid;
    }

    private static TrackingPlayer player(WorldServer world, String name) {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer player = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(world));
        player.setPosition(33.5D, 80.0D, 32.5D);
        player.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            server,
            new NetworkManager(false),
            player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(player), "register synthetic player in its world");
        return player;
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write item interaction smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class ItemInteractionProbe extends Item {

        private final boolean handled;
        private final boolean consume;
        private int calls;
        private ItemStack stack;

        private ItemInteractionProbe(boolean handled, boolean consume) {
            this.handled = handled;
            this.consume = consume;
            setMaxDamage(40);
        }

        @Override
        public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
            ++this.calls;
            this.stack = stack;
            if (this.consume) {
                --stack.stackSize;
                stack.damageItem(4, player);
                if (!stack.hasTagCompound()) {
                    stack.setTagCompound(new NBTTagCompound());
                }
                stack.getTagCompound()
                    .setBoolean("CallbackNbt", true);
            }
            return this.handled;
        }
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager itemInWorldManager) {
            super(server, world, profile, itemInWorldManager);
        }

        @Override
        public void openGui(Object mod, int modGuiId, World world, int x, int y, int z) {
            ++guiOpens;
        }
    }
}
