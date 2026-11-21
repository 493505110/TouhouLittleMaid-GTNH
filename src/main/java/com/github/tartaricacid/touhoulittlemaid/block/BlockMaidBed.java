package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemDye;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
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
    private static final boolean[] AVAILABLE_DYE = new boolean[16];
    static {
        for (int color : new int[] { 0, 15, 4, 11, 13, 10, 6 }) {
            AVAILABLE_DYE[color] = true;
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

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 9.0F / 16.0F, 1.0F);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return (metadata & HEAD_BIT) != 0;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityMaidBed();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int facing = FACING_BY_YAW[yawIndex];
        int headX = x + DX[facing];
        int headZ = z + DZ[facing];
        if (world.getBlock(headX, y, headZ)
            .isReplaceable(world, headX, y, headZ)) {
            world.setBlock(headX, y, headZ, this, facing | HEAD_BIT, 3);
            world.setBlockMetadataWithNotify(x, y, z, facing, 3);
            TileEntity head = world.getTileEntity(headX, y, headZ);
            if (head instanceof TileEntityMaidBed) {
                ((TileEntityMaidBed) head).setColor(ItemMaidBed.getColor(stack));
            }
        } else {
            world.setBlockToAir(x, y, z);
            ItemStack drop = new ItemStack(this);
            ItemMaidBed.setColor(drop, ItemMaidBed.getColor(stack));
            dropBlockAsItem(world, x, y, z, drop);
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
        int dye = held.getItemDamage() & 15;
        if (!AVAILABLE_DYE[dye]) {
            return false;
        }
        int meta = world.getBlockMetadata(x, y, z);
        int facing = meta & 3;
        int headX = (meta & HEAD_BIT) != 0 ? x : x + DX[facing];
        int headZ = (meta & HEAD_BIT) != 0 ? z : z + DZ[facing];
        TileEntity head = world.getTileEntity(headX, y, headZ);
        if (!(head instanceof TileEntityMaidBed)) {
            return false;
        }
        TileEntityMaidBed bed = (TileEntityMaidBed) head;
        if (bed.getColor() == dye) {
            return false;
        }
        bed.setColor(dye);
        if (!player.capabilities.isCreativeMode) {
            if (--held.stackSize <= 0) {
                player.destroyCurrentEquippedItem();
            }
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        int facing = meta & 3;
        if ((meta & HEAD_BIT) == 0) {
            int headX = x + DX[facing];
            int headZ = z + DZ[facing];
            if (world.getBlock(headX, y, headZ) == this) {
                world.setBlockToAir(headX, y, headZ);
            }
        } else {
            int footX = x - DX[facing];
            int footZ = z - DZ[facing];
            if (world.getBlock(footX, y, footZ) == this) {
                world.setBlockToAir(footX, y, footZ);
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (world.isRemote) {
            return;
        }
        int facing = meta & 3;
        int headX = (meta & HEAD_BIT) != 0 ? x : x + DX[facing];
        int headZ = (meta & HEAD_BIT) != 0 ? z : z + DZ[facing];
        TileEntity head = world.getTileEntity(headX, y, headZ);
        ItemStack stack = new ItemStack(this);
        if (head instanceof TileEntityMaidBed) {
            ItemMaidBed.setColor(stack, ((TileEntityMaidBed) head).getColor());
        }
        dropBlockAsItem(world, x, y, z, stack);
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
                world.setBlockMetadataWithNotify(x, y, z, occupied ? meta | OCCUPIED_BIT : meta & ~OCCUPIED_BIT, 2);
            }
        }
    }

    public static boolean isOccupied(int meta) {
        return (meta & OCCUPIED_BIT) != 0;
    }
}
