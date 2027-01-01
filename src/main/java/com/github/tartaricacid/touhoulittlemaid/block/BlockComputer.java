package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockComputer.java}. Native collision lists and
 * ray primitives preserve the four cuboids of the upstream VoxelShape.
 */
public class BlockComputer extends BlockJoy {

    private static final BlockCollisionShape SHAPE = new BlockCollisionShape(
        new double[] { 0, 0, 0, 16, 3, 16 },
        new double[] { 6, 3, 6, 10, 9, 10 },
        new double[] { 1, 9, 1, 15, 12, 15 },
        new double[] { 0, 12, 0, 16, 14, 16 });

    public BlockComputer() {
        setBlockName("touhou_little_maid.computer");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":computer");
        SHAPE.setBounds(this);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        SHAPE.setBounds(this);
    }

    /** PORT: upstream BlockComputer explicitly remains non-pathfindable. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        return SHAPE.bounds(x, y, z);
    }

    @Override
    public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask,
        List<AxisAlignedBB> result, Entity entity) {
        SHAPE.addCollisionBoxes(x, y, z, mask, result);
    }

    @Override
    public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 start, Vec3 end) {
        return SHAPE.rayTrace(x, y, z, start, end);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        return SHAPE.bounds(x, y, z);
    }

    @Override
    protected double sitY() {
        return 1.0D;
    }

    @Override
    protected String getTypeName() {
        return "Computer";
    }

    @Override
    protected int sitYRot() {
        return 180;
    }

    @Override
    protected TileEntityJoy newTileEntity() {
        return new TileEntityComputer();
    }
}
