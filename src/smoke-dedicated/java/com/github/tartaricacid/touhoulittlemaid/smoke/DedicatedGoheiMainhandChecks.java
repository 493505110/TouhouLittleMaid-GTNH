package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.mojang.authlib.GameProfile;

/** MIT. Backhand's actual selected-slot state and native server block-use entry point. */
public final class DedicatedGoheiMainhandChecks {

    private static final int X = 64;
    private static final int Y = 80;
    private static final int Z = 64;
    private static final String ACHIEVEMENT = "achievement.touhou_little_maid.build_altar";

    private DedicatedGoheiMainhandChecks() {}

    public static int run(WorldServer world) {
        require(BackhandCompat.isLoaded(), "Backhand 1.8.18 is loaded for the optional offhand path");
        MinecraftServer server = MinecraftServer.getServer();
        world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "GoheiMainhandSmoke"),
            new net.minecraft.server.management.ItemInWorldManager(world));
        player.setPosition(X + 5.5D, Y + 4.0D, Z - 2.5D);
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };

        int offhandSlot = BackhandCompat.getOffhandSlot(player);
        require(offhandSlot >= 0 && offhandSlot < player.inventory.getSizeInventory(), "Backhand offhand slot exists");
        StatBase achievement = StatList.func_151177_a(ACHIEVEMENT);
        require(achievement != null, "altar-build achievement is registered");

        player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick));
        ItemStack offhand = new ItemStack(ModItems.HAKUREI_GOHEI);
        player.inventory.setInventorySlotContents(offhandSlot, offhand);
        player.inventory.currentItem = offhandSlot;
        require(BackhandCompat.isUsingOffhand(player), "Backhand selected-slot state resolves to offhand");
        resetAchievement(player, achievement);
        prepareAltar(world);
        ItemStack offhandBefore = offhand.copy();
        require(player.getHeldItem() == offhand, "native held item resolves to the selected Backhand offhand slot");
        boolean offhandResult = player.theItemInWorldManager
            .activateBlockOrUseItem(player, world, player.getHeldItem(), X + 4, Y + 3, Z, 1, 0.5F, 0.5F, 0.5F);
        require(!offhandResult, "native offhand block-use is rejected");
        require(world.getBlock(X + 4, Y + 3, Z) == Blocks.wool, "offhand leaves valid torii core untouched");
        require(world.getBlockMetadata(X + 4, Y + 3, Z) == 14, "offhand preserves core metadata");
        require(
            ItemStack.areItemStacksEqual(offhandBefore, player.inventory.getStackInSlot(offhandSlot)),
            "offhand gohei stack remains exact");
        require(
            player.func_147099_x()
                .writeStat(achievement) == 0,
            "offhand awards no altar achievement");
        System.out.println("DEDICATED_GOHEI_MAINHAND_CASE_PASS case=backhand-offhand-rejected");

        player.inventory.currentItem = 0;
        ItemStack mainhand = new ItemStack(ModItems.HAKUREI_GOHEI);
        player.inventory.setInventorySlotContents(0, mainhand);
        require(!BackhandCompat.isUsingOffhand(player), "mainhand control is not Backhand offhand");
        resetAchievement(player, achievement);
        prepareAltar(world);
        ItemStack mainhandBefore = mainhand.copy();
        require(player.getHeldItem() == mainhand, "native held item resolves to selected mainhand slot");
        boolean mainhandResult = player.theItemInWorldManager
            .activateBlockOrUseItem(player, world, player.getHeldItem(), X + 4, Y + 3, Z, 1, 0.5F, 0.5F, 0.5F);
        require(mainhandResult, "native mainhand block-use succeeds");
        require(world.getBlock(X + 4, Y + 3, Z) != Blocks.wool, "mainhand transforms valid torii into altar");
        require(
            player.func_147099_x()
                .writeStat(achievement) == 1,
            "mainhand awards altar achievement once");
        require(
            ItemStack.areItemStacksEqual(mainhandBefore, player.inventory.getStackInSlot(0)),
            "mainhand gohei stack remains exact");
        System.out.println("DEDICATED_GOHEI_MAINHAND_CASE_PASS case=mainhand-builds");
        System.out.println(
            "DEDICATED_GOHEI_MAINHAND_PASS cases=2 checks=20 actualBackhandApi=true nativeBlockUse=true manualWorldUpdates=0 actualSocket=false");
        return 2;
    }

    private static void prepareAltar(WorldServer world) {
        for (int dx = 0; dx < 8; dx++) {
            for (int dy = 0; dy < 6; dy++) {
                for (int dz = 0; dz < 8; dz++) world.setBlockToAir(X + dx, Y + dy, Z + dz);
            }
        }
        MultiBlockAltar altar = new MultiBlockAltar();
        MultiBlockStructure structure = altar.getStructure(ForgeDirection.NORTH);
        for (int dx = 0; dx < structure.getSizeX(); dx++) {
            for (int dy = 0; dy < structure.getSizeY(); dy++) {
                for (int dz = 0; dz < structure.getSizeZ(); dz++) {
                    int cell = structure.get(dx, dy, dz);
                    if (cell == MultiBlockStructure.TORII) {
                        world.setBlock(X + dx, Y + dy, Z + dz, Blocks.wool, 14, 3);
                    } else if (cell == MultiBlockStructure.PILLAR) {
                        world.setBlock(X + dx, Y + dy, Z + dz, Blocks.log, 1, 3);
                    }
                }
            }
        }
        require(altar.isMatch(world, X, Y, Z, ForgeDirection.NORTH, structure), "actual altar footprint matches");
    }

    private static void resetAchievement(EntityPlayerMP player, StatBase achievement) {
        player.func_147099_x()
            .func_150873_a(player, achievement, 0);
        require(
            player.func_147099_x()
                .writeStat(achievement) == 0,
            "altar achievement reset before each interaction");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
