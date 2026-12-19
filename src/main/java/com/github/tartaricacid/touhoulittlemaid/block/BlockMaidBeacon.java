package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;
import com.gtnewhorizon.gtnhlib.blockstate.properties.IntegerBlockProperty;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockMaidBeacon}. The 1.20 block uses a
 * {@code POSITION} enum in its BlockState; 1.7.10 metadata uses bit 3 for the
 * upper half and bit 2 to tell the N-S upper model from the W-E one.
 *
 * <p>
 * Right-click opens the effect and storage GUI. Vanilla container button
 * packets perform validated storage operations on the server.
 * </p>
 */
public class BlockMaidBeacon extends Block {

    private static final int UPPER_BIT = 8;
    private static final int WIDE_BIT = 4;

    public static final IntegerBlockProperty MODEL_POSITION = IntegerBlockProperty
        .meta("position", UPPER_BIT | WIDE_BIT, 2);

    public BlockMaidBeacon() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(2.0F));
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.maid_beacon");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":maid_beacon");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getItemIconName() {
        return TouhouLittleMaid.MOD_ID + ":maid_beacon";
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & UPPER_BIT) == 0) {
            setBlockBounds(6.5F / 16.0F, 0.0F, 6.5F / 16.0F, 9.5F / 16.0F, 26.0F / 16.0F, 9.5F / 16.0F);
        } else {
            setBlockBounds(3.0F / 16.0F, 1.0F / 16.0F, 3.0F / 16.0F, 13.0F / 16.0F, 1.0F, 13.0F / 16.0F);
        }
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        // PORT: upstream getShape returns the current half's box. Native 1.7.10 World collision scans
        // include one block below the mask (also used by fences), so the 26/16-high lower pole is safe.
        // Read metadata for every query: Block's shared mutable bounds may describe another half.
        if ((world.getBlockMetadata(x, y, z) & UPPER_BIT) == 0) {
            return AxisAlignedBB.getBoundingBox(
                x + 6.5D / 16.0D,
                y,
                z + 6.5D / 16.0D,
                x + 9.5D / 16.0D,
                y + 26.0D / 16.0D,
                z + 9.5D / 16.0D);
        }
        return AxisAlignedBB.getBoundingBox(
            x + 3.0D / 16.0D,
            y + 1.0D / 16.0D,
            z + 3.0D / 16.0D,
            x + 13.0D / 16.0D,
            y + 1.0D,
            z + 13.0D / 16.0D);
    }

    @Override
    public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
        MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, start, end);
        if (hit != null && getCollisionBoundingBoxFromPool(world, x, y, z).isVecInside(start)) {
            // Preserve native 1.7.10 exit-face selection for a ray starting inside this half.
            return hit;
        }
        if ((world.getBlockMetadata(x, y, z) & UPPER_BIT) != 0 && world.getBlock(x, y - 1, z) == this
            && (world.getBlockMetadata(x, y - 1, z) & UPPER_BIT) == 0) {
            // 1.7.10 ray traversal visits the upper cell without examining the pole protruding from below.
            // Include that lower box and keep its actual block coordinate for selection and interaction.
            MovingObjectPosition pole = super.collisionRayTrace(world, x, y - 1, z, start, end);
            setBlockBoundsBasedOnState(world, x, y, z);
            if (pole != null
                && (hit == null || start.squareDistanceTo(pole.hitVec) < start.squareDistanceTo(hit.hitVec))) {
                return pole;
            }
        }
        return hit;
    }

    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        return (world.getBlockMetadata(x, y, z) & UPPER_BIT) != 0 ? 15 : 0;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return (metadata & UPPER_BIT) != 0;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityMaidBeacon();
    }

    @Override
    public boolean canPlaceBlockAt(World world, int x, int y, int z) {
        return super.canPlaceBlockAt(world, x, y, z) && hasRoomAbove(world, x, y, z);
    }

    private boolean hasRoomAbove(World world, int x, int y, int z) {
        return y < world.getHeight() - 1 && world.getBlock(x, y + 1, z)
            .isReplaceable(world, x, y + 1, z);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int wide = (yawIndex % 2 == 0) ? 0 : WIDE_BIT;
        if (!hasRoomAbove(world, x, y, z) || !world.setBlock(x, y + 1, z, this, UPPER_BIT | wide, 3)) {
            world.setBlockToAir(x, y, z);
            return;
        }
        if (world.getTileEntity(x, y + 1, z) instanceof TileEntityMaidBeacon tile) {
            ItemMaidBeacon.loadSettings(stack, tile);
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block changed) {
        if (world.isRemote || world.restoringBlockSnapshots) return;
        int meta = world.getBlockMetadata(x, y, z);
        int otherY = (meta & UPPER_BIT) == 0 ? y + 1 : y - 1;
        if (world.getBlock(x, otherY, z) != this || ((world.getBlockMetadata(x, otherY, z) ^ meta) & UPPER_BIT) == 0) {
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int headY = (meta & UPPER_BIT) != 0 ? y : y + 1;
        TileEntity tile = world.getTileEntity(x, headY, z);
        if (!(tile instanceof TileEntityMaidBeacon)) {
            return false;
        }
        player.openGui(
            TouhouLittleMaid.INSTANCE,
            com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler.MAID_BEACON,
            world,
            x,
            headY,
            z);
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (world.restoringBlockSnapshots) {
            super.breakBlock(world, x, y, z, block, meta);
            return;
        }
        if ((meta & UPPER_BIT) == 0) {
            if (world.getBlock(x, y + 1, z) == this && (world.getBlockMetadata(x, y + 1, z) & UPPER_BIT) != 0) {
                world.setBlockToAir(x, y + 1, z);
            }
        } else {
            // The upper tile owns the drop, even when the lower half initiated removal.
            if (!world.isRemote && world.getTileEntity(x, y, z) instanceof TileEntityMaidBeacon beacon) {
                ItemStack stack = new ItemStack(this);
                ItemMaidBeacon.saveSettings(stack, beacon);
                dropBlockAsItem(world, x, y, z, stack);
            }
            if (world.getBlock(x, y - 1, z) == this && (world.getBlockMetadata(x, y - 1, z) & UPPER_BIT) == 0) {
                world.setBlockToAir(x, y - 1, z);
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public int getMobilityFlag() {
        return 2;
    }
}
