package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Dedicated-server regression for the substitute jizo owner interaction. */
@Mod(
    modid = "tlm_maid_substitute_jizo_smoke",
    name = "Maid substitute jizo smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSubstituteJizoSmoke {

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
                "MAID_SUBSTITUTE_JIZO_PASS survival=consumed creative=retained protected=no-repeat stranger=unchanged gui=cancelled");
        } catch (Throwable failure) {
            failure.printStackTrace();
            complete("FAIL");
            System.err.println("MAID_SUBSTITUTE_JIZO_FAIL " + failure);
        }
    }

    private void verifyInteractions() throws Exception {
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

        TrackingPlayer owner = player(world, "JizoOwner");
        EntityMaid survivalMaid = maid(world, owner, 33.5D, 33.5D);
        owner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.SUBSTITUTE_JIZO));
        require(owner.interactWith(survivalMaid), "owner interaction is handled");
        require(survivalMaid.isMaidInvulnerable(), "owner interaction enables maid protection");
        require(owner.getHeldItem() == null, "survival interaction consumes the single item");
        require(owner.guiOpens == 0, "successful use cancels the maid GUI");

        owner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.SUBSTITUTE_JIZO));
        ItemStack protectedStack = owner.getHeldItem();
        require(owner.interactWith(survivalMaid), "already protected maid still handles owner interaction");
        require(
            owner.getHeldItem() == protectedStack && protectedStack.stackSize == 1,
            "already protected maid does not consume");
        require(owner.guiOpens == 1, "already protected maid falls through to its normal GUI");

        TrackingPlayer creativeOwner = player(world, "JizoCreativeOwner");
        creativeOwner.capabilities.isCreativeMode = true;
        EntityMaid creativeMaid = maid(world, creativeOwner, 35.5D, 33.5D);
        creativeOwner.inventory.setInventorySlotContents(0, new ItemStack(ModItems.SUBSTITUTE_JIZO));
        require(creativeOwner.interactWith(creativeMaid), "creative owner interaction is handled");
        require(creativeMaid.isMaidInvulnerable(), "creative owner interaction enables maid protection");
        require(
            creativeOwner.getHeldItem() != null && creativeOwner.getHeldItem().stackSize == 1,
            "vanilla creative interaction restores the item count");
        require(creativeOwner.guiOpens == 0, "creative successful use cancels the maid GUI");

        TrackingPlayer stranger = player(world, "JizoStranger");
        EntityMaid strangerMaid = maid(world, owner, 37.5D, 33.5D);
        stranger.inventory.setInventorySlotContents(0, new ItemStack(ModItems.SUBSTITUTE_JIZO));
        ItemStack strangerStack = stranger.getHeldItem();
        stranger.interactWith(strangerMaid);
        require(!strangerMaid.isMaidInvulnerable(), "non-owner cannot protect the maid");
        require(stranger.getHeldItem() == strangerStack && strangerStack.stackSize == 1, "non-owner item is untouched");
        require(stranger.guiOpens == 0, "non-owner does not open the maid GUI");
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
            throw new IllegalStateException("write substitute jizo smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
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
