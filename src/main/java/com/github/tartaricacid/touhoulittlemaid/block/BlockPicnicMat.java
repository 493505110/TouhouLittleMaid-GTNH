package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;

/**
 * PORT: upstream {@code BlockPicnicMat}. The 5x5 mat is one block per cell;
 * upstream uses {@code PicnicMatPart} block states, the port uses metadata
 * bit 3 for the centre and bits 0-1 for the facing (0=N, 1=S, 2=W, 3=E).
 *
 * <p>
 * Only the centre block renders: its TESR draws the whole mat. Every cell
 * carries a {@link TileEntityPicnicMat} that knows the centre position so any
 * cell can remove the full mat and drop the basket.
 * </p>
 */
public class BlockPicnicMat extends Block {

    /** Half size of the square mat: cells run from -2 to +2 around the centre. */
    public static final int RADIUS = 2;
    public static final int SIZE = RADIUS * 2 + 1;

    public static final int META_CENTER = 8;
    public static final int META_FACING_MASK = 3;

    /** Guards the recursive {@link #breakBlock} calls while removing the mat. */
    private static boolean removing;

    public BlockPicnicMat() {
        super(Material.cloth);
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(3.0F));
        setStepSound(soundTypeWood);
        setBlockName("touhou_little_maid.picnic_mat");
        setBlockTextureName("minecraft:wool_colored_red");
        setCreativeTab(ModItems.TAB);
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F);
    }

    public static int centerMeta(int facing) {
        return META_CENTER | (facing & META_FACING_MASK);
    }

    public static int sideMeta(int facing) {
        return facing & META_FACING_MASK;
    }

    public static int facing(int meta) {
        return meta & META_FACING_MASK;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    /** PORT: upstream BlockPicnicMat#isPathfindable returns true for every mat cell. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    @Override
    public int getRenderType() {
        // The whole mat is drawn by TileEntityPicnicMatRenderer.
        return -1;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.0625D, z + 1);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityPicnicMat();
    }

    /** Resolves the centre tile from any cell, or {@code null} when unloaded. */
    public static TileEntityPicnicMat findCenter(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityPicnicMat)) {
            return null;
        }
        TileEntityPicnicMat mat = (TileEntityPicnicMat) tile;
        if (mat.hasCenter()) {
            TileEntity center = world.getTileEntity(mat.getCenterX(), mat.getCenterY(), mat.getCenterZ());
            if (center instanceof TileEntityPicnicMat && ((TileEntityPicnicMat) center).isCenter()) {
                return (TileEntityPicnicMat) center;
            }
        }
        return mat.isCenter() ? mat : null;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        TileEntityPicnicMat center = findCenter(world, x, y, z);
        if (center == null) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (TileEntityPicnicMat.isFood(held)) {
            int remainder = center.insertFood(held);
            if (remainder == held.stackSize) {
                return false;
            }
            held.stackSize = remainder;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
            return true;
        }
        if (held == null && player.isSneaking()) {
            int slot = center.lastFoodSlot();
            if (slot < 0) {
                return false;
            }
            ItemStack food = center.getMealInventory()
                .decrStackSize(
                    slot,
                    center.getMealInventory()
                        .getInventoryStackLimit());
            if (food != null) {
                if (!player.inventory.addItemStackToInventory(food)) {
                    player.dropPlayerItemWithRandomChoice(food, false);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        try {
            if (world.isRemote || world.restoringBlockSnapshots) return;
            // Recover food left by hoppers in peripheral cells of older saves, including the first cell broken.
            if ((meta & META_CENTER) == 0 && world.getTileEntity(x, y, z) instanceof TileEntityPicnicMat side) {
                for (ItemStack stack : side.getStacks()) {
                    if (stack != null) dropBlockAsItem(world, x, y, z, stack);
                }
            }
            if (removing) return;
            TileEntityPicnicMat center = (meta & META_CENTER) != 0
                && world.getTileEntity(x, y, z) instanceof TileEntityPicnicMat mat ? mat : findCenter(world, x, y, z);
            if (center == null) return;
            removing = true;
            try {
                int cx = center.xCoord;
                int cy = center.yCoord;
                int cz = center.zCoord;
                EntitySit seat;
                while ((seat = EntitySit.findSeat(world, cx, cy, cz, EntitySit.HOME_MEAL)) != null) {
                    seat.setDead();
                }
                ItemStack basket = new ItemStack(ModItems.PICNIC_BASKET);
                ItemPicnicBasket.writeContainer(basket, center.getStacks());
                dropBlockAsItem(world, cx, cy, cz, basket);
                removeCells(world, cx, cy, cz);
            } finally {
                removing = false;
            }
        } finally {
            super.breakBlock(world, x, y, z, block, meta);
        }
    }

    // Both harvesting and explosions must leave the single inventory-bearing drop to breakBlock.
    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {}

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {}

    private static void removeCells(World world, int centerX, int centerY, int centerZ) {
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int x = centerX + dx;
                int y = centerY;
                int z = centerZ + dz;
                if (world.getBlock(x, y, z) == ModBlocks.PICNIC_MAT) {
                    world.setBlockToAir(x, y, z);
                }
            }
        }
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return canPlaceAt(world, x, y, z);
    }

    /** PORT: upstream placement needs a sturdy centre support and a replaceable 5x5 footprint. */
    public static boolean canPlaceAt(World world, int x, int y, int z) {
        if (y <= 0 || y >= world.getHeight() || !world.isSideSolid(x, y - 1, z, ForgeDirection.UP)) {
            return false;
        }
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int px = x + dx;
                int pz = z + dz;
                if (!world.blockExists(px, y, pz)) {
                    return false;
                }
                Block block = world.getBlock(px, y, pz);
                if (!block.isReplaceable(world, px, y, pz)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list,
        Entity entity) {
        setBlockBoundsBasedOnState(world, x, y, z);
        super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F);
    }
}
