package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;

/**
 * PORT: upstream {@code block/BlockAltar.java}. Built by the gohei from red
 * wool and logs; each cell stores the original block so the whole altar can
 * be restored. Only the cell the player clicked renders the altar model.
 *
 * <p>
 * The altar recipe system ({@code AltarRecipe} + {@code InitRecipes}) lands in
 * a follow-up slice; for now items can be placed on and taken from the pillars.
 * </p>
 */
public class BlockAltar extends Block {

    public BlockAltar() {
        super(Material.rock);
        setBlockName("touhou_little_maid.altar");
        setBlockTextureName("wool_colored_red");
        setHardness(2.0F);
        setResistance(2.0F);
        setStepSound(Block.soundTypeStone);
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
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityAltar();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityAltar)) {
            return false;
        }
        TileEntityAltar altar = (TileEntityAltar) tile;
        if (!altar.isCanPlaceItem()) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (player.isSneaking() || held == null) {
            return takeOutItem(world, altar, player, x, y, z);
        }
        return takeInItem(world, altar, player, x, y, z);
    }

    private boolean takeOutItem(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        if (altar.getStorageItem() == null) {
            return false;
        }
        if (!world.isRemote) {
            ItemStack extracted = altar.decrStackSize(0, 1);
            if (extracted != null) {
                if (!player.inventory.addItemStackToInventory(extracted)) {
                    player.dropPlayerItemWithRandomChoice(extracted, false);
                }
                world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.pop", 1.0F, 1.0F);
                altarCraft(world, altar, player, x, y, z);
            }
        }
        return true;
    }

    private boolean takeInItem(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        if (altar.getStorageItem() != null) {
            return false;
        }
        if (!world.isRemote) {
            ItemStack stored = player.getCurrentEquippedItem()
                .copy();
            stored.stackSize = 1;
            altar.setInventorySlotContents(0, stored);
            if (!player.capabilities.isCreativeMode) {
                --player.getCurrentEquippedItem().stackSize;
            }
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 1.0F, 1.0F);
            altarCraft(world, altar, player, x, y, z);
        }
        return true;
    }

    /**
     * PORT: upstream {@code altarCraft} consults the {@code AltarRecipe}
     * registry. The recipe registry is ported in a follow-up slice.
     */
    private void altarCraft(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        // TODO(altar recipes): match AltarRecipeInventory against the recipe list.
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityAltar) {
            TileEntityAltar altar = (TileEntityAltar) tile;
            if (!world.isRemote) {
                ItemStack storage = altar.getStorageItem();
                if (storage != null) {
                    dropBlockAsItem(world, x, y + 1, z, storage);
                }
                restoreStorageBlock(world, x, y, z, altar);
                dropBlockAsItem(world, x, y, z, new ItemStack(altar.getStorageBlock(), 1, altar.getStorageMeta()));
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    public void onBlockExploded(World world, int x, int y, int z, Explosion explosion) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityAltar && !world.isRemote) {
            restoreStorageBlock(world, x, y, z, (TileEntityAltar) tile);
        }
        super.onBlockExploded(world, x, y, z, explosion);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        // The altar item itself is never dropped; breakBlock restores and
        // drops the original blocks instead.
    }

    private void restoreStorageBlock(World world, int x, int y, int z, TileEntityAltar altar) {
        int[] list = altar.getBlockPosList();
        for (int i = 0; i + 2 < list.length; i += 3) {
            int px = list[i];
            int py = list[i + 1];
            int pz = list[i + 2];
            if (px == x && py == y && pz == z) {
                continue;
            }
            TileEntity other = world.getTileEntity(px, py, pz);
            if (other instanceof TileEntityAltar) {
                TileEntityAltar otherAltar = (TileEntityAltar) other;
                world.setBlock(px, py, pz, otherAltar.getStorageBlock(), otherAltar.getStorageMeta(), 3);
            }
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 1.5F, 1.0F);
    }
}
