package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.BlockPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;

/**
 * PORT: upstream {@code ItemPicnicBasket}. 1.20 uses a {@code BlockItem} with
 * a {@code MenuProvider}; on 1.7.10 the item is the block's {@code ItemBlock},
 * right-clicking air opens the basket GUI and right-clicking a block places
 * the 5x5 mat. The nine food slots are stored in the item NBT.
 */
public class ItemPicnicBasket extends ItemBlock {

    public static final int SLOT_COUNT = 9;

    private static final String ITEMS_TAG = "Items";

    public ItemPicnicBasket(Block block) {
        super(block);
        setMaxStackSize(1);
    }

    /** Reads the nine food slots from the basket NBT. Empty slots are null. */
    public static ItemStack[] readContainer(ItemStack basket) {
        ItemStack[] stacks = new ItemStack[SLOT_COUNT];
        if (basket == null || basket.getItem() != ModItems.PICNIC_BASKET || basket.stackTagCompound == null) {
            return stacks;
        }
        NBTTagList list = basket.stackTagCompound.getTagList(ITEMS_TAG, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound itemTag = list.getCompoundTagAt(i);
            int slot = itemTag.getByte("Slot") & 255;
            if (slot < SLOT_COUNT) {
                stacks[slot] = ItemStack.loadItemStackFromNBT(itemTag);
            }
        }
        return stacks;
    }

    public static void writeContainer(ItemStack basket, ItemStack[] stacks) {
        if (basket == null || basket.getItem() != ModItems.PICNIC_BASKET) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (stacks[i] != null) {
                NBTTagCompound itemTag = new NBTTagCompound();
                itemTag.setByte("Slot", (byte) i);
                stacks[i].writeToNBT(itemTag);
                list.appendTag(itemTag);
            }
        }
        if (basket.stackTagCompound == null) {
            basket.stackTagCompound = new NBTTagCompound();
        }
        basket.stackTagCompound.setTag(ITEMS_TAG, list);
    }

    public static boolean isBasket(ItemStack stack) {
        return stack != null && stack.getItem() == ModItems.PICNIC_BASKET;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (BackhandCompat.isOffhandUse(player)) {
            return stack;
        }
        if (!world.isRemote && isBasket(stack)) {
            player.openGui(
                TouhouLittleMaid.INSTANCE,
                MaidGuiHandler.PICNIC_BASKET,
                world,
                player.inventory.currentItem,
                0,
                0);
        }
        return stack;
    }

    /**
     * PORT: upstream {@code BlockPicnicMat#getStateForPlacement} checks the
     * 5x5 footprint; the 1.7.10 {@code ItemBlock} places all 25 cells itself.
     */
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack.stackSize <= 0) {
            return false;
        }
        Block clicked = world.getBlock(x, y, z);
        if (!clicked.isReplaceable(world, x, y, z)) {
            ForgeDirection direction = ForgeDirection.getOrientation(side);
            x += direction.offsetX;
            y += direction.offsetY;
            z += direction.offsetZ;
        }
        // PORT: retain BlockItem's edit, survival and centre collision checks before placing the footprint.
        if (!player.canPlayerEdit(x, y, z, side, stack)
            || !world.canPlaceEntityOnSide(ModBlocks.PICNIC_MAT, x, y, z, false, side, player, stack)) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        int facing = facingFromPlayer(player);
        int centerMeta = BlockPicnicMat.centerMeta(facing);
        int sideMeta = BlockPicnicMat.sideMeta(facing);
        for (int dx = -BlockPicnicMat.RADIUS; dx <= BlockPicnicMat.RADIUS; dx++) {
            for (int dz = -BlockPicnicMat.RADIUS; dz <= BlockPicnicMat.RADIUS; dz++) {
                boolean center = dx == 0 && dz == 0;
                world.setBlock(x + dx, y, z + dz, ModBlocks.PICNIC_MAT, center ? centerMeta : sideMeta, 3);
            }
        }
        ItemStack[] stored = readContainer(stack);
        for (int dx = -BlockPicnicMat.RADIUS; dx <= BlockPicnicMat.RADIUS; dx++) {
            for (int dz = -BlockPicnicMat.RADIUS; dz <= BlockPicnicMat.RADIUS; dz++) {
                TileEntity tile = world.getTileEntity(x + dx, y, z + dz);
                if (!(tile instanceof TileEntityPicnicMat)) {
                    continue;
                }
                TileEntityPicnicMat mat = (TileEntityPicnicMat) tile;
                mat.setCenterPos(x, y, z);
                if (dx == 0 && dz == 0) {
                    for (int slot = 0; slot < SLOT_COUNT; slot++) {
                        if (stored[slot] != null) {
                            mat.setInventorySlotContents(slot, stored[slot]);
                        }
                    }
                }
            }
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "dig.wood", 1.0F, 0.8F);
        // Match ItemBlock: Forge rolls back cancellation; ItemInWorldManager restores creative stack counts.
        --stack.stackSize;
        return true;
    }

    /**
     * Maps the player's facing quadrant (0=S, 1=W, 2=N, 3=E) to the mat facing
     * metadata (0=N, 1=S, 2=W, 3=E). The mat faces the player.
     */
    private static int facingFromPlayer(EntityPlayer player) {
        int quadrant = MathHelper.floor_double((player.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        switch (quadrant) {
            case 0:
                return 0; // player faces south -> mat faces north
            case 1:
                return 3; // player faces west -> mat faces east
            case 2:
                return 1; // player faces north -> mat faces south
            default:
                return 2; // player faces east -> mat faces west
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        ItemStack[] stored = readContainer(stack);
        int foodCount = 0;
        for (ItemStack itemStack : stored) {
            if (itemStack != null) {
                foodCount++;
            }
        }
        tooltip
            .add(StatCollector.translateToLocalFormatted("tooltips.touhou_little_maid.picnic_basket.count", foodCount));
        tooltip.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.picnic_basket.desc"));
    }
}
