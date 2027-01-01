// MIT. Use only on a fresh isolated instance, first write with the old jar, then read with the candidate.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidExtinguish;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.task.TaskDanmakuAttack;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(modid = "tlm_pack_boundary", version = "1", dependencies = "required-after:touhou_little_maid")
public final class MaidPackBoundarySmoke {

    private final String phase = System.getProperty("tlm.phase", "");
    private int frames, ticks, sounds;
    private volatile boolean done, synced;
    private volatile int broomId = -1, maidId;
    private EntityMaid maid;
    private EntityBroom broom;
    private int x, y, z;
    private ItemStack chisel;
    private volatile boolean ready, sent;
    private int deadline;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (phase.equals("write") || phase.equals("read")) FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        mc.gameSettings.pauseOnLostFocus = false;
        if (++frames == 60) mc.launchIntegratedServer(
            "BoundaryClean",
            "BoundaryClean",
            new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
        if (broomId >= 0 && mc.theWorld != null
            && mc.theWorld.getEntityByID(broomId) instanceof EntityBroom b
            && b.getMaidPassenger() != null
            && b.getMaidPassenger().ridingEntity instanceof EntityBroomSeat seat
            && seat.getBroom() == b
            && b.getMaidPassenger()
                .getEntityId() == maidId)
            synced = true;
        if (ready && !sent
            && mc.thePlayer != null
            && mc.thePlayer.getHeldItem() != null
            && mc.thePlayer.getHeldItem()
                .getItem() == ModItems.CHISEL
            && mc.theWorld.getBlock(x, y, z) == Blocks.clay) {
            sent = true;
            mc.thePlayer.sendQueue.addToSendQueue(
                new C08PacketPlayerBlockPlacement(x, y, z, 1, mc.thePlayer.getHeldItem(), 0.5F, 1, 0.5F));
        }
        if (done || frames > 5000) {
            if (mc.theWorld != null && mc.thePlayer != null) {
                mc.theWorld.sendQuittingDisconnectingPacket();
                mc.loadWorld(null);
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiMainMenu());
            }
            mc.shutdown();
        }
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        WorldServer w = MinecraftServer.getServer()
            .worldServerForDimension(0);
        if (w.playerEntities.isEmpty() || ++ticks < 60) return;
        EntityPlayer p = (EntityPlayer) w.playerEntities.get(0);
        try {
            if (phase.equals("write")) {
                if (ticks == 60) write(w, p);
                if (ticks < 100) return;
                check(find(w, EntityChair.class).posY == y && find(w, EntityBroom.class).posY == y, "settled mounts");
                check(find(w, EntityChair.class).isNoGravity(), "floating chair data");
            } else if (ready) {
                if (!sent || w.getBlock(x, y, z) == Blocks.clay) {
                    check(
                        ticks < deadline,
                        "chisel packet sent=" + sent
                            + " held="
                            + p.getHeldItem()
                            + " off="
                            + p.inventory
                                .getStackInSlot(BackhandCompat.isLoaded() ? BackhandCompat.getOffhandSlot(p) : 1));
                    return;
                }
                check(
                    w.getBlock(x, y, z) == com.github.tartaricacid.touhoulittlemaid.block.ModBlocks.STATUE
                        && chisel.stackSize == 0
                        && p.getHeldItem() == null,
                    "chisel break " + chisel + " held=" + p.getHeldItem() + " block=" + w.getBlock(x, y, z));
                System.out.println("PACK_CHISEL_PASS");
            } else if (ticks < 62) {
                if (ticks == 60) {
                    p.inventory.mainInventory[p.inventory.currentItem] = null;
                    ((EntityPlayerMP) p).setGameType(WorldSettings.GameType.SURVIVAL);
                } else {
                    System.out.println(
                        "PACK_EMPTY_ATTACK " + p.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                            .getAttributeValue());
                    p.inventory.mainInventory[p.inventory.currentItem] = new ItemStack(Items.iron_sword);
                }
                return;
            } else if (ticks == 62) {
                read(w, p);
                return;
            } else {
                if (ticks == 65) {
                    maid.setPosition(broom.posX, broom.posY, broom.posZ);
                    check(
                        maid.getNavigator()
                            .tryMoveToXYZ(broom.posX + 4, broom.posY, broom.posZ, 1),
                        "boarding path");
                }
                check(ticks < 400, "seat sync timeout");
                if (ticks <= 65 || !synced) return;
                check(
                    broom.getMaidPassenger() == maid && maid.getNavigator()
                        .noPath(),
                    "board clears path");
                System.out.println("PACK_SEAT_PASS");
                tools(w, (EntityPlayerMP) p);
                return;
            }
            System.out.println("PACK_BOUNDARY_PASS " + phase);
            done = true;
        } catch (Throwable error) {
            error.printStackTrace();
            done = true;
        }
    }

    private static <T> T find(WorldServer w, Class<T> type) {
        for (Object o : w.loadedEntityList) if (type.isInstance(o) && !((Entity) o).isDead) return type.cast(o);
        throw new AssertionError(type.getName());
    }

    private void write(WorldServer w, EntityPlayer p) {
        x = (int) Math.floor(p.posX);
        y = (int) Math.floor(p.posY);
        z = (int) Math.floor(p.posZ);
        for (int i = -6; i <= 10; i++) for (int j = -3; j <= 3; j++) w.setBlock(x + i, y - 1, z + j, Blocks.stone);
        EntityTombstone grave = new EntityTombstone(
            w,
            p.getUniqueID()
                .toString(),
            x + 1,
            y,
            z + 2);
        for (int i = 0; i < 260; i++) grave.insertItem(new ItemStack(Items.wooden_sword, 1, i % 50));
        check(w.spawnEntityInWorld(grave), "grave");
        maid = new EntityMaid(w);
        maid.setMaidOwner(p);
        maid.setPosition(x + 1.5, y, z + 0.5);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        check(w.spawnEntityInWorld(maid), "maid");
        WorldManager listener = new WorldManager(MinecraftServer.getServer(), w) {

            // Only observe sounds. The world's own manager already tracks both mounts.
            @Override
            public void onEntityCreate(Entity entity) {}

            @Override
            public void onEntityDestroy(Entity entity) {}

            @Override
            public void playSound(String name, double a, double b, double c, float volume, float pitch) {
                if ("dig.cloth".equals(name) && volume == 0.75F && pitch == 0.8F && b == y) sounds++;
            }
        };
        w.addWorldAccess(listener);
        try {
            ItemStack chair = ItemChair.setData(
                new ItemStack(ModItems.CHAIR),
                new ItemChair.Data(ItemChair.DEFAULT_MODEL_ID, 0.25F, false, true));
            check(
                chair.getItem()
                    .onItemUse(chair, p, w, x - 3, y - 1, z, 1, 0, 0, 0) && chair.stackSize == 0,
                "chair place");
            ItemStack stack = new ItemStack(ModItems.BROOM);
            check(
                stack.getItem()
                    .onItemUse(stack, p, w, x + 3, y - 1, z, 1, 0, 0, 0) && stack.stackSize == 0,
                "broom place");
            check(find(w, EntityChair.class).posY == y && find(w, EntityBroom.class).posY == y, "initial height");
            check(sounds == 2, "placement sounds " + sounds);
        } finally {
            w.removeWorldAccess(listener);
        }
    }

    private void read(WorldServer w, EntityPlayer p) {
        EntityTombstone grave = find(w, EntityTombstone.class);
        check(grave.isOwner(p) && grave.getItems().length >= 260, "grave expansion");
        for (int i = 0; i < 260; i++) check(grave.getItems()[i].getItemDamage() == i % 50, "slot " + i);
        maid = find(w, EntityMaid.class);
        check(maid.getOwner() == p && maid.isSitting() && !maid.isPickupEnabled(), "maid reload");
        EntityChair chair = find(w, EntityChair.class);
        broom = find(w, EntityBroom.class);
        check(chair.isNoGravity() && chair.getMountedHeight() == 0.25F, "chair reload");
        for (Entity e : new Entity[] { chair, broom }) {
            e.onStruckByLightning(null);
            check(!e.isBurning(), "direct strike");
            double a = e.motionX, b = e.motionY, c = e.motionZ;
            System.out.println(
                "PACK_SPRINT " + e
                    + " attack="
                    + p.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                        .getAttributeValue()
                    + " blocked="
                    + e.hitByEntity(p)
                    + " speed="
                    + a
                    + ","
                    + b
                    + ","
                    + c);
            p.setSprinting(true);
            check(p.isSprinting(), "sprint active");
            p.attackTargetEntityWithCurrentItem(e);
            System.out.println(
                "PACK_AFTER sprint=" + p
                    .isSprinting() + " dead=" + e.isDead + " speed=" + e.motionX + "," + e.motionY + "," + e.motionZ);
            check(!p.isSprinting() && !e.isDead && a == e.motionX && b == e.motionY && c == e.motionZ, "sprint " + e);
        }
        p.setSneaking(true);
        p.attackTargetEntityWithCurrentItem(chair);
        p.setSneaking(false);
        check(
            chair.isDead && ItemChair.getData(find(w, EntityItem.class).getEntityItem())
                .isNoGravity(),
            "recovery");
        maid.setPosition(p.posX + 1, p.posY, p.posZ);
        p.setFire(10);
        maid.setFire(10);
        ItemStack tool = new ItemStack(ModItems.EXTINGUISHER, 1, ModItems.EXTINGUISHER.getMaxDamage() - 1);
        maid.getMaidInventory()
            .setInventorySlotContents(0, tool);
        EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(maid);
        check(goal.shouldExecute() && p.isBurning() && maid.isBurning(), "both burning");
        goal.startExecuting();
        goal.updateTask();
        int count = 0;
        for (Object o : w.loadedEntityList) if (o instanceof EntityExtinguishingAgent) count++;
        check(count == 1 && maid.getItemInHand(0) == null && tool.stackSize == 0, "last charge " + count);
        p.extinguish();
        maid.extinguish();
        ItemStack gohei = new ItemStack(ModItems.HAKUREI_GOHEI, 1, ModItems.HAKUREI_GOHEI.getMaxDamage() - 2);
        p.inventory.mainInventory[p.inventory.currentItem] = gohei;
        EntityCow cow = new EntityCow(w);
        cow.setPosition(p.posX, p.posY, p.posZ + 2);
        check(w.spawnEntityInWorld(cow), "target");
        p.attackTargetEntityWithCurrentItem(cow);
        check(p.getCurrentEquippedItem() == null && gohei.stackSize == 0, "player break");
        ItemStack ranged = new ItemStack(ModItems.HAKUREI_GOHEI, 1, ModItems.HAKUREI_GOHEI.getMaxDamage() - 1);
        maid.getMaidInventory()
            .setInventorySlotContents(0, ranged);
        maid.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, java.util.Collections.singletonList(cow));
        new TaskDanmakuAttack().performRangedAttack(maid, cow, 1);
        check(maid.getHeldItem() == null && ranged.stackSize == 0, "ranged break");
        cow.setDead();
        System.out.println("PACK_DURABILITY_PASS");
        maid.setSitting(false);
        maid.setRideable(true);
        maidId = maid.getEntityId();
        broomId = broom.getEntityId();
    }

    private void tools(WorldServer world, EntityPlayerMP player) {
        player.inventory.mainInventory[player.inventory.currentItem] = new ItemStack(Items.iron_sword);
        player.setSneaking(true);
        check(!broom.hitByEntity(player) && player.isSneaking(), "broom permissions");
        player.attackTargetEntityWithCurrentItem(broom);
        player.setSneaking(false);
        check(
            broom.isDead,
            "broom recovery with sword, attack=" + player.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                .getAttributeValue());
        boolean dropped = false;
        for (Object o : world.loadedEntityList) if (o instanceof EntityItem drop && drop.getEntityItem()
            .getItem() == ModItems.BROOM) dropped = true;
        check(dropped, "broom drop");
        System.out.println("PACK_RECOVERY_PASS");
        EntityMaid subject = new EntityMaid(world);
        subject.setMaidOwner(player);
        subject.setPosition(player.posX, player.posY, player.posZ - 2);
        check(world.spawnEntityInWorld(subject), "camera subject");
        player.rotationYaw = 180;
        player.rotationPitch = (float) Math
            .toDegrees(Math.atan2(player.getEyeHeight() - subject.getEyeHeight() * 2 / 3, 2));
        ItemStack camera = new ItemStack(ModItems.CAMERA, 1, ModItems.CAMERA.getMaxDamage() - 1);
        player.inventory.mainInventory[player.inventory.currentItem] = camera;
        player.theItemInWorldManager.tryUseItem(player, world, camera);
        check(subject.isDead && player.getHeldItem() == null && camera.stackSize == 0, "camera break");
        System.out.println("PACK_CAMERA_PASS");
        int slot = BackhandCompat.isLoaded() ? BackhandCompat.getOffhandSlot(player) : 1;
        for (Object o : world.loadedEntityList) {
            if (o instanceof EntityItem drop && drop.getEntityItem()
                .getItem() == ModItems.PHOTO) {
                player.inventory.setInventorySlotContents(
                    slot,
                    drop.getEntityItem()
                        .copy());
                drop.setDead();
                break;
            }
        }
        check(
            player.inventory.getStackInSlot(slot) != null && player.inventory.getStackInSlot(slot)
                .getItem() == ModItems.PHOTO,
            "offhand photo");
        chisel = new ItemStack(ModItems.CHISEL, 1, ModItems.CHISEL.getMaxDamage() - 1);
        player.inventory.setInventorySlotContents(player.inventory.currentItem, chisel);
        x = (int) Math.floor(player.posX);
        y = (int) Math.floor(player.posY);
        z = (int) Math.floor(player.posZ) - 2;
        world.setBlock(x, y, z, Blocks.clay);
        player.inventoryContainer.detectAndSendChanges();
        deadline = ticks + 300;
        ready = true;
    }
}
