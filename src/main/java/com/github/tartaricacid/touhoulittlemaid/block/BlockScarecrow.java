package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.ScarecrowIndex;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockScarecrow}. The 1.20 double block uses
 * {@code DoubleBlockHalf} in a BlockState; 1.7.10 encodes it in metadata:
 * bit 3 is the upper half, bits 0-1 are the horizontal facing
 * (0=north, 1=south, 2=west, 3=east).
 *
 * <p>
 * Upstream also registers a POI type so the fairy maid avoids spawning near
 * it. 1.7.10 indexes scarecrows by loaded chunk.
 * </p>
 */
public class BlockScarecrow extends Block {

    private static final int UPPER_BIT = 8;
    // PORT: upstream BlockScarecrow#getShape — preserve its stepped lower half and rotated upper half.
    private static final BlockCollisionShape LOWER_SHAPE = new BlockCollisionShape(
        new double[] { 1, 0, 1, 15, 4, 15 },
        new double[] { 2, 4, 2, 14, 8, 14 },
        new double[] { 4.5, 8, 4.5, 11.5, 16, 11.5 });
    private static final BlockCollisionShape[] UPPER_SHAPES = {
        new BlockCollisionShape(new double[] { 4, 0, 7.5, 12, 7.5, 13.5 }),
        new BlockCollisionShape(new double[] { 4, 0, 2.5, 12, 7.5, 8.5 }),
        new BlockCollisionShape(new double[] { 7.5, 0, 4, 13.5, 7.5, 12 }),
        new BlockCollisionShape(new double[] { 2.5, 0, 4, 8.5, 7.5, 12 }) };
    public static int renderId;
    private IIcon lowerModelIcon;
    private IIcon upperModelIcon;

    public BlockScarecrow() {
        super(Material.wood);
        setHardness(0.2F);
        setStepSound(Block.soundTypeGrass);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.scarecrow");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":scarecrow");
    }

    @Override
    public int getRenderType() {
        return renderId;
    }

    @Override
    public int getRenderBlockPass() {
        return 1;
    }

    @Override
    public void registerBlockIcons(IIconRegister iconRegister) {
        super.registerBlockIcons(iconRegister);
        // The lower and upper model files intentionally reference the opposite-named texture.
        lowerModelIcon = iconRegister.registerIcon(TouhouLittleMaid.MOD_ID + ":scarecrow_upper");
        upperModelIcon = iconRegister.registerIcon(TouhouLittleMaid.MOD_ID + ":scarecrow_lower");
    }

    public IIcon getModelIcon(boolean upper) {
        return upper ? upperModelIcon : lowerModelIcon;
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
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        // PORT: upstream placement uses the player's horizontal direction, without the usual opposite-facing rule.
        int[] facing = { 1, 2, 0, 3 };
        int meta = facing[yawIndex];
        if (y + 1 < world.getHeight() && world.getBlock(x, y + 1, z)
            .isReplaceable(world, x, y + 1, z)) {
            world.setBlock(x, y + 1, z, this, meta | UPPER_BIT, 2);
            world.setBlockMetadataWithNotify(x, y, z, meta, 2);
        } else {
            // No room for the upper half: undo the placement and drop the item.
            world.setBlockToAir(x, y, z);
            dropBlockAsItem(world, x, y, z, 0, 0);
        }
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        ScarecrowIndex.blockChanged(world, x, y, z, true);
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        ScarecrowIndex.blockChanged(world, x, y, z, false);
        // Remove the other half without spawning a second item.
        if ((meta & UPPER_BIT) == 0) {
            if (world.getBlock(x, y + 1, z) == this) {
                world.setBlockToAir(x, y + 1, z);
            }
        } else if (world.getBlock(x, y - 1, z) == this) {
            world.setBlockToAir(x, y - 1, z);
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        getShape(world, x, y, z).setBounds(this);
    }

    private BlockCollisionShape getShape(IBlockAccess world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        return (meta & UPPER_BIT) == 0 ? LOWER_SHAPE : UPPER_SHAPES[meta & 3];
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return getShape(world, x, y, z).bounds(x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask,
        List<AxisAlignedBB> result, Entity entity) {
        getShape(world, x, y, z).addCollisionBoxes(x, y, z, mask, result);
    }

    @Override
    public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
        return getShape(world, x, y, z).rayTrace(x, y, z, start, end);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return getShape(world, x, y, z).bounds(x, y, z);
    }
}
