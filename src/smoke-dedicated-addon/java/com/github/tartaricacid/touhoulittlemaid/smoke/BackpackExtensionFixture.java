package com.github.tartaricacid.touhoulittlemaid.smoke;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IBackpackData;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.github.tartaricacid.touhoulittlemaid.item.BackpackLevel;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Unrelated namespace exercises only the public extension contract, never the built-in ID branches. */
final class BackpackExtensionFixture implements IMaidBackpack {

    static final String ID = "tlm_independent_backpack_addon:probe";
    static final Item ITEM = new Item().setUnlocalizedName("backpack_extension_smoke.probe");
    static final Item DISPLAY = new Item().setMaxDamage(100);
    static final BackpackExtensionFixture BACKPACK = new BackpackExtensionFixture();
    static volatile int puts;
    static volatile int takes;
    static volatile int tombstones;
    static volatile int models;
    static volatile int textures;
    static volatile int offsets;
    static int returnCount = 1;
    static boolean translateDisplay = true;

    static void registerItems() {
        GameRegistry.registerItem(ITEM, "probe_backpack");
        GameRegistry.registerItem(DISPLAY, "probe_display");
    }

    static void registerBackpack() {
        BackpackManager.add(BACKPACK);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public Item getItem() {
        return ITEM;
    }

    @Override
    public int getAvailableMaxContainerIndex() {
        return BackpackLevel.SMALL_CAPACITY;
    }

    @Override
    public boolean hasBackpackData() {
        return true;
    }

    @Override
    public IBackpackData getBackpackData(EntityMaid maid) {
        return new Data();
    }

    @Override
    public void onPutOn(ItemStack stack, EntityPlayer player, EntityMaid maid) {
        require(stack != null && stack == player.getHeldItem(), "equip hook receives the actual held remainder");
        Data data = (Data) maid.getBackpackData();
        data.value = stack.hasTagCompound() ? stack.getTagCompound()
            .getInteger("Value") : 0;
        ++puts;
    }

    @Override
    public ItemStack getTakeOffItemStack(ItemStack replacement, EntityPlayer player, EntityMaid maid) {
        ItemStack result = new ItemStack(ITEM, returnCount);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Value", ((Data) maid.getBackpackData()).value);
        result.setTagCompound(tag);
        return result;
    }

    @Override
    public void onTakeOff(ItemStack stack, EntityPlayer player, EntityMaid maid) {
        Data data = (Data) maid.getBackpackData();
        if (data.cargo != null) {
            maid.entityDropItem(data.cargo, 0);
            data.cargo = null;
        }
        ++takes;
    }

    @Override
    public void onSpawnTombstone(EntityMaid maid, EntityTombstone tombstone) {
        require(ID.equals(maid.getMaidBackpackId()), "grave hook sees attached backpack");
        Data data = (Data) maid.getBackpackData();
        if (data.cargo != null) {
            tombstone.insertItem(data.cargo);
            data.cargo = null;
        }
        ++tombstones;
    }

    @Override
    public Container createContainer(EntityPlayer player, EntityMaid maid) {
        return new ProbeContainer(player, maid);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Object createClientGui(EntityPlayer player, EntityMaid maid) {
        return new ProbeGui(player, maid);
    }

    @Override
    public ResourceLocation getBackpackModel() {
        ++models;
        return new ResourceLocation("touhou_little_maid", "models/bedrock/entity/backpack/small_backpack.json");
    }

    @Override
    public ResourceLocation getBackpackTexture() {
        ++textures;
        return new ResourceLocation("touhou_little_maid", "textures/bedrock/entity/backpack/small_backpack.png");
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void offsetBackpackItem(EntityMaid maid) {
        ++offsets;
        if (translateDisplay) GL11.glTranslatef(0.5F, 0.25F, -0.125F);
    }

    @SideOnly(Side.CLIENT)
    static final class ProbeGui extends GuiMaid {

        ProbeGui(EntityPlayer player, EntityMaid maid) {
            super(player.inventory, maid, BACKPACK);
        }
    }

    static final class ProbeContainer extends MaidBackpackContainer {

        ProbeContainer(EntityPlayer player, EntityMaid maid) {
            super(player.inventory, maid, BACKPACK);
        }
    }

    static final class Data implements IBackpackData {

        int value = 17;
        int ticks;
        ItemStack cargo;

        @Override
        public void load(NBTTagCompound tag, EntityMaid maid) {
            value = tag.getInteger("Value");
            ticks = tag.getInteger("Ticks");
            cargo = tag.hasKey("Cargo", 10) ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("Cargo")) : null;
        }

        @Override
        public void save(NBTTagCompound tag, EntityMaid maid) {
            tag.setInteger("Value", value);
            tag.setInteger("Ticks", ticks);
            if (cargo != null) tag.setTag("Cargo", cargo.writeToNBT(new NBTTagCompound()));
        }

        @Override
        public void serverTick(EntityMaid maid) {
            ++ticks;
        }

        @Override
        public int getFieldCount() {
            return 1;
        }

        @Override
        public int getField(int index) {
            return value;
        }

        @Override
        public void setField(int index, int updated) {
            value = updated;
        }
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
