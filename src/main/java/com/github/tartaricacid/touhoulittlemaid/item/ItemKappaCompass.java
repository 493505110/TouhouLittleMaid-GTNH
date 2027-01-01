package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;

/**
 * PORT: upstream {@code ItemKappaCompass}. Upstream keys the points by
 * {@code Activity} names ({@code minecraft:work} / {@code idle} / {@code rest})
 * and stores a {@code ResourceLocation} dimension; 1.7.10 has no
 * {@code Activity} and dimensions are numeric, so the same data is stored under
 * the plain strings {@code work} / {@code idle} / {@code rest} plus an integer
 * dimension id.
 */
public class ItemKappaCompass extends Item {

    public static final String WORK = "work";
    public static final String IDLE = "idle";
    public static final String REST = "rest";

    private static final String DATA_TAG = "KappaCompassData";
    private static final String DIMENSION_TAG = "Dimension";
    private static final int MAX_DISTANCE_SQ = 64 * 64;

    public ItemKappaCompass() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.kappa_compass");
        setTextureName(TouhouLittleMaid.MOD_ID + ":kappa_compass");
    }

    public static void addPoint(String type, int x, int y, int z, ItemStack stack) {
        getOrCreateData(stack).setIntArray(type, new int[] { x, y, z });
    }

    /** Missing activity points use the idle point, then the work point, as upstream does. */
    public static int[] getPoint(String type, ItemStack stack) {
        NBTTagCompound data = getData(stack);
        if (data == null) {
            return null;
        }
        int[] point = getRecordedPoint(type, data);
        if (point == null) {
            point = getRecordedPoint(IDLE, data);
        }
        return point != null ? point : getRecordedPoint(WORK, data);
    }

    private static int[] getRecordedPoint(String type, NBTTagCompound data) {
        if (!data.hasKey(type, 11)) {
            return null;
        }
        int[] pos = data.getIntArray(type);
        return pos != null && pos.length == 3 ? pos : null;
    }

    public static void addDimension(int dimension, ItemStack stack) {
        getOrCreateData(stack).setInteger(DIMENSION_TAG, dimension);
    }

    public static boolean hasDimension(ItemStack stack) {
        NBTTagCompound data = getData(stack);
        return data != null && data.hasKey(DIMENSION_TAG);
    }

    public static int getDimension(ItemStack stack) {
        NBTTagCompound data = getData(stack);
        return data == null ? Integer.MIN_VALUE : data.getInteger(DIMENSION_TAG);
    }

    public static int getRecordCount(ItemStack stack) {
        NBTTagCompound data = getData(stack);
        if (data == null) {
            return 0;
        }
        int count = 0;
        for (String type : new String[] { WORK, IDLE, REST }) {
            if (getRecordedPoint(type, data) != null) {
                count++;
            }
        }
        return count;
    }

    public static boolean hasKappaCompassData(ItemStack stack) {
        return getData(stack) != null;
    }

    private static NBTTagCompound getData(ItemStack stack) {
        if (stack.stackTagCompound == null || !stack.stackTagCompound.hasKey(DATA_TAG)) {
            return null;
        }
        return stack.stackTagCompound.getCompoundTag(DATA_TAG);
    }

    private static NBTTagCompound getOrCreateData(ItemStack stack) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        if (!stack.stackTagCompound.hasKey(DATA_TAG)) {
            stack.stackTagCompound.setTag(DATA_TAG, new NBTTagCompound());
        }
        return stack.stackTagCompound.getCompoundTag(DATA_TAG);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return false;
        }
        int dimension = world.provider.dimensionId;
        if (player.isSneaking()) {
            if (stack.stackTagCompound != null) {
                stack.stackTagCompound.removeTag(DATA_TAG);
            }
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.clear"));
        } else {
            int recordCount = getRecordCount(stack);
            if (recordCount >= 3) {
                player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.full"));
            } else if (recordCount == 2) {
                int[] idlePos = getPoint(IDLE, stack);
                if (idlePos != null && distanceSq(idlePos, x, y, z) > MAX_DISTANCE_SQ) {
                    player.addChatMessage(
                        new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.far_away"));
                    return true;
                }
                if (hasDimension(stack) && getDimension(stack) != dimension) {
                    player.addChatMessage(
                        new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.diff_dimension"));
                    return true;
                }
                addPoint(REST, x, y, z, stack);
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.sleep", x, y, z));
            } else if (recordCount == 1) {
                int[] workPos = getPoint(WORK, stack);
                if (workPos != null && distanceSq(workPos, x, y, z) > MAX_DISTANCE_SQ) {
                    player.addChatMessage(
                        new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.far_away"));
                    return true;
                }
                if (hasDimension(stack) && getDimension(stack) != dimension) {
                    player.addChatMessage(
                        new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.diff_dimension"));
                    return true;
                }
                addPoint(IDLE, x, y, z, stack);
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.idle", x, y, z));
            } else {
                addPoint(WORK, x, y, z, stack);
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.work", x, y, z));
            }
            addDimension(dimension, stack);
        }
        world.playSoundAtEntity(player, InitSounds.COMPASS_POINT, 0.8F, 1.5F);
        return true;
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (!(target instanceof EntityMaid) || player.worldObj.isRemote) {
            return false;
        }
        EntityMaid maid = (EntityMaid) target;
        if (player.isSneaking()) {
            maid.resetScheduleToWorkPoint();
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.maid_clear"));
            player.worldObj.playSoundAtEntity(player, InitSounds.COMPASS_POINT, 0.8F, 1.5F);
            return true;
        }
        if (!hasKappaCompassData(stack)) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.no_data"));
            return true;
        }
        if (hasDimension(stack) && getDimension(stack) != maid.worldObj.provider.dimensionId) {
            player.addChatMessage(
                new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.maid_dimension_check"));
            return true;
        }
        if (hasDimension(stack)) {
            maid.setScheduleDimension(getDimension(stack));
        }
        for (String type : new String[] { WORK, IDLE, REST }) {
            int[] point = getPoint(type, stack);
            if (point != null) {
                maid.setSchedulePoint(type, point[0], point[1], point[2]);
            }
        }
        maid.setScheduleConfigured(true);
        player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.kappa_compass.maid_write"));
        player.worldObj.playSoundAtEntity(player, InitSounds.COMPASS_POINT, 0.8F, 1.5F);
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (hasKappaCompassData(stack)) {
            if (hasDimension(stack)) {
                list.add(
                    EnumChatFormatting.GOLD + StatCollector.translateToLocalFormatted(
                        "tooltips.touhou_little_maid.fox_scroll.dimension",
                        getDimension(stack)));
            }
            addPointTooltip(list, stack, WORK, "message.touhou_little_maid.kappa_compass.work", EnumChatFormatting.RED);
            addPointTooltip(
                list,
                stack,
                IDLE,
                "message.touhou_little_maid.kappa_compass.idle",
                EnumChatFormatting.GREEN);
            addPointTooltip(
                list,
                stack,
                REST,
                "message.touhou_little_maid.kappa_compass.sleep",
                EnumChatFormatting.BLUE);
            list.add("");
        }
        list.add(StatCollector.translateToLocal("message.touhou_little_maid.kappa_compass.usage.set_pos"));
        list.add(StatCollector.translateToLocal("message.touhou_little_maid.kappa_compass.usage.clear_pos"));
        list.add(StatCollector.translateToLocal("message.touhou_little_maid.kappa_compass.usage.write_pos_to_maid"));
        list.add(StatCollector.translateToLocal("message.touhou_little_maid.kappa_compass.usage.clear_maid_pos"));
    }

    @SuppressWarnings("unchecked")
    private static void addPointTooltip(List list, ItemStack stack, String type, String langKey,
        EnumChatFormatting color) {
        int[] point = getPoint(type, stack);
        if (point != null) {
            list.add(color + StatCollector.translateToLocalFormatted(langKey, point[0], point[1], point[2]));
        }
    }

    private static double distanceSq(int[] pos, int x, int y, int z) {
        double dx = pos[0] - x;
        double dy = pos[1] - y;
        double dz = pos[2] - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
