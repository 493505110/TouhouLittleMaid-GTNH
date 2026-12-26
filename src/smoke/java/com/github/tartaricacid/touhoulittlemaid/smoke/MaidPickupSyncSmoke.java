// MIT. Observe real tracked entities on both sides of an integrated connection.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.file.Files;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.Display;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.processor.AnimationProcessor;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.util.RateLimiter;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.network.BroomInventoryMessage;
import com.github.tartaricacid.touhoulittlemaid.network.OpenBroomRiderInventoryMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_pickup_sync_smoke",
    name = "Maid packet regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidPickupSyncSmoke {

    private volatile int phase;
    private volatile Throwable failure;
    private int ticks, since, itemId, broomId, posts;
    private EntityItem drop;
    private EntityMaid maid;
    private Field counter;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static boolean matches(ItemStack stack, int n) {
        return stack.getItem() == Items.apple && stack.stackSize == n && "sync-probe".equals(stack.getDisplayName());
    }

    @SubscribeEvent
    public void post(MaidPickupEvent.ItemResultPost event) {
        if (event.getMaid() != maid) return;
        try {
            check(matches(event.getPickupItem(), 1) && counter.getInt(maid) == 4, "post count, NBT and voice order");
            posts++;
        } catch (Throwable e) {
            failure = e;
        }
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || failure != null
            || (phase != 1 && phase != 3 && phase != 5 && phase != 9)) return;
        try {
            WorldServer w = MinecraftServer.getServer()
                .worldServerForDimension(0);
            EntityPlayerMP player = (EntityPlayerMP) w.playerEntities.get(0);
            if (phase == 1) {
                ItemStack stack = new ItemStack(Items.apple, 3).setStackDisplayName("sync-probe");
                drop = new EntityItem(w, player.posX + 4, player.posY + 1, player.posZ, stack);
                check(w.spawnEntityInWorld(drop), "drop spawn");
                itemId = drop.getEntityId();
                phase = 2;
            } else if (phase == 3) {
                maid = new EntityMaid(w);
                maid.setMaidOwner(player);
                MaidInventory inv = maid.getMaidInventory();
                for (int i = MaidInventory.EQUIPMENT_SLOTS; i < inv.getAvailableMaxIndex(); i++)
                    inv.setInventorySlotContents(i, new ItemStack(Items.brick, 64));
                inv.setInventorySlotContents(
                    MaidInventory.EQUIPMENT_SLOTS,
                    new ItemStack(Items.apple, 63).setStackDisplayName("sync-probe"));
                counter = EntityMaid.class.getDeclaredField("pickupsUntilVoice");
                counter.setAccessible(true);
                check(
                    maid.pickupItem(drop) && posts == 1
                        && matches(drop.getEntityItem(), 2)
                        && !drop.isDead
                        && matches(inv.getStackInSlot(MaidInventory.EQUIPMENT_SLOTS), 64),
                    "server transfer");
                phase = 4;
            } else if (phase == 5) {
                EntityBroom broom = new EntityBroom(w, player.posX, player.posY + 1, player.posZ);
                broom.setOwner(
                    player.getUniqueID()
                        .toString());
                check(w.spawnEntityInWorld(broom), "broom spawn");
                broomId = broom.getEntityId();
                player.mountEntity(broom);
                CommonProxy.NETWORK.sendTo(new OpenBroomRiderInventoryMessage(itemId), player);
                phase = 6;
            } else {
                EntityBroom broom = (EntityBroom) player.ridingEntity;
                EntityMaid rider = new EntityMaid(w);
                rider.setMaidOwner(player);
                rider.setSitting(false);
                rider.setRideable(true);
                rider.setPosition(broom.posX, broom.posY, broom.posZ);
                check(w.spawnEntityInWorld(rider), "spawn passenger");
                phase = 10;
            }
        } catch (Throwable e) {
            failure = e;
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (++ticks == 40) mc.launchIntegratedServer(
                "Sync-" + System.currentTimeMillis(),
                "Sync",
                new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT));
            if (failure != null) throw new AssertionError("server", failure);
            check(ticks < 1500, "timeout phase=" + phase);
            if (mc.theWorld == null || mc.thePlayer == null) return;
            if (phase == 0 && mc.currentScreen == null) {
                int mode = Display.getDisplayMode()
                    .getFrequency();
                int desktop = Display.getDesktopDisplayMode()
                    .getFrequency();
                int hz = mode > 0 ? mode : desktop > 0 ? desktop : 60;
                Field field = AnimationProcessor.class.getDeclaredField("rateLimiter");
                field.setAccessible(true);
                RateLimiter limiter = (RateLimiter) field.get(new AnimationProcessor<>(null));
                check(
                    limiter.request(0) && !limiter.request(0.5f / hz) && limiter.request(1.01f / hz),
                    "display cadence");
                System.out.println("MAID_INSTRUCTION_RATE_PASS mode=" + mode + " desktop=" + desktop + " hz=" + hz);
                phase = 1;
            }
            if (phase == 2 && mc.theWorld.getEntityByID(itemId) instanceof EntityItem item
                && matches(item.getEntityItem(), 3)) phase = 3;
            if (phase == 4 && mc.theWorld.getEntityByID(itemId) instanceof EntityItem item
                && !item.isDead
                && matches(item.getEntityItem(), 2)) {
                System.out.println("MAID_PICKUP_SYNC_PASS original=3 picked=1 remaining=2");
                phase = 5;
            }
            if (phase == 6 && mc.thePlayer.ridingEntity instanceof EntityBroom broom
                && broom.getEntityId() == broomId) {
                CommonProxy.NETWORK.sendToServer(new BroomInventoryMessage(itemId));
                since = ticks;
                phase = 7;
            }
            if (phase == 7) {
                check(mc.currentScreen == null, "stale id opened screen");
                if (ticks - since >= 20) {
                    CommonProxy.NETWORK.sendToServer(new BroomInventoryMessage(broomId));
                    phase = 8;
                }
            }
            if (phase == 8 && mc.currentScreen instanceof GuiInventory) {
                System.out.println("MAID_BROOM_FALLBACK_PASS stale=false vanilla=true");
                mc.thePlayer.closeScreen();
                phase = 9;
            }
            if (phase == 10 && mc.thePlayer.ridingEntity instanceof EntityBroom broom
                && broom.getMaidPassenger() != null) {
                CommonProxy.NETWORK.sendToServer(new BroomInventoryMessage(broomId));
                phase = 11;
            }
            if (phase == 11 && mc.currentScreen instanceof GuiMaid) {
                System.out.println("MAID_BROOM_OWNED_PASS");
                finish(mc, null);
            }
        } catch (Throwable e) {
            finish(mc, e);
        }
    }

    private void finish(Minecraft mc, Throwable error) {
        done = true;
        if (error != null) error.printStackTrace();
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                error == null ? "PASS" : "FAIL " + error);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            mc.shutdown();
        }
    }
}
