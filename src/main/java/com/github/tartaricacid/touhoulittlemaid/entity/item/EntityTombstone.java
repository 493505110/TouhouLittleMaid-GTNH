package com.github.tartaricacid.touhoulittlemaid.entity.item;

import java.util.Arrays;

import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code entity/item/EntityTombstone}. 1.7.10 has no
 * {@code ItemStackHandler}; the default 256 slots are a growable {@link ItemStack} array
 * serialized as {@code Slot}/item compounds. The maid name lives in
 * DataWatcher 20 so the renderer can label the tombstone on the client.
 *
 * <p>
 * Upstream tracks tombstones in {@code MaidWorldData} for the fox scroll and
 * the death UI; the port uses shared overworld WorldSavedData and resolves
 * unloaded entities by their indexed chunk and UUID.
 * </p>
 */
public class EntityTombstone extends Entity {

    private static final int DATA_MAID_NAME = 20;
    private static final String OWNER_ID_TAG = "OwnerId";
    private static final String TOMBSTONE_ITEMS_TAG = "TombstoneItems";
    private static final String MAID_NAME_TAG = "MaidName";
    private static final int SLOT_COUNT = 256;

    private ItemStack[] items = new ItemStack[SLOT_COUNT];
    private String ownerId = "";

    public EntityTombstone(World world) {
        super(world);
        setSize(0.8F, 1.2F);
    }

    public EntityTombstone(World world, String ownerId, double x, double y, double z) {
        this(world);
        this.ownerId = ownerId == null ? "" : ownerId;
        setPosition(x, y, z);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DATA_MAID_NAME, "");
    }

    /** Inserts a stack, merging into existing stacks before using empty slots. */
    public void insertItem(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return;
        }
        for (int i = 0; i < this.items.length && stack.stackSize > 0; i++) {
            ItemStack existing = this.items[i];
            if (existing == null) {
                continue;
            }
            int max = Math.min(64, existing.getMaxStackSize());
            if (max <= 1 || existing.stackSize >= max) {
                continue;
            }
            if (existing.getItem() != stack.getItem() || existing.getItemDamage() != stack.getItemDamage()) {
                continue;
            }
            if (!ItemStack.areItemStackTagsEqual(existing, stack)) {
                continue;
            }
            int move = Math.min(stack.stackSize, max - existing.stackSize);
            existing.stackSize += move;
            stack.stackSize -= move;
        }
        for (int i = 0; i < this.items.length && stack.stackSize > 0; i++) {
            if (this.items[i] == null) {
                this.items[i] = stack.copy();
                int count = Math.min(stack.stackSize, Math.min(64, stack.getMaxStackSize()));
                this.items[i].stackSize = count;
                stack.stackSize -= count;
            }
        }
        if (stack.stackSize > 0) {
            // PORT: rejected hand outputs can outlive many uses. Never discard them when a grave fills.
            int oldSize = this.items.length;
            int stackLimit = Math.max(1, Math.min(64, stack.getMaxStackSize()));
            int required = (stack.stackSize + stackLimit - 1) / stackLimit;
            this.items = Arrays.copyOf(this.items, oldSize + Math.max(64, required));
            for (int slot = oldSize; stack.stackSize > 0; slot++) {
                this.items[slot] = stack.copy();
                int moved = Math.min(stack.stackSize, stackLimit);
                this.items[slot].stackSize = moved;
                stack.stackSize -= moved;
            }
        }
    }

    @Override
    public boolean interactFirst(EntityPlayer player) {
        if (this.worldObj.isRemote) {
            return true;
        }
        ItemStack held = player.getCurrentEquippedItem();
        boolean ntrTool = held != null && held.getItem() == ModItems.OWNER_CONVERSION_TOOL;
        if (isOwner(player) || ntrTool) {
            // PORT: upstream EntityTombstone#interact reserves forced extraction for sneaking players.
            if (!player.isSneaking() && !canFitItems(player)) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.tombstone.player_inventory_full.1"));
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.tombstone.player_inventory_full.2"));
                return true;
            }
            boolean emptied = true;
            for (int i = 0; i < this.items.length; i++) {
                ItemStack stack = this.items[i];
                if (stack == null) {
                    continue;
                }
                player.inventory.addItemStackToInventory(stack);
                if (stack.stackSize > 0) {
                    EntityItem dropped = player.dropPlayerItemWithRandomChoice(stack.copy(), false);
                    // Either ItemTossEvent or EntityJoinWorldEvent can reject the forced drop.
                    if (dropped == null || dropped.isDead || !this.worldObj.loadedEntityList.contains(dropped)) {
                        emptied = false;
                        continue;
                    }
                }
                this.items[i] = null;
            }
            if (emptied) {
                setDead();
            }
        } else {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.tombstone.not_yours.1"));
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.tombstone.not_yours.2"));
        }
        return true;
    }

    /** Simulate the entire extraction so separate grave slots cannot reserve the same free inventory space. */
    private boolean canFitItems(EntityPlayer player) {
        ItemStack[] inventory = new ItemStack[player.inventory.mainInventory.length];
        for (int slot = 0; slot < inventory.length; slot++) {
            inventory[slot] = ItemStack.copyItemStack(player.inventory.mainInventory[slot]);
        }
        for (ItemStack stack : this.items) {
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            int remaining = stack.stackSize;
            for (ItemStack existing : inventory) {
                if (existing != null && existing.isStackable()
                    && existing.getItem() == stack.getItem()
                    && (!existing.getHasSubtypes() || existing.getItemDamage() == stack.getItemDamage())
                    && ItemStack.areItemStackTagsEqual(existing, stack)) {
                    int capacity = Math.min(existing.getMaxStackSize(), player.inventory.getInventoryStackLimit());
                    int move = Math.min(remaining, Math.max(0, capacity - existing.stackSize));
                    existing.stackSize += move;
                    remaining -= move;
                }
            }
            for (int slot = 0; slot < inventory.length && remaining > 0; slot++) {
                if (inventory[slot] == null) {
                    ItemStack inserted = stack.copy();
                    inserted.stackSize = Math
                        .min(remaining, Math.min(stack.getMaxStackSize(), player.inventory.getInventoryStackLimit()));
                    inventory[slot] = inserted;
                    remaining -= inserted.stackSize;
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        this.motionX = 0;
        this.motionY = 0;
        this.motionZ = 0;
        if (!this.worldObj.isRemote && this.posY < -64.0D) {
            setDead();
        }
    }

    @Override
    public void setDead() {
        var index = com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData.get(worldObj);
        if (index != null) {
            index.remove(getUniqueID());
        }
        super.setDead();
    }

    @Override
    public void onStruckByLightning(EntityLightningBolt lightningBolt) {}

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        // 1.7.10 uses this predicate to select entities under the client crosshair.
        return this.worldObj.isRemote && isEntityAlive();
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    public void moveEntity(double x, double y, double z) {}

    @Override
    public void addVelocity(double x, double y, double z) {}

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setInteger("TombstoneSize", this.items.length);
        tag.setString(OWNER_ID_TAG, this.ownerId);
        tag.setString(MAID_NAME_TAG, getMaidName());
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < this.items.length; i++) {
            if (this.items[i] != null) {
                NBTTagCompound item = new NBTTagCompound();
                item.setInteger("Slot", i);
                this.items[i].writeToNBT(item);
                list.appendTag(item);
            }
        }
        tag.setTag(TOMBSTONE_ITEMS_TAG, list);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.ownerId = tag.getString(OWNER_ID_TAG);
        setMaidName(tag.getString(MAID_NAME_TAG));
        for (int i = 0; i < this.items.length; i++) {
            this.items[i] = null;
        }
        NBTTagList list = tag.getTagList(TOMBSTONE_ITEMS_TAG, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound item = list.getCompoundTagAt(i);
            int slot = item.hasKey("Slot", 3) ? item.getInteger("Slot") : item.getByte("Slot") & 255;
            if (slot >= 0 && slot < Math.max(SLOT_COUNT, tag.getInteger("TombstoneSize"))) {
                if (slot >= this.items.length) {
                    this.items = Arrays.copyOf(this.items, slot + 1);
                }
                this.items[slot] = ItemStack.loadItemStackFromNBT(item);
            }
        }
    }

    public boolean isOwner(EntityPlayer player) {
        return !this.ownerId.isEmpty() && this.ownerId.equals(
            player.getUniqueID()
                .toString());
    }

    public String getOwnerId() {
        return this.ownerId;
    }

    public void setMaidName(String name) {
        if (name == null) {
            name = "";
        }
        this.dataWatcher.updateObject(DATA_MAID_NAME, name);
    }

    public String getMaidName() {
        return this.dataWatcher.getWatchableObjectString(DATA_MAID_NAME);
    }

    public ItemStack[] getItems() {
        return this.items;
    }
}
