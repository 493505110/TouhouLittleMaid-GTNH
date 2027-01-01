package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;
import com.github.tartaricacid.touhoulittlemaid.util.PlayerItemReturn;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockShrine.java}. A single block: insert a
 * maid film, then right-click empty-handed to revive the maid at the cost of
 * health. Sneak-right-click takes the film back.
 */
public class BlockShrine extends Block {

    // PORT: upstream BlockShrine#getShape retains each step for collision and ray tracing.
    private static final BlockCollisionShape SHAPE = new BlockCollisionShape(
        new double[] { 0, 0, 0, 16, 5, 16 },
        new double[] { 2, 5, 2, 14, 10, 14 },
        new double[] { 4, 10, 4, 12, 16, 12 });

    public BlockShrine() {
        super(Material.wood);
        setBlockName("touhou_little_maid.shrine");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":shrine");
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(3.0F));
        setStepSound(Block.soundTypeWood);
        // ItemBlock#getCreativeTab delegates to the block on 1.7.10.
        setCreativeTab(ModItems.TAB);
        SHAPE.setBounds(this);
    }

    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        SHAPE.setBounds(this);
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
                    if (!PlayerItemReturn.giveOrDrop(player, storage)) {
                        ItemStack remaining = shrine.getStorageItem();
                        if (remaining != null) storage.stackSize += remaining.stackSize;
                        shrine.insertStorageItem(storage);
                        return true;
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
                    // PORT: upstream BlockShrine consumes the inserted film in creative mode too.
                    --held.stackSize;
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
                // PORT: upstream BlockShrine charges the player and awards the shrine result after calling
                // filmToMaid, regardless of entity-join acceptance or whether the film data is usable.
                if (!player.capabilities.isCreativeMode) player.setHealth(0.25F);
                ItemFilm.filmToMaid(film, world, x, y + 1, z, player);
                // Upstream's ItemStackHandler reports a consumed stack as empty. 1.7.10 keeps a zero-sized stack
                // reference, so clear only a film that was actually consumed; malformed data remains stored.
                shrine.setInventorySlotContents(0, film.stackSize <= 0 ? null : film);
                MaidAchievements.SHRINE_REBORN_MAID.award(player);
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
