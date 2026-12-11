package com.github.tartaricacid.touhoulittlemaid.smoke;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;

/** MIT. Checks shrine film insertion through the production block activation callback. */
public final class DedicatedShrineInsertionChecks {

    private static final int X = 728;
    private static final int Y = 100;
    private static final int Z = 620;

    private DedicatedShrineInsertionChecks() {}

    public static int check(WorldServer world, EntityPlayerMP player) {
        WorldSettings.GameType previousGameType = player.theItemInWorldManager.getGameType();
        int previousCurrentItem = player.inventory.currentItem;
        ItemStack previousSlotZero = player.inventory.getStackInSlot(0);
        boolean previousSneaking = player.isSneaking();
        world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
        require(world.isAirBlock(X, Y, Z), "shrine insertion fixture starts in empty space");
        int checks = 1;
        try {
            player.inventory.currentItem = 0;
            player.setSneaking(false);
            require(world.setBlock(X, Y, Z, ModBlocks.SHRINE, 0, 2), "place shrine insertion fixture");
            checks++;
            checks += checkMode(world, player, WorldSettings.GameType.SURVIVAL);
            checks += checkMode(world, player, WorldSettings.GameType.CREATIVE);
            System.out.println(
                "DEDICATED_SHRINE_INSERTION_PASS cases=4 survival=true creative=true consumed=true "
                    + "occupiedPreserved=true nativeBlockActivation=true actualSocket=false");
            return checks;
        } finally {
            if (world.getTileEntity(X, Y, Z) instanceof TileEntityShrine shrine) shrine.extractStorageItem();
            if (world.getBlock(X, Y, Z) == ModBlocks.SHRINE) world.setBlockToAir(X, Y, Z);
            player.theItemInWorldManager.setGameType(previousGameType);
            player.inventory.setInventorySlotContents(0, previousSlotZero);
            player.inventory.currentItem = previousCurrentItem;
            player.setSneaking(previousSneaking);
        }
    }

    private static int checkMode(WorldServer world, EntityPlayerMP player, WorldSettings.GameType gameType) {
        player.theItemInWorldManager.setGameType(gameType);
        TileEntityShrine shrine = (TileEntityShrine) world.getTileEntity(X, Y, Z);
        shrine.extractStorageItem();
        ItemStack film = new ItemStack(ModItems.FILM);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("ShrineInsertionFixture", gameType.getName());
        film.setTagCompound(tag);
        player.inventory.setInventorySlotContents(0, film);
        require(activate(world, player), "empty shrine accepts film in " + gameType);
        require(film.stackSize == 0, "inserted film is consumed in " + gameType);
        ItemStack stored = shrine.getStorageItem();
        require(stored != null && stored.getItem() == ModItems.FILM, "shrine stores film in " + gameType);
        require(stored != film && stored.stackSize == 1, "shrine stores one copied film in " + gameType);
        require(
            stored.hasTagCompound() && gameType.getName()
                .equals(
                    stored.getTagCompound()
                        .getString("ShrineInsertionFixture")),
            "inserted film NBT is preserved in " + gameType);

        ItemStack secondFilm = new ItemStack(ModItems.FILM);
        player.inventory.setInventorySlotContents(0, secondFilm);
        require(!activate(world, player), "occupied shrine passes the held-film interaction in " + gameType);
        require(secondFilm.stackSize == 1, "occupied shrine does not consume another film in " + gameType);
        require(
            shrine.getStorageItem() == stored && stored.stackSize == 1,
            "occupied shrine preserves stored film in " + gameType);
        return 8;
    }

    private static boolean activate(WorldServer world, EntityPlayerMP player) {
        return world.getBlock(X, Y, Z)
            .onBlockActivated(world, X, Y, Z, player, 1, 0.5F, 1.0F, 0.5F);
    }

    private static void require(boolean state, String message) {
        if (!state) throw new AssertionError(message);
    }
}
