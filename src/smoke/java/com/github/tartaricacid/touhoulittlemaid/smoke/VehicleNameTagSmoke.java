package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.item.AbstractEntityFromItem;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual player entity-interaction routing exercises non-living vehicle name tags. */
@Mod(
    modid = "tlm_vehicle_name_tag_smoke",
    name = "Vehicle name-tag smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class VehicleNameTagSmoke {

    private WorldServer world;
    private CapturePlayer player;
    private AbstractEntityFromItem target;
    private int ticks, checks, scenarios, interactions;
    private boolean done, cancel;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void interact(EntityInteractEvent event) {
        if (event.entityPlayer != player || event.target != target) return;
        ++interactions;
        if (cancel) event.setCanceled(true);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            MinecraftServer server = MinecraftServer.getServer();
            world = server.worldServerForDimension(0);
            world.theChunkProviderServer.loadChunk(4, 4);
            player = new CapturePlayer(server, world);
            player.setPosition(70.5D, 90, 70.5D);
            for (boolean broom : new boolean[] { false, true }) {
                rename(broom, false, 2);
                rename(broom, true, 2);
                rename(broom, false, 1);
                blank(broom);
                mounted(broom);
                dead(broom);
                canceled(broom);
                occupied(broom);
            }
            carriedBroom();
            alreadyRidingBroom();
            transferBroom();
            passengerBroomBlank();
            require(scenarios == 20, "all vehicle interaction cases ran");
            System.out.println(
                "VEHICLE_NAME_TAG_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativePlayerInteract=true vehicles=chair/broom survival/creative/last/blank/dead/cancel/mount/nbt/drop=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("VEHICLE_NAME_TAG_FAIL " + failure);
            finish("FAIL");
        }
    }

    private ItemStack prepare(boolean broom, boolean creative, int count, boolean named) {
        if (player.ridingEntity != null) player.mountEntity(null);
        if (target != null) {
            if (target.riddenByEntity != null) target.riddenByEntity.mountEntity(null);
            if (target.ridingEntity != null) target.mountEntity(null);
            world.removeEntity(target);
        }
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.setSneaking(true);
        player.opened = 0;
        interactions = 0;
        cancel = false;
        target = broom ? new EntityBroom(world) : new EntityChair(world);
        target.setPosition(72.5D, 90, 70.5D);
        if (target instanceof EntityChair) ((EntityChair) target).setOwner(
            player.getUniqueID()
                .toString());
        require(world.spawnEntityInWorld(target), "registered vehicle joins actual world");
        ItemStack stack = new ItemStack(Items.name_tag, count);
        NBTTagCompound extra = new NBTTagCompound();
        extra.setString("Unrelated", "keep-vehicle-tag");
        stack.setTagCompound(extra);
        if (named) stack.setStackDisplayName("Tagged vehicle \u00a7b71");
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, stack);
        return stack;
    }

    private boolean use() {
        int before = interactions;
        boolean result = player.interactWith(target);
        require(interactions == before + 1, "real player posts native EntityInteractEvent");
        return result;
    }

    private void rename(boolean broom, boolean creative, int count) {
        ItemStack stack = prepare(broom, creative, count, true);
        NBTTagCompound source = (NBTTagCompound) stack.getTagCompound()
            .copy();
        require(use(), "named tag consumes vehicle interaction");
        require(
            stack.getDisplayName()
                .equals(target.getCustomName()),
            "named tag sets the actual vehicle name");
        require(stack.stackSize == (creative ? count : count - 1), "native player restores creative tag count");
        require(source.equals(stack.getTagCompound()), "renaming preserves source name and unrelated NBT");
        require(
            player.getHeldItem() == (count == 1 && !creative ? null : stack),
            "native player clears only spent last tag");
        require(player.opened == 0 && player.ridingEntity == null, "renaming precedes chair GUI and mounting");
        NBTTagCompound saved = new NBTTagCompound();
        target.writeToNBT(saved);
        AbstractEntityFromItem loaded = broom ? new EntityBroom(world) : new EntityChair(world);
        loaded.readFromNBT(saved);
        require(
            stack.getDisplayName()
                .equals(loaded.getCustomName()),
            "tagged vehicle name survives native entity NBT");
        require(
            stack.getDisplayName()
                .equals(
                    loaded.getPickedResult(null)
                        .getDisplayName()),
            "recovery item keeps renamed name");
        String name = target.getCustomName();
        require(
            target.attackEntityFrom(DamageSource.causePlayerDamage(player), 1),
            "native sneak attack recovers tagged vehicle");
        require(target.isDead, "recovery removes actual vehicle");
        List<?> drops = world
            .getEntitiesWithinAABB(EntityItem.class, AxisAlignedBB.getBoundingBox(70, 88, 68, 75, 93, 73));
        int found = 0;
        for (Object entry : drops) {
            EntityItem item = (EntityItem) entry;
            if (!item.isDead && name.equals(
                item.getEntityItem()
                    .getDisplayName())) {
                ++found;
                item.setDead();
            }
        }
        require(found == 1, "actual recovery emits exactly one named vehicle item");
        scenario("rename broom=" + broom + " creative=" + creative + " count=" + count);
    }

    private void blank(boolean broom) {
        ItemStack stack = prepare(broom, false, 2, false);
        require(use() == !broom, "blank tag follows existing GUI/pass branch");
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "blank tag does not mutate vehicle or quantity");
        require(player.opened == (broom ? 0 : 1), "blank chair tag opens configuration fallback");
        scenario("blank broom=" + broom);
    }

    private void mounted(boolean broom) {
        ItemStack stack = prepare(broom, false, 2, true);
        player.setSneaking(false);
        require(use(), "normal vehicle click is handled");
        require(player.ridingEntity == target, "non-sneaking mount takes priority over named tag");
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "mount leaves name tag untouched");
        require(player.opened == 0, "mount does not open chair GUI");
        scenario("mount broom=" + broom);
    }

    private void dead(boolean broom) {
        ItemStack stack = prepare(broom, false, 2, true);
        target.setDead();
        require(use(), "named tag still consumes dead target interaction per upstream");
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "dead target receives no name or quantity change");
        require(player.opened == 0, "named dead chair does not fall through to GUI");
        scenario("dead broom=" + broom);
    }

    private void canceled(boolean broom) {
        ItemStack stack = prepare(broom, false, 2, true);
        cancel = true;
        require(!use(), "native Forge entity interaction cancellation blocks naming");
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "cancellation preserves tag and name");
        require(player.opened == 0, "cancellation blocks GUI too");
        scenario("cancel broom=" + broom);
    }

    private void occupied(boolean broom) {
        ItemStack stack = prepare(broom, false, 2, true);
        player.setSneaking(false);
        CapturePlayer rider = new CapturePlayer(MinecraftServer.getServer(), world);
        rider.mountEntity(target);
        require(use(), "named tag handles player-controlled broom fallback");
        if (broom) {
            require(
                stack.stackSize == 1 && stack.getDisplayName()
                    .equals(target.getCustomName()),
                "broom fallback applies named tag");
        } else {
            require(
                stack.stackSize == 2 && target.getCustomName()
                    .isEmpty(),
                "ordinary chair click keeps mount-only semantics");
        }
        require(
            target.riddenByEntity == rider && player.ridingEntity == null && player.opened == 0,
            "existing controlling player retained without GUI");
        rider.mountEntity(null);
        scenario("controlled broom=" + broom);
    }

    private void carriedBroom() {
        ItemStack stack = prepare(true, false, 2, true);
        player.setSneaking(false);
        EntityBroom carrier = new EntityBroom(world);
        target.mountEntity(carrier);
        require(use(), "passenger broom delegates named tag interaction");
        require(
            stack.stackSize == 1 && stack.getDisplayName()
                .equals(target.getCustomName()),
            "passenger broom is renamed");
        require(
            target.ridingEntity == carrier && player.ridingEntity == null,
            "renaming passenger broom does not mount it");
        target.mountEntity(null);
        scenario("passenger broom");
    }

    private void alreadyRidingBroom() {
        ItemStack stack = prepare(true, false, 2, true);
        player.setSneaking(false);
        EntityBroom carrier = new EntityBroom(world);
        player.mountEntity(carrier);
        use();
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "already-riding player does not enter upstream item fallback on empty broom");
        player.mountEntity(null);
        scenario("riding player no item fallback");
    }

    private void transferBroom() {
        ItemStack stack = prepare(true, false, 2, true);
        player.setSneaking(false);
        EntityBroom original = new EntityBroom(world);
        original.setPosition(71.5D, 90, 70.5D);
        require(world.spawnEntityInWorld(original), "old vehicle joins world before transfer");
        player.mountEntity(original);
        require(
            player.ridingEntity == original && original.riddenByEntity == player,
            "old native mount is established");
        require(use(), "normal click transfers mounted player to empty broom");
        require(
            player.ridingEntity == target && target.riddenByEntity == player,
            "new native broom mount replaces old ride");
        require(original.riddenByEntity == null, "native transfer detaches old vehicle rider");
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "transfer keeps named tag untouched");
        player.mountEntity(null);
        world.removeEntity(original);
        scenario("native broom transfer");
    }

    private void passengerBroomBlank() {
        ItemStack stack = prepare(true, false, 2, false);
        player.setSneaking(false);
        EntityBroom carrier = new EntityBroom(world);
        target.mountEntity(carrier);
        require(!use(), "passenger broom with blank tag retains upstream pass result");
        require(
            player.ridingEntity == null && target.ridingEntity == carrier,
            "passenger broom is never mounted through normal click");
        require(
            stack.stackSize == 2 && target.getCustomName()
                .isEmpty(),
            "passenger broom blank tag stays unchanged");
        target.mountEntity(null);
        scenario("passenger broom blank");
    }

    private void scenario(String name) {
        ++scenarios;
        System.out.println("VEHICLE_NAME_TAG_CASE " + name + " PASS");
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++checks;
    }

    private void finish(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            failure.printStackTrace();
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class CapturePlayer extends EntityPlayerMP {

        private int opened;

        private CapturePlayer(MinecraftServer server, WorldServer world) {
            super(server, world, new GameProfile(UUID.randomUUID(), "VehicleNameTags"), new ItemInWorldManager(world));
            playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), this) {

                @Override
                public void sendPacket(Packet packet) {}
            };
        }

        @Override
        public void openGui(Object mod, int id, World world, int x, int y, int z) {
            ++opened;
        }
    }
}
