package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;

/**
 * PORT: upstream {@code block/BlockAltar.java}. Built by the gohei from red
 * wool and logs; each cell stores the original block so the whole altar can
 * be restored. Only the cell the player clicked renders the altar model.
 *
 * <p>
 * Upstream loads altar recipes from a JSON datapack; the 1.7.10 port defines
 * them in {@link AltarRecipes} and matches the raw materials placeholders by
 * hand-translated ore dictionary names.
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
            ItemStack held = player.getCurrentEquippedItem();
            ItemStack stored = held.copy();
            stored.stackSize = 1;
            altar.setInventorySlotContents(0, stored);
            if (!player.capabilities.isCreativeMode) {
                --held.stackSize;
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 1.0F, 1.0F);
            altarCraft(world, altar, player, x, y, z);
        }
        return true;
    }

    /**
     * PORT: upstream {@code altarCraft}. Collects the six pillar items,
     * matches {@link AltarRecipes}, spends power and spawns the result.
     */
    private void altarCraft(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        if (world.isRemote) {
            return;
        }
        List<ItemStack> inputs = collectInputs(world, altar);
        if (inputs.isEmpty()) {
            return;
        }
        AltarRecipe recipe = AltarRecipes.findMatch(inputs);
        if (recipe == null) {
            return;
        }
        if (PowerCapability.get(player) < recipe.getPowerCost()) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.altar.not_enough_power"));
            return;
        }
        PowerCapability.min(player, recipe.getPowerCost());
        int[] centre = getCentrePos(altar, y);
        recipe.spawnOutput(world, centre[0] + 0.5D, centre[1] + 2.0D, centre[2] + 0.5D, inputs);
        clearInputs(world, altar);
        spawnCraftParticles(world, centre[0], centre[1], centre[2]);
        world.playSoundEffect(centre[0] + 0.5D, centre[1] + 0.5D, centre[2] + 0.5D, "random.levelup", 1.0F, 1.0F);
    }

    private List<ItemStack> collectInputs(World world, TileEntityAltar altar) {
        List<ItemStack> inputs = new ArrayList<>();
        int[] placePos = altar.getCanPlaceItemPosList();
        for (int i = 0; i + 2 < placePos.length; i += 3) {
            TileEntity tile = world.getTileEntity(placePos[i], placePos[i + 1], placePos[i + 2]);
            if (tile instanceof TileEntityAltar) {
                ItemStack stack = ((TileEntityAltar) tile).getStorageItem();
                if (stack != null) {
                    inputs.add(stack);
                }
            }
        }
        return inputs;
    }

    private void clearInputs(World world, TileEntityAltar altar) {
        int[] placePos = altar.getCanPlaceItemPosList();
        for (int i = 0; i + 2 < placePos.length; i += 3) {
            TileEntity tile = world.getTileEntity(placePos[i], placePos[i + 1], placePos[i + 2]);
            if (tile instanceof TileEntityAltar) {
                TileEntityAltar other = (TileEntityAltar) tile;
                other.setInventorySlotContents(0, null);
                other.refresh();
                spawnCraftParticles(world, placePos[i], placePos[i + 1], placePos[i + 2]);
            }
        }
    }

    /** Centre of the torii layer two blocks below the clicked core. */
    private int[] getCentrePos(TileEntityAltar altar, int clickedY) {
        int[] list = altar.getBlockPosList();
        int y = clickedY - 2;
        int x = 0;
        int z = 0;
        for (int i = 0; i + 2 < list.length; i += 3) {
            if (list[i + 1] == y) {
                x += list[i];
                z += list[i + 2];
            }
        }
        return new int[] { x / 8, y, z / 8 };
    }

    private void spawnCraftParticles(World world, int x, int y, int z) {
        for (int i = 0; i < 5; ++i) {
            double xSpeed = world.rand.nextGaussian() * 0.02D;
            double ySpeed = world.rand.nextGaussian() * 0.02D;
            double zSpeed = world.rand.nextGaussian() * 0.02D;
            double px = x + world.rand.nextFloat() * 2.0F - 1.0D - xSpeed * 10.0D;
            double py = y + world.rand.nextFloat() - ySpeed * 10.0D;
            double pz = z + world.rand.nextFloat() * 2.0F - 1.0D - zSpeed * 10.0D;
            world.spawnParticle("cloud", px, py, pz, xSpeed, ySpeed, zSpeed);
            world.spawnParticle("largesmoke", px, py, pz, xSpeed, ySpeed, zSpeed);
        }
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
