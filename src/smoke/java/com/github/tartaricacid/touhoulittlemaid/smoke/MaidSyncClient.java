package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Loaded through the smoke mod's sided proxy, never on the dedicated server. */
public final class MaidSyncClient extends MaidSyncSmoke.Endpoint {

    private final String role = System.getProperty("tlm.sync.role");
    private int ticks;
    private int reconnectTick;
    private boolean sent;
    private boolean disconnected;
    private long start = System.nanoTime();

    @Override
    public void init() {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private void connect() {
        Minecraft mc = Minecraft.getMinecraft();
        FMLClientHandler.instance()
            .setupServerList();
        FMLClientHandler.instance()
            .connectToServer(
                new GuiMainMenu(),
                new ServerData("Smoke", "127.0.0.1:" + Integer.getInteger("tlm.sync.port")));
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 2;
            mc.gameSettings.limitFramerate = 30;
            if (++ticks == 40) connect();
            if (reconnectTick > 0 && ticks == reconnectTick) connect();
            if (Files.exists(MaidSyncSmoke.file("stage.txt"))) {
                String value = new String(Files.readAllBytes(MaidSyncSmoke.file("stage.txt")), StandardCharsets.UTF_8)
                    .trim();
                if (value.isEmpty()) return;
                int stage = Integer.parseInt(value);
                if (stage == 6) {
                    MaidSyncSmoke.write("result-" + role + ".txt", "PASS");
                    System.out.println("MAID_SYNC_CLIENT_PASS " + role);
                    mc.shutdown();
                    return;
                }
                EntityMaid maid = null;
                if (mc.theWorld != null) {
                    mc.displayGuiScreen(null);
                    for (Object object : mc.theWorld.loadedEntityList) {
                        Entity entity = (Entity) object;
                        if (entity instanceof EntityMaid && ((EntityMaid) entity).getCustomNameTag()
                            .equals("sync-test-maid")) maid = (EntityMaid) entity;
                    }
                }
                if (maid != null) {
                    String entityId = new String(
                        Files.readAllBytes(MaidSyncSmoke.file("maid-entity-id.txt")),
                        StandardCharsets.UTF_8);
                    require(
                        Integer.toString(maid.getEntityId())
                            .equals(entityId),
                        "same tracked server entity ID");
                    if (stage == 0 && maid.isTamed()
                        && maid.isSitting()
                        && maid.getTaskId()
                            .equals(TaskIdle.ID)) {
                        MaidSyncSmoke.write(role + "-0.txt", "PASS");
                    }
                    if (stage == 1 && role.equals("TlmObserver")
                        && !Files.exists(MaidSyncSmoke.file("observer-sent.txt"))) {
                        CommonProxy.NETWORK.sendToServer(new MaidTaskMessage(maid.getEntityId(), TaskAttack.ID));
                        MaidSyncSmoke.write("observer-sent.txt", "SENT");
                    }
                    if (stage == 2 && role.equals("TlmOwner") && !sent) {
                        CommonProxy.NETWORK.sendToServer(new MaidTaskMessage(maid.getEntityId(), TaskAttack.ID));
                        CommonProxy.NETWORK.sendToServer(new MaidSkinMessage(maid.getEntityId(), "winefox_blue"));
                        sent = true;
                    }
                    if (stage == 3 && maid.getTaskId()
                        .equals(TaskAttack.ID)
                        && maid.getSkinId()
                            .equals("winefox_blue")
                        && maid.getSoundPackId()
                            .equals("littlemaid_peco")
                        && maid.getFavorability() == 100
                        && maid.getEntityAttribute(EntityMaid.MAID_HUNGER)
                            .getAttributeValue() == 7
                        && maid.getHeldItem() != null
                        && maid.getHeldItem()
                            .getItem() == Items.iron_sword
                        && maid.getItemInHand(MaidInventory.OFF_HAND) != null
                        && maid.getItemInHand(MaidInventory.OFF_HAND).stackSize == 3) {
                        MaidSyncSmoke.write(role + "-3.txt", "PASS");
                    }
                    if (stage == 5 && maid.getSkinId()
                        .equals("winefox_hanfu")
                        && maid.getExperience() == 456
                        && maid.getTaskId()
                            .equals(TaskAttack.ID)
                        && maid.getHeldItem() != null
                        && maid.getHeldItem()
                            .getItem() == Items.iron_sword
                        && maid.getItemInHand(MaidInventory.OFF_HAND) != null
                        && maid.getItemInHand(MaidInventory.OFF_HAND).stackSize == 3) {
                        MaidSyncSmoke.write(role + "-5.txt", "PASS");
                    }
                }
                if (stage == 4 && role.equals("TlmObserver") && !disconnected) {
                    mc.theWorld.sendQuittingDisconnectingPacket();
                    mc.loadWorld(null);
                    mc.displayGuiScreen(new GuiMainMenu());
                    reconnectTick = ticks + 60;
                    disconnected = true;
                }
            }
            require((System.nanoTime() - start) < 600e9, "client sync timeout " + role);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.out.println("MAID_SYNC_CLIENT_FAIL " + role);
            mc.shutdown();
        }
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
