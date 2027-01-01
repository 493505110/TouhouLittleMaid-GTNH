package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.EntityInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumBoatCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChairMount;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code item/ItemChair}. Upstream fills the creative tab from
 * the chair model pack and renders a custom model; the port reads the client
 * catalog through its proxy and synchronizes placement settings with DataWatcher.
 */
public class ItemChair extends Item {

    public static final String DEFAULT_MODEL_ID = "touhou_little_maid:cushion";

    public ItemChair() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.CHAIR_TAB);
        setUnlocalizedName("touhou_little_maid.chair");
        setTextureName(TouhouLittleMaid.MOD_ID + ":chair");
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        // PORT: upstream item/ItemChair#getName — model metadata is client-only.
        String modelName = TouhouLittleMaid.PROXY.chairModelName(getData(stack).getModelId());
        return modelName.isEmpty() ? super.getItemStackDisplayName(stack)
            : StatCollector.translateToLocalFormatted("item.touhou_little_maid.chair.prefix", modelName);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        List<Data> models = TouhouLittleMaid.PROXY.customChairItems();
        if (models.isEmpty()) {
            list.add(setData(new ItemStack(item), new Data(DEFAULT_MODEL_ID, 0.0F, true, false)));
        }
        for (Data data : models) {
            list.add(setData(new ItemStack(item), data));
        }
    }

    public static Data getData(ItemStack stack) {
        if (stack.stackTagCompound != null) {
            return Data.read(stack.stackTagCompound);
        }
        return new Data(DEFAULT_MODEL_ID, 0.0F, true, false);
    }

    public static ItemStack setData(ItemStack stack, Data data) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        data.write(stack.stackTagCompound);
        return stack;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (side <= 0 || side > 5) {
            return false;
        }
        EntityChair chair = new EntityChair(world, x, y, z, chairYaw(player.rotationYaw));
        if (!MountPlacement.prepare(chair, player, stack, x, y, z, side)) {
            return false;
        }
        if (!world.isRemote) {
            configure(chair, player, stack);
            // PORT: upstream ItemChair#useOn ignores addFreshEntity's return value;
            // Forge cancellation still consumes the successful use below.
            world.spawnEntityInWorld(chair);
            world.playSoundEffect(chair.posX, chair.posY, chair.posZ, "dig.cloth", 0.75F, 0.8F);
            if (!player.capabilities.isCreativeMode) {
                --stack.stackSize;
            }
        }
        return true;
    }

    private static void configure(EntityChair chair, EntityPlayer player, ItemStack stack) {
        chair.copyNameFrom(stack);
        chair.applyModelData(getData(stack));
        chair.setOwner(
            player.getUniqueID()
                .toString());
    }

    // PORT: event/InstallChairEvent — vanilla boats have one slot, Et Futurum requires a living passenger.
    @SubscribeEvent
    public void installOnBoat(EntityInteractEvent event) {
        Entity boat = event.target;
        EntityPlayer player = event.entityPlayer;
        if (boat instanceof EntityBoat && boat.riddenByEntity instanceof EntityChair chair) {
            // Vanilla interactFirst would evict the chair.
            event.setCanceled(true);
            chair.interactFirst(player);
            return;
        }
        ItemStack stack = player.getHeldItem();
        if (stack == null || stack.getItem() != this
            || stack.stackSize <= 0
            || BackhandCompat.isOffhandUse(player)
            || boat.isDead
            || boat.riddenByEntity != null
            || (!(boat instanceof EntityBoat) && !EtFuturumBoatCompat.isEmptyBoat(boat))) {
            return;
        }
        event.setCanceled(true);
        if (boat.worldObj.isRemote) {
            return;
        }
        EntityChair chair = new EntityChair(
            boat.worldObj,
            boat.posX,
            boat.posY,
            boat.posZ,
            chairYaw(boat.rotationPitch));
        configure(chair, player, stack);
        if (!boat.worldObj.spawnEntityInWorld(chair)) {
            return;
        }
        if (boat instanceof EntityBoat) {
            chair.mountEntity(boat);
        } else {
            EntityChairMount mount = new EntityChairMount(boat.worldObj);
            mount.setPosition(boat.posX, boat.posY, boat.posZ);
            if (!boat.worldObj.spawnEntityInWorld(mount) || !EtFuturumBoatCompat.addChairMount(boat, mount)) {
                mount.setDead();
                chair.setDead();
                return;
            }
            chair.mountEntity(mount);
        }
        if (--stack.stackSize == 0) {
            player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
        }
    }

    public static float chairYaw(float rotation) {
        return MathHelper.floor_double((rotation - 180.0F + 22.5F) / 45.0F) * 45.0F;
    }

    @Override
    @SuppressWarnings("unchecked")
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.chair.place.desc"));
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.chair.destroy.desc"));
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.chair.gui.desc"));
        if (advanced && GuiScreen.isShiftKeyDown()) {
            Data data = getData(stack);
            list.add(EnumChatFormatting.GRAY + "Model Id: " + data.getModelId());
            list.add(EnumChatFormatting.GRAY + "Mounted Height: " + data.getHeight());
            list.add(EnumChatFormatting.GRAY + "Tameable Can Ride: " + data.isCanRide());
            list.add(EnumChatFormatting.GRAY + "Is No Gravity: " + data.isNoGravity());
        }
    }

    public static class Data {

        private static final String MODEL_ID_TAG = "ModelId";
        private static final String MOUNTED_HEIGHT_TAG = "MountedHeight";
        private static final String TAMEABLE_CAN_RIDE_TAG = "TameableCanRide";
        private static final String IS_NO_GRAVITY_TAG = "IsNoGravity";

        private final String modelId;
        private final float height;
        private final boolean canRide;
        private final boolean noGravity;

        public Data(String modelId, float height, boolean canRide, boolean noGravity) {
            this.modelId = modelId;
            this.height = height;
            this.canRide = canRide;
            this.noGravity = noGravity;
        }

        static Data read(NBTTagCompound tag) {
            String modelId = tag.hasKey(MODEL_ID_TAG, 8) ? tag.getString(MODEL_ID_TAG) : DEFAULT_MODEL_ID;
            float height = tag.hasKey(MOUNTED_HEIGHT_TAG, 5) ? tag.getFloat(MOUNTED_HEIGHT_TAG) : 0.0F;
            boolean canRide = !tag.hasKey(TAMEABLE_CAN_RIDE_TAG, 1) || tag.getBoolean(TAMEABLE_CAN_RIDE_TAG);
            boolean noGravity = tag.hasKey(IS_NO_GRAVITY_TAG, 1) && tag.getBoolean(IS_NO_GRAVITY_TAG);
            return new Data(modelId, height, canRide, noGravity);
        }

        void write(NBTTagCompound tag) {
            tag.setString(MODEL_ID_TAG, this.modelId);
            tag.setFloat(MOUNTED_HEIGHT_TAG, this.height);
            tag.setBoolean(TAMEABLE_CAN_RIDE_TAG, this.canRide);
            tag.setBoolean(IS_NO_GRAVITY_TAG, this.noGravity);
        }

        public String getModelId() {
            return this.modelId;
        }

        public float getHeight() {
            return this.height;
        }

        public boolean isCanRide() {
            return this.canRide;
        }

        public boolean isNoGravity() {
            return this.noGravity;
        }
    }
}
