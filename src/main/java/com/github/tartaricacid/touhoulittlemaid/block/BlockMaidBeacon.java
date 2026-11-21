package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

/**
 * PORT: upstream {@code block/BlockMaidBeacon}. The 1.20 block uses a
 * {@code POSITION} enum in its BlockState; 1.7.10 metadata uses bit 3 for the
 * upper half and bit 2 to tell the N-S upper model from the W-E one.
 *
 * <p>
 * Upstream opens a GUI to pick the effect; 1.7.10 uses right-click to cycle
 * effects and shift-right-click to store one power point. Absorbing power
 * points and applying the effect are unchanged.
 * </p>
 */
public class BlockMaidBeacon extends Block {

    private static final int UPPER_BIT = 8;
    private static final int WIDE_BIT = 4;
    private static final int EFFECT_COUNT = 5;

    public BlockMaidBeacon() {
        super(Material.wood);
        setHardness(2.0F);
        setResistance(2.0F);
        setStepSound(Block.soundTypeWood);
        setCreativeTab(ModItems.TAB);
        setLightOpacity(0);
        setBlockName("touhou_little_maid.maid_beacon");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":maid_beacon");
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
            setBlockBounds(6.5F / 16.0F, 0.0F, 6.5F / 16.0F, 9.5F / 16.0F, 1.0F, 9.5F / 16.0F);
        } else {
            setBlockBounds(3.0F / 16.0F, 0.0F, 3.0F / 16.0F, 13.0F / 16.0F, 1.0F, 13.0F / 16.0F);
        }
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
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int yawIndex = MathHelper.floor_double(placer.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
        int wide = (yawIndex % 2 == 0) ? 0 : WIDE_BIT;
        if (y + 1 < world.getHeight() && world.getBlock(x, y + 1, z)
            .isReplaceable(world, x, y + 1, z)) {
            world.setBlock(x, y + 1, z, this, UPPER_BIT | wide, 3);
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
            TileEntity tile = world.getTileEntity(x, y + 1, z);
            if (tile instanceof TileEntityMaidBeacon) {
                ((TileEntityMaidBeacon) tile).setStoragePower(ItemMaidBeacon.getStoragePower(stack));
            }
        } else {
            world.setBlockToAir(x, y, z);
            ItemStack drop = new ItemStack(this);
            ItemMaidBeacon.setStoragePower(drop, ItemMaidBeacon.getStoragePower(stack));
            dropBlockAsItem(world, x, y, z, drop);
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
        TileEntityMaidBeacon beacon = (TileEntityMaidBeacon) tile;
        if (player.isSneaking()) {
            float power = PowerCapability.get(player);
            if (power >= 0.01F && beacon.getStoragePower() + 0.01F <= TileEntityMaidBeacon.MAX_STORAGE) {
                PowerCapability.min(player, 0.01F);
                beacon.setStoragePower(beacon.getStoragePower() + 0.01F);
                player.addChatComponentMessage(
                    new ChatComponentTranslation(
                        "message.touhou_little_maid.maid_beacon.store",
                        String.format("%.2f", beacon.getStoragePower())));
            }
        } else {
            int index = beacon.getPotionIndex() + 1;
            if (index >= EFFECT_COUNT) {
                index = -1;
            }
            beacon.setPotionIndex(index);
            player.addChatComponentMessage(
                new ChatComponentTranslation(
                    "message.touhou_little_maid.maid_beacon.effect",
                    index < 0 ? "—" : String.valueOf(index + 1)));
        }
        return true;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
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
    public void dropBlockAsItemWithChance(World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (world.isRemote) {
            return;
        }
        int headY = (meta & UPPER_BIT) != 0 ? y : y + 1;
        TileEntity tile = world.getTileEntity(x, headY, z);
        ItemStack stack = new ItemStack(this);
        if (tile instanceof TileEntityMaidBeacon) {
            ItemMaidBeacon.setStoragePower(stack, ((TileEntityMaidBeacon) tile).getStoragePower());
        }
        dropBlockAsItem(world, x, y, z, stack);
    }
}
