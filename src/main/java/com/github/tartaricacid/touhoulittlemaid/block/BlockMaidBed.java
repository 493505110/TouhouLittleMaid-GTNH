package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemDye;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBed;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;

/**
 * PORT: upstream {@code block/BlockMaidBed}. The 1.20 block uses
 * {@code BedPart} / {@code OCCUPIED} BlockState properties and a TESR; on
 * 1.7.10 metadata carries them (bits 0-1 facing, bit 2 occupied, bit 3 head)
 * and the colored bedrock model is drawn by a TESR.
 *
 * <p>
 * The rest task links a sleeping maid to the head block with a seat entity.
 * </p>
 */
public class BlockMaidBed extends Block {

    private static final int HEAD_BIT = 8;
    private static final int OCCUPIED_BIT = 4;
    private static final int[] FACING_BY_YAW = { 1, 2, 0, 3 };
    private static final int[] DX = { 0, 0, -1, 1 };
    private static final int[] DZ = { -1, 1, 0, 0 };
    /** Upstream {@code AVAILABLE_COLOR}: white, black, yellow, blue, green, purple, pink. */
    private static final boolean[] AVAILABLE_COLORS = new boolean[16];
    static {
        for (int color : new int[] { 0, 15, 4, 11, 13, 10, 6 }) {
            AVAILABLE_COLORS[color] = true;
        }
    }

    public BlockMaidBed() {
        super(Material.wood);
        setHardness(0.2F);
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.maid_bed");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":maid_bed");
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    // PORT: upstream BlockMaidBed#getPistonPushReaction returns DESTROY, including the head tile.
    @Override
    public int getMobilityFlag() {
        return 1;
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 9.0F / 16.0F, 1.0F);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        // PORT: upstream BlockMaidBed#getShape — native collision queries do not refresh shared bounds.
        return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 9.0D / 16.0D, z + 1);
    }

    /** PORT: upstream BlockMaidBed#isPathfindable always returns false. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return (metadata & HEAD_BIT) != 0;
    }

    // PORT: upstream BlockMaidBed#fallOn — the native living fall calculation follows this callback.
    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float fallDistance) {
        entity.fallDistance *= 0.5F;
        super.onFallenUpon(world, x, y, z, entity, fallDistance * 0.5F);
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityMaidBed();
    }

    private static int facingFor(EntityLivingBase placer) {
        return FACING_BY_YAW[MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3];
    }

    public static boolean hasRoomForHead(World world, int x, int y, int z, EntityLivingBase placer) {
        int facing = facingFor(placer);
        int hx = x + DX[facing];
        int hz = z + DZ[facing];
        return world.getBlock(hx, y, hz)
            .isReplaceable(world, hx, y, hz);
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int facing = facingFor(placer);
        int headX = x + DX[facing];
        int headZ = z + DZ[facing];
        world.setBlockMetadataWithNotify(x, y, z, facing, 2);
        if (!hasRoomForHead(world, x, y, z, placer) || !world.setBlock(headX, y, headZ, this, facing | HEAD_BIT, 3)) {
            world.setBlockToAir(x, y, z);
            return;
        }
        if (world.getTileEntity(headX, y, headZ) instanceof TileEntityMaidBed head) {
            head.setColor(ItemMaidBed.getColor(stack));
        }
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block changed) {
        if (world.isRemote || world.restoringBlockSnapshots) return;
        int meta = world.getBlockMetadata(x, y, z);
        int facing = meta & 3;
        int step = (meta & HEAD_BIT) == 0 ? 1 : -1;
        int px = x + step * DX[facing];
        int pz = z + step * DZ[facing];
        int partner = world.getBlockMetadata(px, y, pz);
        if (world.getBlock(px, y, pz) != this || (partner & ~OCCUPIED_BIT) != ((meta ^ HEAD_BIT) & ~OCCUPIED_BIT)) {
            world.setBlockToAir(x, y, z);
        } else if (isOccupied(meta) != isOccupied(partner)) {
            world.setBlockMetadataWithNotify(x, y, z, meta ^ OCCUPIED_BIT, 2);
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemDye)) {
            return false;
        }
        // PORT: ItemDye uses the reverse of wool metadata / upstream DyeColor IDs.
        int color = 15 - (held.getItemDamage() & 15);
        if (!AVAILABLE_COLORS[color]) {
            return false;
        }
        TileEntityMaidBed bed = getBedHead(world, x, y, z, world.getBlockMetadata(x, y, z));
        if (bed == null || bed.getColor() == color) {
            return false;
        }
        bed.setColor(color);
        if (!player.capabilities.isCreativeMode) {
            if (--held.stackSize <= 0) {
                player.destroyCurrentEquippedItem();
            }
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        if (world.restoringBlockSnapshots) {
            super.breakBlock(world, x, y, z, block, meta);
            return;
        }
        int facing = meta & 3;
        if ((meta & HEAD_BIT) == 0) {
            int headX = x + DX[facing];
            int headZ = z + DZ[facing];
            if (world.getBlock(headX, y, headZ) == this
                && (world.getBlockMetadata(headX, y, headZ) & (HEAD_BIT | 3)) == (HEAD_BIT | facing)) {
                world.setBlockToAir(headX, y, headZ);
            }
        } else {
            int footX = x - DX[facing];
            int footZ = z - DZ[facing];
            if (world.getBlock(footX, y, footZ) == this
                && (world.getBlockMetadata(footX, y, footZ) & (HEAD_BIT | 3)) == facing) {
                world.setBlockToAir(footX, y, footZ);
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        // Forge calls harvestBlock after this hook. Keep the head and its color until then.
        return willHarvest || super.removedByPlayer(world, player, x, y, z, false);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        super.harvestBlock(world, player, x, y, z, meta);
        if (world.getBlock(x, y, z) == this) {
            world.setBlockToAir(x, y, z);
        }
    }

    @Override
    public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        ArrayList<ItemStack> drops = new ArrayList<>(1);
        drops.add(getColoredStack(world, x, y, z, meta));
        return drops;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return getColoredStack(world, x, y, z, world.getBlockMetadata(x, y, z));
    }

    private ItemStack getColoredStack(World world, int x, int y, int z, int meta) {
        ItemStack stack = new ItemStack(this);
        TileEntityMaidBed bed = getBedHead(world, x, y, z, meta);
        if (bed != null) {
            ItemMaidBed.setColor(stack, bed.getColor());
        }
        return stack;
    }

    private TileEntityMaidBed getBedHead(World world, int x, int y, int z, int meta) {
        int facing = meta & 3;
        int headX = (meta & HEAD_BIT) != 0 ? x : x + DX[facing];
        int headZ = (meta & HEAD_BIT) != 0 ? z : z + DZ[facing];
        int headMeta = world.getBlockMetadata(headX, y, headZ);
        if (world.getBlock(headX, y, headZ) == this && (headMeta & (HEAD_BIT | 3)) == (HEAD_BIT | facing)
            && world.getTileEntity(headX, y, headZ) instanceof TileEntityMaidBed bed) {
            return bed;
        }
        return null;
    }

    public static float sleepYaw(int meta) {
        return switch (meta & 3) {
            case 0 -> 180.0F;
            case 2 -> 90.0F;
            case 3 -> -90.0F;
            default -> 0.0F;
        };
    }

    public static void setOccupied(World world, int x, int y, int z, boolean occupied) {
        if (world.blockExists(x, y, z) && world.getBlock(x, y, z) == ModBlocks.MAID_BED) {
            int meta = world.getBlockMetadata(x, y, z);
            if ((meta & HEAD_BIT) != 0 && isOccupied(meta) != occupied) {
                world.setBlockMetadataWithNotify(x, y, z, occupied ? meta | OCCUPIED_BIT : meta & ~OCCUPIED_BIT, 3);
            }
        }
    }

    public static boolean isOccupied(int meta) {
        return (meta & OCCUPIED_BIT) != 0;
    }
}
