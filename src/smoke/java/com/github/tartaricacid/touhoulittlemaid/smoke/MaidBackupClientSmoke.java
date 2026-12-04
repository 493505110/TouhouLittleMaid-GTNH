package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.event.ClickEvent;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.world.backups.MaidBackupsManager;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Real chat links, C01 commands, inventory delivery and C08 photo recovery on a survival client. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_backup_client_smoke",
    name = "Maid backup client smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBackupClientSmoke {

    private static final int X = 32;
    private static final int Y = 80;
    private static final int Z = 32;
    private static final String NAME = "backup-click-network";
    private final List<String> observations = new ArrayList<>();
    private volatile Throwable serverFailure;
    private volatile boolean ready;
    private volatile boolean rejected;
    private volatile boolean removeOriginal;
    private volatile boolean originalRemoved;
    private volatile boolean restored;
    private volatile boolean done;
    private volatile int restoredEntityId = -1;
    private volatile UUID maidId;
    private volatile UUID ownerId;
    private volatile String file;
    private volatile String ownerName;
    private EntityMaid original;
    private EntityPlayerMP owner;
    private WorldServer world;
    private NBTTagCompound deliveredPhoto;
    private NBTTagCompound clientPhoto;
    private int serverTicks;
    private int firstUseTick = -1;
    private int blockUses;
    private int commands;
    private int ticks;
    private int stage;
    private int stageTick;
    private int photoSlot = -1;
    private String pendingChatCommand;
    private int chatTargetX;
    private int chatTargetY;
    private int chatWarpTick;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void command(CommandEvent event) {
        if (!(event.sender instanceof EntityPlayerMP player) || player != owner
            || !"tlm".equals(event.command.getCommandName())) return;
        String[] args = event.parameters;
        if (args.length < 3 || !"backup".equals(args[0]) || !"get".equals(args[1])) return;
        require(args[2].equals(ownerName), "network command targets the actual logged-in owner");
        require(args.length == commands + 3, "chat command chain advances from list to maid to file");
        if (args.length >= 4) require(args[3].equals(maidId.toString()), "maid link targets the saved UUID");
        if (args.length == 5) require(args[4].equals(file), "file link targets the actual saved snapshot");
        commands++;
        record("COMMAND_NETWORK PASS arguments=" + args.length + " sender=" + ownerName);
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent event) {
        if (event.world.isRemote || event.entityPlayer != owner
            || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        if (event.x != X + 2 || event.y != Y - 1 || event.z != Z) return;
        require(event.face == 1, "photo controller sends an upward block placement");
        ItemStack held = owner.getHeldItem();
        require(
            held != null && held.getItem() == ModItems.PHOTO && held.stackSize == 1,
            "C08 reaches the server with the real photo");
        if (deliveredPhoto == null) deliveredPhoto = (NBTTagCompound) held.getTagCompound()
            .copy();
        require(deliveredPhoto.equals(held.getTagCompound()), "both C08 attempts use the same delivered photo data");
        blockUses++;
        require(blockUses <= 2, "exactly two native block-use attempts are sent");
        if (blockUses == 1) firstUseTick = serverTicks;
        record("BLOCK_USE_NETWORK PASS attempt=" + blockUses + " originalAlive=" + !original.isDead);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            serverTicks++;
            MinecraftServer server = MinecraftServer.getServer();
            if (server == null || server.worldServerForDimension(0) == null) return;
            if (!ready) {
                world = server.worldServerForDimension(0);
                if (world.playerEntities.isEmpty()) return;
                owner = (EntityPlayerMP) world.playerEntities.get(0);
                prepare(server);
                return;
            }
            if (blockUses == 1 && !rejected && serverTicks - firstUseTick >= 5) {
                require(
                    !original.isDead && liveCount() == 1,
                    "duplicate UUID attempt leaves only the original maid alive");
                require(photoCount(owner) == 1, "rejected duplicate retains the survival photo");
                rejected = true;
                record("DUPLICATE_UUID_REJECTED PASS photos=1 liveUuidCount=1");
            }
            if (removeOriginal && !originalRemoved) {
                require(rejected, "original removal follows the verified network rejection");
                original.setDead();
                world.removeEntity(original);
                require(liveCount() == 0, "original really leaves the world before recovery");
                originalRemoved = true;
                record("ORIGINAL_REMOVED PASS uuid=" + maidId);
            }
            if (blockUses == 2 && !restored) {
                EntityMaid result = findRestored();
                if (result == null) return;
                require(
                    result != original && liveCount() == 1,
                    "recovery spawns one new entity with the original UUID");
                checkServerSnapshot(result);
                require(
                    photoCount(owner) == 0 && !owner.capabilities.isCreativeMode,
                    "survival recovery consumes exactly one photo");
                require(commands == 3 && blockUses == 2, "full client command and placement chains reached the server");
                restoredEntityId = result.getEntityId();
                restored = true;
                record(
                    "RESTORED_SERVER PASS uuid=" + maidId + " owner=" + ownerId + " photos=0 commands=3 blockUses=2");
            }
        } catch (Throwable failure) {
            serverFailure = failure;
        }
    }

    private void prepare(MinecraftServer server) {
        GeneralConfig.maidBackupIntervalSeconds = Integer.MAX_VALUE;
        GeneralConfig.maidBackupMaxCount = 3;
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000L);
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) world.theChunkProviderServer.loadChunk(x, z);
        for (int x = X - 8; x <= X + 8; x++) for (int z = Z - 8; z <= Z + 8; z++) {
            world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 3; y++) world.setBlock(x, y, z, Blocks.air);
        }
        owner.setGameType(WorldSettings.GameType.SURVIVAL);
        owner.setHealth(owner.getMaxHealth());
        owner.getFoodStats()
            .setFoodLevel(20);
        server.getConfigurationManager()
            .func_152605_a(owner.getGameProfile());
        require(owner.canCommandSenderUseCommand(2, "tlm"), "real survival player has backup command permission");
        for (int slot = 0; slot < owner.inventory.getSizeInventory(); slot++)
            owner.inventory.setInventorySlotContents(slot, null);
        owner.inventory.currentItem = 0;
        owner.playerNetServerHandler.setPlayerLocation(X + 0.5D, Y, Z + 2.5D, 0.0F, 0.0F);
        owner.sendContainerToPlayer(owner.inventoryContainer);
        ownerId = owner.getUniqueID();
        ownerName = owner.getCommandSenderName();
        original = new EntityMaid(world);
        original.setPosition(X - 4.5D, Y, Z + 0.5D);
        original.setMaidOwner(owner);
        original.setCustomNameTag(NAME);
        original.setSitting(true);
        original.setPickupEnabled(false);
        original.setExperience(4321);
        original.setFavorability(123);
        original.setHealth(13.0F);
        original.setMaidBackpackId("big_backpack");
        original.getEntityData()
            .setString("BackupClientMarker", "saved-over-network");
        original.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        original.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.stick, 7));
        original.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.iron_helmet));
        ItemStack stored = new ItemStack(Items.diamond, 3);
        stored.setStackDisplayName("backup-client-storage");
        stored.getTagCompound()
            .setInteger("BackupRevision", 42);
        original.getMaidInventory()
            .setInventorySlotContents(6, stored);
        original.forceSpawn = true;
        require(world.spawnEntityInWorld(original), "spawn the living original maid before backing it up");
        maidId = original.getUniqueID();
        MaidBackupsManager.save(original);
        MaidBackupsManager.awaitPendingWrites();
        List<String> files = MaidBackupsManager.getMaidBackupFiles(world, ownerId, maidId);
        require(files.size() == 1, "one real backup snapshot is available to the chat command");
        file = files.get(0);
        // Distinguish restored saved data from the original's current mutable state.
        original.setExperience(1);
        original.getEntityData()
            .setString("BackupClientMarker", "changed-after-backup");
        original.getMaidInventory()
            .setInventorySlotContents(6, new ItemStack(Items.coal));
        ready = true;
        record("PREPARED PASS survival=true permission=2 uuid=" + maidId + " file=" + file);
    }

    private void checkServerSnapshot(EntityMaid result) {
        require(
            ownerId.toString()
                .equals(result.func_152113_b()) && result.isTamed(),
            "restored owner UUID matches the logged-in owner");
        require(
            NAME.equals(result.getCustomNameTag()) && result.isSitting(),
            "stored name and sitting state survive recovery");
        require(
            result.getExperience() == 4321 && result.getFavorability() == 123,
            "saved experience and favorability replace later mutations");
        require(
            "saved-over-network".equals(
                result.getEntityData()
                    .getString("BackupClientMarker")),
            "saved extension NBT survives chat/photo recovery");
        require(
            result.getItemInHand(MaidInventory.MAIN_HAND)
                .getItem() == Items.iron_sword,
            "saved main-hand equipment restored");
        require(
            result.getItemInHand(MaidInventory.OFF_HAND).stackSize == 7 && result.getEquipmentInSlot(4)
                .getItem() == Items.iron_helmet,
            "saved off-hand and armor restored");
        ItemStack cargo = result.getMaidInventory()
            .getStackInSlot(6);
        require(
            cargo != null && cargo.getItem() == Items.diamond
                && cargo.stackSize == 3
                && cargo.getTagCompound()
                    .getInteger("BackupRevision") == 42,
            "saved inventory and item NBT restored");
        require(
            result.getDistanceSq(X + 2.5D, Y, Z + 0.5D) < 0.01D,
            "photo restores onto the clicked block rather than the saved position");
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            mc.gameSettings.chatLinks = true;
            mc.gameSettings.chatScale = 1.0F;
            mc.gameSettings.chatWidth = 1.0F;
            mc.gameSettings.chatHeightFocused = 1.0F;
            if (ticks == 40) mc.launchIntegratedServer(
                "MaidBackupClient-" + System.currentTimeMillis(),
                "Maid backup client",
                new WorldSettings(0L, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT).enableCommands());
            if (serverFailure != null) throw new AssertionError("server backup client fixture", serverFailure);
            require(ticks < 12000, "backup client operation chain completes before timeout; stage=" + stage);
            if (!ready || mc.thePlayer == null || mc.theWorld == null) return;
            if (stage == 0) {
                mc.displayGuiScreen(new GuiChat());
                ((GuiChat) mc.currentScreen).func_146403_a("/tlm backup get " + ownerName);
                advance(1);
                return;
            }
            if (stage == 1 && clickCommand(mc, "/tlm backup get " + ownerName + " " + maidId, "backup-maid-list.png")) {
                advance(2);
                return;
            }
            if (stage == 2 && clickCommand(
                mc,
                "/tlm backup get " + ownerName + " " + maidId + " " + file,
                "backup-file-list.png")) {
                advance(3);
                return;
            }
            if (stage == 3) {
                photoSlot = photoSlot(mc);
                if (photoSlot < 0) return;
                ItemStack photo = mc.thePlayer.inventory.getStackInSlot(photoSlot);
                require(
                    photo.stackSize == 1 && AbstractStoreMaidItem.hasMaidData(photo),
                    "photo and complete maid NBT arrive over the inventory network");
                NBTTagCompound data = AbstractStoreMaidItem.getMaidData(photo);
                require(
                    data.getLong("UUIDMost") == maidId.getMostSignificantBits()
                        && data.getLong("UUIDLeast") == maidId.getLeastSignificantBits(),
                    "received photo contains the backup UUID");
                require(
                    ownerId.toString()
                        .equals(data.getString("OwnerUUID")) && data.getInteger("MaidExperience") == 4321,
                    "received photo contains saved owner and experience");
                clientPhoto = (NBTTagCompound) photo.getTagCompound()
                    .copy();
                mc.thePlayer.inventory.currentItem = photoSlot;
                mc.displayGuiScreen(null);
                advance(4);
                record("PHOTO_NETWORK_DELIVERY PASS count=1 savedUuid=true");
                return;
            }
            if (stage == 4 && ticks - stageTick >= 5) {
                clickPhoto(mc);
                advance(5);
                return;
            }
            if (stage == 5 && rejected) {
                ItemStack photo = mc.thePlayer.inventory.getStackInSlot(photoSlot);
                require(
                    photo != null && photo.stackSize == 1 && clientPhoto.equals(photo.getTagCompound()),
                    "duplicate rejection retains the same client photo");
                removeOriginal = true;
                advance(6);
                return;
            }
            if (stage == 6 && originalRemoved && !clientHasOriginal(mc) && ticks - stageTick >= 5) {
                clickPhoto(mc);
                advance(7);
                return;
            }
            if (stage == 7 && restored) {
                Object value = mc.theWorld.getEntityByID(restoredEntityId);
                if (!(value instanceof EntityMaid result)) return;
                if (!ownerId.toString()
                    .equals(result.func_152113_b()) || result.getEquipmentInSlot(4) == null
                    || result.getItemInHand(MaidInventory.OFF_HAND) == null) return;
                require(
                    result.getUniqueID()
                        .equals(maidId) && NAME.equals(result.getCustomNameTag()),
                    "restored UUID and custom name synchronize to the real client");
                require(
                    result.getItemInHand(MaidInventory.MAIN_HAND)
                        .getItem() == Items.iron_sword
                        && result.getEquipmentInSlot(4)
                            .getItem() == Items.iron_helmet
                        && result.getItemInHand(MaidInventory.OFF_HAND).stackSize == 7,
                    "restored equipment synchronizes to the client");
                if (photoSlot(mc) >= 0) return;
                require(
                    !mc.thePlayer.capabilities.isCreativeMode,
                    "client remains in survival for single-photo consumption");
                screenshot(mc, "backup-restored-client.png");
                record("CLIENT_SYNC PASS uuid=true owner=true equipment=true photos=0 survival=true");
                record("PASS commands=3 mouseRunCommandLinks=2 blockUses=2 savedSnapshot=true duplicateRejected=true");
                Files.write(Paths.get("observations-client.txt"), observations, StandardCharsets.UTF_8);
                Files.write(Paths.get("result-client.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                done = true;
                mc.shutdown();
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            record("FAIL stage=" + stage + " " + failure);
            try {
                Files.write(Paths.get("observations-client.txt"), observations, StandardCharsets.UTF_8);
                Files.write(Paths.get("result-client.txt"), "FAIL".getBytes(StandardCharsets.UTF_8));
            } catch (Exception outputFailure) {
                outputFailure.printStackTrace();
            }
            done = true;
            mc.shutdown();
        }
    }

    private boolean clickCommand(Minecraft mc, String command, String capture) throws Exception {
        if (!(mc.currentScreen instanceof GuiChat)) mc.displayGuiScreen(new GuiChat());
        if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) return false;
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        if (command.equals(this.pendingChatCommand)) {
            // lwjgl3ify queues the native warp on the SDL main thread; observe it on a later client tick.
            if (ticks <= this.chatWarpTick) return false;
            int actualX = Mouse.getX();
            int actualY = Mouse.getY();
            IChatComponent actual = mc.ingameGUI.getChatGUI()
                .func_146236_a(actualX, actualY);
            if (!matches(actual, command)) {
                require(
                    ticks - this.chatWarpTick < 100,
                    "actual LWJGL mouse position reaches the intended RUN_COMMAND link: expected=" + this.chatTargetX
                        + ","
                        + this.chatTargetY
                        + " actual="
                        + actualX
                        + ","
                        + actualY);
                return false;
            }
            screenshot(mc, capture);
            Method click = GuiChat.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
            click.setAccessible(true);
            click.invoke(mc.currentScreen, actualX / scale, (mc.displayHeight - actualY) / scale, 0);
            this.pendingChatCommand = null;
            record("CHAT_MOUSE_RUN_COMMAND PASS command=" + command + " mouse=" + actualX + "," + actualY);
            return true;
        }
        for (int y = 28 * scale; y < Math.min(mc.displayHeight - 8, 320 * scale); y += 3) {
            for (int x = 4 * scale; x < Math.min(mc.displayWidth - 8, 320 * scale); x += 3 * scale) {
                IChatComponent component = mc.ingameGUI.getChatGUI()
                    .func_146236_a(x, y);
                if (!matches(component, command)) continue;
                this.pendingChatCommand = command;
                this.chatTargetX = x;
                this.chatTargetY = y;
                this.chatWarpTick = ticks;
                // Verified lwjgl3ify 3.0.42 forwards this coordinate to SDL_WarpMouseInWindow (top origin).
                Mouse.setCursorPosition(x, mc.displayHeight - y);
                return false;
            }
        }
        return false;
    }

    private static boolean matches(IChatComponent component, String command) {
        ClickEvent click = component == null ? null
            : component.getChatStyle()
                .getChatClickEvent();
        return click != null && click.getAction() == ClickEvent.Action.RUN_COMMAND && command.equals(click.getValue());
    }

    private void clickPhoto(Minecraft mc) {
        require(
            mc.theWorld.getBlock(X + 2, Y - 1, Z) == Blocks.stone && mc.theWorld.isAirBlock(X + 2, Y, Z)
                && mc.theWorld.isAirBlock(X + 2, Y + 1, Z),
            "actual target block is loaded and its two-block spawn volume is clear");
        require(
            mc.thePlayer.getDistanceSq(X + 2.5D, Y, Z + 0.5D) < 20.0D,
            "real player is within server block-use reach");
        ItemStack held = mc.thePlayer.getHeldItem();
        require(
            held != null && held.getItem() == ModItems.PHOTO && clientPhoto.equals(held.getTagCompound()),
            "controller uses the original delivered photo");
        mc.playerController.onPlayerRightClick(
            mc.thePlayer,
            mc.theWorld,
            held,
            X + 2,
            Y - 1,
            Z,
            1,
            Vec3.createVectorHelper(X + 2.5D, Y, Z + 0.5D));
        record("CLIENT_CONTROLLER_USE sentC08=true stage=" + stage);
    }

    private int liveCount() {
        int count = 0;
        for (Object value : world.loadedEntityList) if (value instanceof EntityMaid maid && !maid.isDead
            && maid.getUniqueID()
                .equals(maidId))
            count++;
        return count;
    }

    private EntityMaid findRestored() {
        for (Object value : world.loadedEntityList) if (value instanceof EntityMaid maid && !maid.isDead
            && maid.getUniqueID()
                .equals(maidId))
            return maid;
        return null;
    }

    private boolean clientHasOriginal(Minecraft mc) {
        for (Object value : mc.theWorld.loadedEntityList) if (value instanceof EntityMaid maid && !maid.isDead
            && maid.getUniqueID()
                .equals(maidId))
            return true;
        return false;
    }

    private static int photoCount(EntityPlayerMP player) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory)
            if (stack != null && stack.getItem() == ModItems.PHOTO) count += stack.stackSize;
        return count;
    }

    private static int photoSlot(Minecraft mc) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == ModItems.PHOTO && stack.stackSize > 0) return slot;
        }
        return -1;
    }

    private void advance(int next) {
        stage = next;
        stageTick = ticks;
    }

    private static void screenshot(Minecraft mc, String name) {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private synchronized void record(String value) {
        observations.add(value);
        System.out.println("MAID_BACKUP_CLIENT " + value);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
