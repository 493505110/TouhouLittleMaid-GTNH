package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;

/**
 * PORT: upstream {@code block/BlockJoy}. 1.20 uses {@code BlockState}
 * properties; 1.7.10 stores the horizontal facing in metadata
 * (0=north, 1=south, 2=west, 3=east). Right-clicking with an empty hand spawns
 * an {@link EntitySit} and mounts the player on it.
 */
public abstract class BlockJoy extends Block {

    protected BlockJoy() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(3.0F));
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
    }

    /** Vertical offset of the seat inside the block, in blocks. */
    protected abstract double sitY();

    /** Upstream {@code Type#getTypeName}; read by {@code EntitySit}. */
    protected abstract String getTypeName();

    public final String joyType() {
        return getTypeName();
    }

    /** Upstream {@code sitYRot()}. */
    protected abstract int sitYRot();

    protected abstract TileEntityJoy newTileEntity();

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return newTileEntity();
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

    /** PORT: upstream BlockJoy#isPathfindable returns true for all joy blocks. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return true;
    }

    /**
     * The visible model is drawn by the block entity renderer, so the block
     * itself must not be rendered.
     */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        // yawIndex 0=south, 1=west, 2=north, 3=east; store the opposite side.
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int[] facing = { 0, 3, 1, 2 };
        world.setBlockMetadataWithNotify(x, y, z, facing[yawIndex], 2);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        if (player.getHeldItem() != null) {
            return false;
        }
        return trySit(world, x, y, z, player);
    }

    /** Shared, server-side entry point for player interaction and maid home AI. */
    public boolean trySit(World world, int x, int y, int z, EntityLivingBase passenger) {
        // PORT: upstream player startRiding changes vehicles; AI boarding still requires an unmounted maid.
        if (world.isRemote || passenger.ridingEntity != null && !(passenger instanceof EntityPlayer)
            || !passenger.isEntityAlive()
            || passenger instanceof EntityMaid maid && maid.isBoardingOnCooldown()) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityJoy)) {
            return false;
        }
        TileEntityJoy joy = (TileEntityJoy) tile;
        if (EntitySit.hasSeat(world, x, y, z, getTypeName())) {
            return false;
        }
        EntitySit sit = new EntitySit(world, x + 0.5D, y + sitY(), z + 0.5D, getTypeName(), x, y, z);
        sit.rotationYaw = sitYaw(world.getBlockMetadata(x, y, z));
        // PORT: upstream BlockJoy continues to record and mount the seat even when a join listener cancels it.
        world.spawnEntityInWorld(sit);
        joy.setSitEntityId(sit.getEntityId());
        passenger.mountEntity(sit);
        if (passenger instanceof EntityMaid maid && maid.ridingEntity == sit) {
            MaidAchievements.MAID_SIT_JOY.award(maid.getOwner());
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityJoy) {
            int sitId = ((TileEntityJoy) tile).getSitEntityId();
            Entity sit = null;
            if (sitId != -1) {
                sit = world.getEntityByID(sitId);
            }
            // PORT: the runtime id is deliberately not persisted across a 1.7.10
            // world reload; use EntitySit's saved block coordinates as the same
            // persistent association used by upstream's UUID lookup.
            if (!(sit instanceof EntitySit)) {
                sit = EntitySit.findSeat(world, x, y, z, getTypeName());
            }
            if (sit instanceof EntitySit) {
                sit.setDead();
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }

    /**
     * Upstream {@code state.getValue(FACING).getOpposite().toYRot() + sitYRot()}.
     * {@code Direction#toYRot} is south=0, west=90, north=180, east=270.
     */
    protected int sitYaw(int meta) {
        int[] oppositeYaw = { 0, 180, 270, 90 };
        return oppositeYaw[meta & 3] + sitYRot();
    }
}
