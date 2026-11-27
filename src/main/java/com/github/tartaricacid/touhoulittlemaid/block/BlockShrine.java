package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;

/**
 * PORT: upstream {@code block/BlockShrine.java}. A single block: insert a
 * maid film, then right-click empty-handed to revive the maid at the cost of
 * health. Sneak-right-click takes the film back.
 */
public class BlockShrine extends Block {

    public BlockShrine() {
        super(Material.wood);
        setBlockName("touhou_little_maid.shrine");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":shrine");
        setHardness(2.0F);
        setResistance(3.0F);
        setStepSound(Block.soundTypeWood);
        // ItemBlock#getCreativeTab delegates to the block on 1.7.10.
        setCreativeTab(ModItems.TAB);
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
        return new TileEntityShrine();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int facing = 0;
        if (placer != null) {
            facing = MathHelper.floor_double((placer.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        }
        world.setBlockMetadataWithNotify(x, y, z, facing, 2);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityShrine)) {
            return false;
        }
        TileEntityShrine shrine = (TileEntityShrine) tile;
        ItemStack held = player.getCurrentEquippedItem();
        if (player.isSneaking()) {
            if (!shrine.isEmpty()) {
                if (!world.isRemote) {
                    ItemStack storage = shrine.extractStorageItem();
                    if (!player.inventory.addItemStackToInventory(storage)) {
                        player.dropPlayerItemWithRandomChoice(storage, false);
                    }
                    world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.pop", 1.0F, 1.0F);
                }
                return true;
            }
            return false;
        }
        if (shrine.isEmpty()) {
            if (shrine.canInsert(held)) {
                if (!world.isRemote) {
                    ItemStack stored = held.copy();
                    stored.stackSize = 1;
                    shrine.insertStorageItem(stored);
                    if (!player.capabilities.isCreativeMode) {
                        --held.stackSize;
                    }
                    world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 1.0F, 1.0F);
                }
                return true;
            }
            if (!world.isRemote) {
                player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.shrine.not_film"));
            }
            return false;
        }
        if (held == null) {
            if (!world.isRemote) {
                if (!player.capabilities.isCreativeMode) {
                    if (player.getHealth() < player.getMaxHealth() / 2.0F + 1.0F) {
                        player.addChatMessage(
                            new ChatComponentTranslation("message.touhou_little_maid.shrine.health_low"));
                        return true;
                    }
                }
                ItemStack film = shrine.getStorageItem();
                if (ItemFilm.filmToMaid(film, world, x, y + 1, z, player)) {
                    if (!player.capabilities.isCreativeMode) {
                        player.setHealth(0.25F);
                    }
                    shrine.extractStorageItem();
                    MaidAchievements.SHRINE_REBORN_MAID.award(player);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityShrine && !world.isRemote) {
            ItemStack storage = ((TileEntityShrine) tile).getStorageItem();
            if (storage != null) {
                dropBlockAsItem(world, x, y + 1, z, storage);
            }
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
