package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.TrackingPosition;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;
import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Verifies servant-bell tracking retention through native release behavior. */
public final class DedicatedServantBellParityChecks {

    private static final String SHOW_TAG = "ServantBellShow";

    private int checks;

    public static void verifySources() throws Exception {
        Path production = DedicatedAcceptanceSmoke.localJarSource(ItemServantBell.class);
        Path controller = DedicatedAcceptanceSmoke.localJarSource(DedicatedAcceptanceSmoke.class);
        require(
            Files.isRegularFile(production) && !production.equals(controller),
            "bell production/controller separation");
        require(
            DedicatedAcceptanceSmoke.localJarSource(DedicatedServantBellParityChecks.class)
                .equals(controller),
            "bell helper comes from formal controller JAR");
        for (Class<?> type : new Class<?>[] { ModItems.class, TrackingPosition.class, MaidWorldData.class,
            MaidWorldHelper.class }) {
            require(
                DedicatedAcceptanceSmoke.localJarSource(type)
                    .equals(production),
                "bell production dependency source " + type.getName());
        }
        System.out.println(
            "DEDICATED_SERVANT_BELL_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + DedicatedAcceptanceSmoke.mealDispatchSha256(controller)
                + " productionSha256="
                + DedicatedAcceptanceSmoke.mealDispatchSha256(production));
    }

    public void run(WorldServer world) throws Exception {
        ItemStackHolder holder = makeBell(world);
        try {
            EntityMaid initiallyBoundMaid = new EntityMaid(world);
            ItemServantBell.recordMaidInfo(holder.bell, initiallyBoundMaid, "initial");
            TrackingPosition stored = new TrackingPosition(0, -31, 72, 49);
            stored.write(holder.bell, SHOW_TAG);
            UUID previousId = ItemServantBell.getMaidUuid(holder.bell);
            check(previousId != null, "initial bell binding supplies a real UUID");
            EntityMaid reboundMaid = new EntityMaid(world);
            ItemServantBell.recordMaidInfo(holder.bell, reboundMaid, "replacement");
            check(
                !previousId.equals(ItemServantBell.getMaidUuid(holder.bell)),
                "recording another maid replaces the bound UUID");
            check(
                "replacement".equals(
                    holder.bell.getTagCompound()
                        .getString("ServantBellTip")),
                "recording another maid replaces the displayed tip");
            check(
                stored.equals(ItemServantBell.getTrackingPosition(holder.bell)),
                "rebinding the bell retains its prior tracking position");
            System.out.println("MAID_SERVANT_BELL_CASE_PASS case=rebind-retains-position");

            MaidWorldData data = MaidWorldData.get(world);
            check(
                data == null || data.list(holder.player, false)
                    .stream()
                    .noneMatch(
                        entry -> entry.id()
                            .equals(ItemServantBell.getMaidUuid(holder.bell))),
                "bound maid is absent from this owner's location index");
            ((ItemServantBell) ModItems.SERVANT_BELL).onPlayerStoppedUsing(holder.bell, world, holder.player, 20);
            check(
                stored.equals(ItemServantBell.getTrackingPosition(holder.bell)),
                "missing-UUID result keeps the previous tracking position");
            System.out.println("MAID_SERVANT_BELL_CASE_PASS case=no-result-retains-position");
            System.out.println(
                "MAID_SERVANT_BELL_PASS cases=2 checks=" + this.checks + " actualWorldServer=true actualSocket=false");
        } finally {
            holder.channel.close();
            holder.player.setDead();
            if (holder.player.addedToChunk) world.removeEntity(holder.player);
        }
    }

    private ItemStackHolder makeBell(WorldServer world) throws Exception {
        EntityPlayerMP player = new EntityPlayerMP(
            MinecraftServer.getServer(),
            world,
            new GameProfile(UUID.randomUUID(), "BellParity" + UUID.randomUUID()),
            new ItemInWorldManager(world));
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
        player.capabilities.disableDamage = true;
        player.setPosition(3200.5D, 120.0D, 3200.5D);
        NetworkManager network = new NetworkManager(false);
        player.playerNetServerHandler = new NetHandlerPlayServer(MinecraftServer.getServer(), network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        EmbeddedChannel channel = new EmbeddedChannel(network);
        check(world.spawnEntityInWorld(player), "bell owner joins the real WorldServer");
        return new ItemStackHolder(player, new ItemStack(ModItems.SERVANT_BELL), channel);
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record ItemStackHolder(EntityPlayerMP player, net.minecraft.item.ItemStack bell, EmbeddedChannel channel) {}
}
