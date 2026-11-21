package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;

/**
 * PORT: upstream {@code block/BlockGarageKit.java}. A one-block display stand
 * rendered by {@link com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGarageKitRenderer}.
 * Upstream can also be repainted with any spawn egg and turns into a garage
 * kit when a tiny statue burns; the burning conversion is ported, the spawn
 * egg repaint is not.
 */
public class BlockGarageKit extends Block {

    public BlockGarageKit() {
        super(Material.clay);
        setBlockName("touhou_little_maid.garage_kit");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":statue");
        setHardness(1.0F);
        setResistance(2.0F);
        setStepSound(Block.soundTypeGravel);
        setBlockBounds(0.25F, 0.0F, 0.25F, 0.75F, 1.0F, 0.75F);
        // 1.7.10 ItemBlock#getCreativeTab delegates to the block, so the block
        // has to point at the garage kit tab for the item to show up there.
        setCreativeTab(ModItems.GARAGE_KIT_TAB);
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
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityGarageKit();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityGarageKit) {
            int facing = 0;
            if (placer != null) {
                facing = ItemGarageKit.facingFromPlayer(placer);
            }
            ((TileEntityGarageKit) tile).setData(facing, ItemGarageKit.getMaidData(stack));
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityGarageKit && !world.isRemote) {
            dropBlockAsItem(world, x, y, z, ItemGarageKit.createItemStack((TileEntityGarageKit) tile));
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
