package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.BlockStatue;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;

/**
 * PORT: upstream {@code item/ItemChisel.java}. Upstream needs a photo in the
 * off hand. Backhand supplies the player offhand on GTNH; without it, fall
 * back to a photo anywhere in the player inventory.
 */
public class ItemChisel extends Item {

    public ItemChisel() {
        setMaxStackSize(1);
        setMaxDamage(64);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.chisel");
        setTextureName(TouhouLittleMaid.MOD_ID + ":chisel");
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (BackhandCompat.isLoaded() && BackhandCompat.isUsingOffhand(player)) {
            return false;
        }
        if (world.getBlock(x, y, z) != Blocks.clay) {
            if (!world.isRemote) {
                player
                    .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.chisel.hit_block_error"));
            }
            return false;
        }
        int photoSlot = findPhoto(player);
        if (photoSlot < 0) {
            if (!world.isRemote) {
                player.addChatMessage(
                    new ChatComponentTranslation(
                        BackhandCompat.isLoaded() ? "message.touhou_little_maid.chisel.offhand_not_photo"
                            : "message.touhou_little_maid.chisel.photo_not_in_inventory"));
            }
            return false;
        }
        ItemStack photo = player.inventory.getStackInSlot(photoSlot);
        if (!AbstractStoreMaidItem.hasMaidData(photo)) {
            if (!world.isRemote) {
                player
                    .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.photo.have_no_nbt_data"));
            }
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        NBTTagCompound data = AbstractStoreMaidItem.getMaidData(photo);
        int facing = facingFromPlayer(player);
        TileEntityStatue.Size[] sizes = TileEntityStatue.Size.values();
        for (int i = sizes.length - 1; i >= 0; i--) {
            TileEntityStatue.Size size = sizes[i];
            int[] blocks = checkBlocks(world, x, y, z, size, facing);
            if (blocks == null) {
                continue;
            }
            placeStatue(world, x, y, z, size, facing, blocks, data);
            player.inventory.decrStackSize(photoSlot, 1);
            if (!player.capabilities.isCreativeMode) {
                stack.damageItem(i + 1, player);
            }
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.anvil_land", 0.5F, 1.5F);
            return true;
        }
        return false;
    }

    private static int findPhoto(EntityPlayer player) {
        if (BackhandCompat.isLoaded()) {
            int slot = BackhandCompat.getOffhandSlot(player);
            ItemStack stack = player.inventory.getStackInSlot(slot);
            return stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemPhoto ? slot : -1;
        }
        for (int slot = 0; slot < player.inventory.getSizeInventory(); slot++) {
            ItemStack stack = player.inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemPhoto && AbstractStoreMaidItem.hasMaidData(stack)) {
                return slot;
            }
        }
        return -1;
    }

    /** 0 = north, 1 = east, 2 = south, 3 = west. */
    private static int facingFromPlayer(EntityPlayer player) {
        int index = MathHelper.floor_double((player.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        switch (index) {
            case 0:
                return 2;
            case 1:
                return 3;
            case 2:
                return 0;
            default:
                return 1;
        }
    }

    /**
     * Returns the flat {@code x, y, z} triples of every block the statue would
     * occupy, or {@code null} when any block is not clay.
     */
    private static int[] checkBlocks(World world, int originX, int originY, int originZ, TileEntityStatue.Size size,
        int facing) {
        int[] result = new int[size.getSizeX() * size.getSizeY() * size.getSizeZ() * 3];
        int index = 0;
        for (int x = 0; x < size.getSizeX(); x++) {
            for (int y = 0; y < size.getSizeY(); y++) {
                for (int z = 0; z < size.getSizeZ(); z++) {
                    int px;
                    int pz;
                    switch (facing) {
                        case 0:
                            px = originX - x;
                            pz = originZ + z;
                            break;
                        case 1:
                            px = originX - x;
                            pz = originZ - z;
                            break;
                        case 2:
                            px = originX + x;
                            pz = originZ - z;
                            break;
                        default:
                            px = originX + x;
                            pz = originZ + z;
                            break;
                    }
                    int py = originY + y;
                    if (world.getBlock(px, py, pz) != Blocks.clay) {
                        return null;
                    }
                    result[index++] = px;
                    result[index++] = py;
                    result[index++] = pz;
                }
            }
        }
        return result;
    }

    private static void placeStatue(World world, int originX, int originY, int originZ, TileEntityStatue.Size size,
        int facing, int[] blocks, NBTTagCompound data) {
        int meta = size == TileEntityStatue.Size.TINY ? BlockStatue.META_TINY : 0;
        for (int i = 0; i + 2 < blocks.length; i += 3) {
            int px = blocks[i];
            int py = blocks[i + 1];
            int pz = blocks[i + 2];
            boolean core = px == originX && py == originY && pz == originZ;
            world.setBlock(px, py, pz, ModBlocks.STATUE, meta, 3);
            TileEntity tile = world.getTileEntity(px, py, pz);
            if (tile instanceof TileEntityStatue) {
                ((TileEntityStatue) tile)
                    .setForgeData(size, core, originX, originY, originZ, facing, blocks, core ? data : null);
            }
        }
    }
}
