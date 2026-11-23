package com.github.tartaricacid.touhoulittlemaid.item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: upstream {@code item/ItemChair}. Upstream fills the creative tab from
 * the chair model pack and renders a custom model; the port loads the built-in 33-chair manifest and synchronizes the
 * selected
 * model and placement settings through entity DataWatcher fields.
 */
public class ItemChair extends Item {

    public static final String DEFAULT_MODEL_ID = "touhou_little_maid:cushion";

    private static final List<Data> CREATIVE_ITEMS = new ArrayList<>();

    static {
        loadCreativeItems();
    }

    public ItemChair() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.CHAIR_TAB);
        setUnlocalizedName("touhou_little_maid.chair");
        setTextureName(TouhouLittleMaid.MOD_ID + ":chair");
    }

    /**
     * PORT: upstream fills the creative tab from the chair model pack. The
     * manifest is read from the mod jar so this also works on the server.
     */
    private static void loadCreativeItems() {
        try (InputStream stream = ItemChair.class.getResourceAsStream("/assets/touhou_little_maid/maid_chair.json")) {
            if (stream != null) {
                JsonObject root = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
                JsonArray list = root.getAsJsonArray("model_list");
                for (JsonElement element : list) {
                    JsonObject entry = element.getAsJsonObject();
                    String modelId = entry.get("model_id")
                        .getAsString();
                    if (!modelId.contains(":")) {
                        modelId = TouhouLittleMaid.MOD_ID + ":" + modelId;
                    }
                    float mounted = entry.has("mounted_height") ? entry.get("mounted_height")
                        .getAsFloat() : 0.0F;
                    mounted = (mounted - 3.0F) * 0.0625F;
                    boolean canRide = !entry.has("tameable_can_ride") || entry.get("tameable_can_ride")
                        .getAsBoolean();
                    boolean noGravity = entry.has("no_gravity") && entry.get("no_gravity")
                        .getAsBoolean();
                    CREATIVE_ITEMS.add(new Data(modelId, mounted, canRide, noGravity));
                }
            }
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to read chair model list", e);
        }
        if (CREATIVE_ITEMS.isEmpty()) {
            CREATIVE_ITEMS.add(new Data(DEFAULT_MODEL_ID, 0.0F, true, false));
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        for (Data data : CREATIVE_ITEMS) {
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
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            ForgeDirection face = ForgeDirection.getOrientation(side);
            x += face.offsetX;
            y += face.offsetY;
            z += face.offsetZ;
        }
        if (!player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        double spawnX = x + 0.5D;
        double spawnZ = z + 0.5D;
        EntityChair chair = new EntityChair(world, spawnX, y, spawnZ, chairYaw(player.rotationYaw));
        if (!world.getCollidingBoundingBoxes(chair, chair.boundingBox)
            .isEmpty()
            || !world.getEntitiesWithinAABBExcludingEntity(null, chair.boundingBox)
                .isEmpty()) {
            return false;
        }
        if (!world.isRemote) {
            Data data = getData(stack);
            chair.copyNameFrom(stack);
            chair.setModelId(data.modelId);
            chair.setMountedHeight(data.height);
            chair.setTameableCanRide(data.canRide);
            chair.setNoGravity(data.noGravity);
            chair.setOwner(
                player.getUniqueID()
                    .toString());
            if (!world.spawnEntityInWorld(chair)) {
                return false;
            }
            world.playSoundEffect(spawnX, y, spawnZ, "step.cloth", 0.75F, 0.8F);
            if (!player.capabilities.isCreativeMode) {
                --stack.stackSize;
            }
        }
        return true;
    }

    public static float chairYaw(float rotation) {
        return MathHelper.floor_double((rotation - 180.0F + 22.5F) / 45.0F) * 45.0F;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.chair.place.desc"));
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.chair.destroy.desc"));
        if (advanced) {
            Data data = getData(stack);
            list.add(StatCollector.translateToLocalFormatted("tooltips.touhou_little_maid.chair.model", data.modelId));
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
            String modelId = tag.hasKey(MODEL_ID_TAG) ? tag.getString(MODEL_ID_TAG) : DEFAULT_MODEL_ID;
            float height = tag.hasKey(MOUNTED_HEIGHT_TAG) ? tag.getFloat(MOUNTED_HEIGHT_TAG) : 0.0F;
            boolean canRide = !tag.hasKey(TAMEABLE_CAN_RIDE_TAG) || tag.getBoolean(TAMEABLE_CAN_RIDE_TAG);
            boolean noGravity = tag.hasKey(IS_NO_GRAVITY_TAG) && tag.getBoolean(IS_NO_GRAVITY_TAG);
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
