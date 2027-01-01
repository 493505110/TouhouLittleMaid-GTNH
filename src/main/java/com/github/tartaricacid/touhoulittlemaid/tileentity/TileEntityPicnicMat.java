package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

/**
 * PORT: upstream {@code TileEntityPicnicMat}. Holds the nine food slots and
 * the centre position of the 5x5 mat. 1.7.10 has no block-state properties, so
 * the mat part lives in block metadata and this tile keeps the data the
 * client renderer needs.
 *
 * <p>
 * Four maid meal seats are resolved from nearby EntitySit positions, so
 * runtime entity IDs do not become stale after saving and loading.
 * </p>
 */
public class TileEntityPicnicMat extends TileEntity {

    public static final int SLOT_COUNT = 9;

    /** All nine slots hold food; the first three also control built-in model decorations. */
    public static final int FIRST_FOOD_SLOT = 0;

    private static final String CENTER_POS_TAG = "CenterPos";
    private static final String ITEMS_TAG = "Items";

    private final ItemStack[] items = new ItemStack[SLOT_COUNT];
    private int centerX;
    private int centerY;
    private int centerZ;
    private boolean hasCenter;

    public boolean isCenter() {
        return (getBlockMetadata() & 8) != 0;
    }

    public void setCenterPos(int x, int y, int z) {
        this.centerX = x;
        this.centerY = y;
        this.centerZ = z;
        this.hasCenter = true;
        markDirty();
    }

    public int getCenterX() {
        return this.centerX;
    }

    public int getCenterY() {
        return this.centerY;
    }

    public int getCenterZ() {
        return this.centerZ;
    }

    public boolean hasCenter() {
        return this.hasCenter;
    }

    public static final double SEAT_HEIGHT = 0.0625D;

    public int[] findFreeSeat() {
        int[][] offsets = { { 2, 2 }, { -1, 2 }, { -1, -1 }, { 2, -1 } };
        AxisAlignedBB area = AxisAlignedBB
            .getBoundingBox(xCoord - 2, yCoord, zCoord - 2, xCoord + 3, yCoord + 2, zCoord + 3);
        java.util.List<com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit> seats = worldObj
            .getEntitiesWithinAABB(com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit.class, area);
        for (int[] offset : offsets) {
            int sx = xCoord + offset[0];
            int sz = zCoord + offset[1];
            boolean occupied = false;
            for (var seat : seats) {
                if (!seat.isDead && seat.getDistanceSq(sx, yCoord + SEAT_HEIGHT, sz) < 0.1D) {
                    occupied = true;
                    break;
                }
            }
            if (!occupied) {
                return new int[] { sx, sz };
            }
        }
        return null;
    }

    public boolean isEmpty(int slot) {
        return slot < 0 || slot >= SLOT_COUNT || this.items[slot] == null;
    }

    /** Live slot array, used when the basket is dropped. */
    public ItemStack[] getStacks() {
        return this.items;
    }

    /** Last non-empty slot, or -1. Food is served from the highest slot first. */
    public int lastFoodSlot() {
        for (int i = SLOT_COUNT - 1; i >= 0; i--) {
            if (this.items[i] != null) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Merges {@code food} into the storage. Returns the amount that could not
     * be inserted (0 when everything fit).
     */
    public int insertFood(ItemStack food) {
        if (food == null || !isFood(food)) {
            return food == null ? 0 : food.stackSize;
        }
        int remainder = food.stackSize;
        int limit = Math.min(mealInventory.getInventoryStackLimit(), food.getMaxStackSize());
        // Top up existing stacks first so the display slots stay tidy.
        for (int i = 0; i < SLOT_COUNT && remainder > 0; i++) {
            ItemStack existing = this.items[i];
            if (existing == null || !existing.isItemEqual(food) || !ItemStack.areItemStackTagsEqual(existing, food)) {
                continue;
            }
            int room = limit - existing.stackSize;
            if (room <= 0) {
                continue;
            }
            int moved = Math.min(room, remainder);
            existing.stackSize += moved;
            remainder -= moved;
        }
        for (int i = 0; i < SLOT_COUNT && remainder > 0; i++) {
            if (this.items[i] != null) {
                continue;
            }
            int moved = Math.min(limit, remainder);
            ItemStack copy = food.copy();
            copy.stackSize = moved;
            this.items[i] = copy;
            remainder -= moved;
        }
        if (remainder != food.stackSize) {
            markDirty();
        }
        return remainder;
    }

    public static boolean isFood(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        return stack.getItem() instanceof ItemFood || stack.getItem()
            .getItemUseAction(stack) == net.minecraft.item.EnumAction.eat;
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound compound = new NBTTagCompound();
        writeData(compound);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 1, compound);
    }

    @Override
    public void onDataPacket(net.minecraft.network.NetworkManager net, S35PacketUpdateTileEntity packet) {
        readData(packet.func_148857_g());
    }

    /** Sends the food display state to every player in this dimension. */
    public void syncToClients() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        NBTTagCompound compound = new NBTTagCompound();
        writeData(compound);
        S35PacketUpdateTileEntity packet = new S35PacketUpdateTileEntity(
            this.xCoord,
            this.yCoord,
            this.zCoord,
            1,
            compound);
        for (Object obj : this.worldObj.playerEntities) {
            if (obj instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) obj;
                if (player.playerNetServerHandler != null) {
                    player.playerNetServerHandler.sendPacket(packet);
                }
            }
        }
    }

    private void writeData(NBTTagCompound compound) {
        compound.setTag(ITEMS_TAG, writeItems());
        compound.setTag(CENTER_POS_TAG, new NBTTagIntArray(new int[] { this.centerX, this.centerY, this.centerZ }));
    }

    private void readData(NBTTagCompound compound) {
        readItems(compound);
        if (compound.hasKey(CENTER_POS_TAG)) {
            int[] pos = compound.getIntArray(CENTER_POS_TAG);
            if (pos.length >= 3) {
                this.centerX = pos[0];
                this.centerY = pos[1];
                this.centerZ = pos[2];
                this.hasCenter = true;
            }
        }
    }

    private NBTTagList writeItems() {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (this.items[i] != null) {
                NBTTagCompound itemTag = new NBTTagCompound();
                itemTag.setByte("Slot", (byte) i);
                this.items[i].writeToNBT(itemTag);
                list.appendTag(itemTag);
            }
        }
        return list;
    }

    private void readItems(NBTTagCompound compound) {
        for (int i = 0; i < SLOT_COUNT; i++) {
            this.items[i] = null;
        }
        NBTTagList list = compound.getTagList(ITEMS_TAG, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound itemTag = list.getCompoundTagAt(i);
            int slot = itemTag.getByte("Slot") & 255;
            if (slot < SLOT_COUNT) {
                this.items[slot] = ItemStack.loadItemStackFromNBT(itemTag);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        writeData(compound);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        readData(compound);
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        if (this.hasCenter) {
            return AxisAlignedBB.getBoundingBox(
                this.centerX - 3,
                this.centerY,
                this.centerZ - 3,
                this.centerX + 4,
                this.centerY + 2,
                this.centerZ + 4);
        }
        return super.getRenderBoundingBox();
    }

    // Only the meal AI needs IInventory. Implementing it on the tile exposes every cell to hoppers.
    private final IInventory mealInventory = new IInventory() {

        @Override
        public int getSizeInventory() {
            return SLOT_COUNT;
        }

        @Override
        public ItemStack getStackInSlot(int index) {
            return index >= 0 && index < SLOT_COUNT ? items[index] : null;
        }

        @Override
        public ItemStack decrStackSize(int index, int count) {
            ItemStack stack = items[index];
            if (stack == null) {
                return null;
            }
            if (stack.stackSize <= count) {
                items[index] = null;
                markDirty();
                return stack;
            }
            ItemStack split = stack.splitStack(count);
            if (stack.stackSize == 0) {
                items[index] = null;
            }
            markDirty();
            return split;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int index) {
            ItemStack stack = items[index];
            items[index] = null;
            return stack;
        }

        @Override
        public void setInventorySlotContents(int index, ItemStack stack) {
            items[index] = stack;
            if (stack != null && stack.stackSize > getInventoryStackLimit()) {
                stack.stackSize = getInventoryStackLimit();
            }
            markDirty();
        }

        @Override
        public String getInventoryName() {
            return "container.touhou_little_maid.picnic_basket";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return worldObj.getTileEntity(xCoord, yCoord, zCoord) == TileEntityPicnicMat.this
                && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return isFood(stack);
        }

        @Override
        public void markDirty() {
            TileEntityPicnicMat.this.markDirty();
        }
    };

    public IInventory getMealInventory() {
        return mealInventory;
    }

    public ItemStack getStackInSlot(int index) {
        return mealInventory.getStackInSlot(index);
    }

    public void setInventorySlotContents(int index, ItemStack stack) {
        mealInventory.setInventorySlotContents(index, stack);
    }

    @Override
    public void markDirty() {
        super.markDirty();
        syncToClients();
    }
}
