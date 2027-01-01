package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;

/**
 * PORT: upstream {@code block/BlockSnackCabinet}. The 1.20 block stores
 * {@code FACING} / {@code TYPE} BlockState properties and opens a
 * {@code ChestMenu}; 1.7.10 stores facing in metadata and opens the vanilla
 * chest GUI through {@link MaidGuiHandler}.
 *
 * <p>
 * The visual TYPE is derived directly from the block above; registry-name
 * configuration replaces the upstream optional food-block tags.
 * </p>
 */
public class BlockSnackCabinet extends BlockContainer {

    public static final int TYPE_NONE = 0;
    public static final int TYPE_FULL = 1;
    public static final int TYPE_HALF = 2;

    public static int getTopType(World world, int x, int y, int z) {
        Block above = world.getBlock(x, y + 1, z);
        String id = Block.blockRegistry.getNameForObject(above);
        if (GeneralConfig.snackCabinetHalfBlocks.contains(id)) {
            return TYPE_HALF;
        }
        if (above == Blocks.cake || GeneralConfig.snackCabinetFullBlocks.contains(id)) {
            return TYPE_FULL;
        }
        return TYPE_NONE;
    }

    private static final int[] FACING_BY_YAW = { 1, 2, 0, 3 };

    public BlockSnackCabinet() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(3.0F));
        setStepSound(BlockSnackCabinet.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setBlockName("touhou_little_maid.snack_cabinet");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":snack_cabinet");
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
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new TileEntitySnackCabinet();
    }

    @Override
    public boolean hasComparatorInputOverride() {
        return true;
    }

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof IInventory ? Container.calcRedstoneFromInventory((IInventory) tile) : 0;
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        world.setBlockMetadataWithNotify(x, y, z, FACING_BY_YAW[yawIndex], 2);
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntitySnackCabinet && stack.hasDisplayName()) {
            ((TileEntitySnackCabinet) tile).setCustomName(stack.getDisplayName());
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        // Let a block item placed on the lid go through instead of opening the GUI.
        ItemStack held = player.getHeldItem();
        if (side == 1 && held != null && held.getItem() instanceof ItemBlock) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntitySnackCabinet)) {
            return false;
        }
        player.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.SNACK_CABINET, world, x, y, z);
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, net.minecraft.block.Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntitySnackCabinet) {
            TileEntitySnackCabinet cabinet = (TileEntitySnackCabinet) tile;
            for (int i = 0; i < cabinet.getSizeInventory(); ++i) {
                ItemStack stack = cabinet.getStackInSlot(i);
                if (stack != null) {
                    dropBlockAsItem(world, x, y, z, stack);
                }
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
