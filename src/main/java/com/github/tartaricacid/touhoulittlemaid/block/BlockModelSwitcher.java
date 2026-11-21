package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

/**
 * PORT: upstream {@code block/BlockModelSwitcher.java}. Upstream switches a
 * maid between presets (model, name, facing) when a redstone pulse arrives and
 * edits the presets in a GUI. The 1.7.10 port cycles the maid's built-in skin
 * on a pulse or right click, and binds the maid by right-clicking her with the
 * model switcher item.
 */
public class BlockModelSwitcher extends Block {

    private static final int META_FACING_MASK = 3;

    public BlockModelSwitcher() {
        super(Material.rock);
        setBlockName("touhou_little_maid.model_switcher");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":model_switcher");
        setHardness(50.0F);
        setResistance(1200.0F);
        setStepSound(Block.soundTypeStone);
        // ItemBlock#getCreativeTab delegates to the block on 1.7.10.
        setCreativeTab(ModItems.TAB);
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityModelSwitcher();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        int facing = 0;
        if (placer != null) {
            facing = MathHelper.floor_double((placer.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        }
        world.setBlockMetadataWithNotify(x, y, z, facing & META_FACING_MASK, 2);
        TileEntity tile = world.getTileEntity(x, y, z);
        ItemStack held = placer instanceof EntityPlayer ? ((EntityPlayer) placer).getCurrentEquippedItem() : null;
        if (tile instanceof TileEntityModelSwitcher && held != null && held.getItem() instanceof ItemModelSwitcher) {
            UUID uuid = ItemModelSwitcher.getBoundUuid(held);
            if (uuid != null) {
                ((TileEntityModelSwitcher) tile).setUuid(uuid);
            }
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityModelSwitcher)) {
            return false;
        }
        TileEntityModelSwitcher switcher = (TileEntityModelSwitcher) tile;
        ItemStack held = player.getCurrentEquippedItem();
        if (player.isSneaking() && held != null && held.getItem() instanceof ItemModelSwitcher) {
            UUID uuid = ItemModelSwitcher.getBoundUuid(held);
            if (uuid != null && !world.isRemote) {
                switcher.setUuid(uuid);
                player.addChatMessage(
                    new net.minecraft.util.ChatComponentTranslation("message.touhou_little_maid.model_switcher.bound"));
            }
            return true;
        }
        if (!world.isRemote) {
            cycleSkin(world, switcher, player);
        }
        return true;
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
        if (world.isRemote) {
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityModelSwitcher)) {
            return;
        }
        TileEntityModelSwitcher switcher = (TileEntityModelSwitcher) tile;
        boolean hasSignal = world.isBlockIndirectlyGettingPowered(x, y, z);
        if (switcher.isPowered() != hasSignal) {
            switcher.setPowered(hasSignal);
            if (hasSignal) {
                cycleSkin(world, switcher, null);
            }
        }
    }

    private static void cycleSkin(World world, TileEntityModelSwitcher switcher, EntityPlayer player) {
        UUID uuid = switcher.getUuid();
        if (uuid == null) {
            if (player != null) {
                player.addChatMessage(
                    new net.minecraft.util.ChatComponentTranslation(
                        "message.touhou_little_maid.model_switcher.not_bound"));
            }
            return;
        }
        EntityMaid maid = findMaid(world, uuid);
        if (maid == null) {
            return;
        }
        java.util.List<String> skins = MaidSkins.getAll();
        if (skins.isEmpty()) {
            return;
        }
        int current = skins.indexOf(maid.getSkinId());
        int next = (current + 1) % skins.size();
        maid.setSkinId(skins.get(next));
        switcher.setIndex(next);
    }

    private static EntityMaid findMaid(World world, UUID uuid) {
        for (Object obj : world.loadedEntityList) {
            if (obj instanceof EntityMaid) {
                EntityMaid maid = (EntityMaid) obj;
                if (maid.isEntityAlive() && maid.getUniqueID()
                    .equals(uuid)) {
                    return maid;
                }
            }
        }
        return null;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityModelSwitcher && !world.isRemote) {
            dropBlockAsItem(world, x, y, z, ItemModelSwitcher.createItemStack((TileEntityModelSwitcher) tile));
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
