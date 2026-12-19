package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;

// PORT: upstream BlockGomoku, BlockCChess and BlockWChess share a 3x3 placement footprint.
public abstract class BlockMaidBoard extends Block {

    protected static void playCheckBell(World world, int x, int y, int z) {
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            InitSounds.CHESS_CHECK,
            1.0F,
            0.8F + world.rand.nextFloat() * 0.4F);
    }

    protected BlockMaidBoard() {
        super(Material.wood);
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && hasRoom(world, x, y, z);
    }

    private boolean hasRoom(World world, int x, int y, int z) {
        for (GomokuPart part : GomokuPart.values()) {
            if (part.isCenter()) continue;
            int px = x + part.getPosX();
            int pz = z + part.getPosY();
            if (!world.getBlock(px, y, pz)
                .isReplaceable(world, px, y, pz)) return false;
        }
        return true;
    }

    @Override
    public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
        return GomokuPart.CENTER.ordinal();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote) return;
        // Direct placements may have supplied metadata zero instead of invoking onBlockPlaced.
        world.setBlockMetadataWithNotify(x, y, z, GomokuPart.CENTER.ordinal(), 3);
        if (!hasRoom(world, x, y, z)) {
            world.setBlockToAir(x, y, z);
            return;
        }
        if (world.getTileEntity(x, y, z) instanceof TileEntityBoard board) {
            board.setFacingFromYaw(placer.rotationYaw);
            board.syncToClients();
        }
        for (GomokuPart part : GomokuPart.values()) {
            if (part.isCenter()) continue;
            int px = x + part.getPosX();
            int pz = z + part.getPosY();
            if (!world.getBlock(px, y, pz)
                .isReplaceable(world, px, y, pz) || !world.setBlock(px, y, pz, this, part.ordinal(), 3)) {
                world.setBlockToAir(x, y, z);
                return;
            }
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (!world.isRemote && !world.restoringBlockSnapshots) {
            GomokuPart removed = GomokuPart.byOrdinal(meta);
            int cx = x - removed.getPosX();
            int cz = z - removed.getPosY();
            for (GomokuPart part : GomokuPart.values()) {
                if (part == removed) continue;
                int px = cx + part.getPosX();
                int pz = cz + part.getPosY();
                if (world.getBlock(px, y, pz) == this && world.getBlockMetadata(px, y, pz) == part.ordinal()) {
                    world.setBlockToAir(px, y, pz);
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (world.isRemote) return;
        GomokuPart part = GomokuPart.byOrdinal(meta);
        dropBlockAsItem(world, x - part.getPosX(), y, z - part.getPosY(), new ItemStack(this));
    }
}
