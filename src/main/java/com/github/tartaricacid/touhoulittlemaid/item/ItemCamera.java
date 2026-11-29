package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

/**
 * PORT: upstream {@code item/ItemCamera.java}. Right-clicking photographs a
 * nearby owned maid into an {@link ItemPhoto}. Upstream uses a ray trace
 * helper; 1.7.10 reimplements it with {@link AxisAlignedBB#calculateIntercept}.
 */
public class ItemCamera extends AbstractStoreMaidItem {

    private static final double SEARCH_DISTANCE = 8.0D;
    private static final int COOLDOWN_TICKS = 20;

    private final Map<EntityPlayer, Long> readyAt = new WeakHashMap<>();

    public ItemCamera() {
        super("camera");
        setMaxStackSize(1);
        setMaxDamage(50);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        EntityMaid maid = rayTraceMaid(player, SEARCH_DISTANCE);
        if (maid != null) {
            takePhoto(stack, world, player, maid);
        }
        return stack;
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (target instanceof EntityMaid && ((EntityMaid) target).isOwnedBy(player)) {
            takePhoto(stack, player.worldObj, player, (EntityMaid) target);
            return true;
        }
        return false;
    }

    private void takePhoto(ItemStack camera, World world, EntityPlayer player, EntityMaid maid) {
        if (world instanceof WorldServer server && camera.stackSize > 0
            && world.getTotalWorldTime() >= readyAt.getOrDefault(player, 0L)
            && maid.isEntityAlive()
            && maid.isOwnedBy(player)
            && player.getDistanceSqToEntity(maid) <= SEARCH_DISTANCE * SEARCH_DISTANCE
            && player.canEntityBeSeen(maid)
            && !maid.isSleeping()) {
            ItemStack photo = new ItemStack(ModItems.PHOTO);
            // Captured maids resume following after release instead of returning to their old home.
            var data = writeMaidData(maid);
            data.setByte("MaidFlags", (byte) (data.getByte("MaidFlags") & ~1));
            storeMaidData(photo, maid, data);
            EntityItem dropped = new EntityItem(world, player.posX, player.posY + 0.5D, player.posZ, photo);
            dropped.delayBeforeCanPickup = 10;
            if (!world.spawnEntityInWorld(dropped)) {
                return;
            }
            readyAt.put(player, world.getTotalWorldTime() + COOLDOWN_TICKS);
            server.func_147487_a(
                "explode",
                maid.posX,
                maid.posY + maid.height * 0.5D,
                maid.posZ,
                20,
                0.3D,
                0.35D,
                0.3D,
                0.02D);
            if (maid.ridingEntity != null) {
                maid.mountEntity(null);
            }
            maid.setDead();
            if (!player.capabilities.isCreativeMode) {
                camera.damageItem(1, player);
            }
            world.playSoundEffect(player.posX, player.posY, player.posZ, InitSounds.CAMERA_USE, 1.0F, 1.0F);
            MaidAchievements.PHOTO_MAID.award(player);
        }
    }

    /** Converts a complete backup snapshot to the existing photo format without moving a live maid. */
    public static ItemStack createMaidPhoto(World world, NBTTagCompound backupData) {
        if (world == null || world.isRemote || backupData == null || backupData.hasNoTags()) {
            return null;
        }
        Class<?> entityType = EntityList.stringToClassMapping.get(backupData.getString("id"));
        if (entityType == null || !EntityMaid.class.isAssignableFrom(entityType)) {
            return null;
        }
        EntityMaid maid = new EntityMaid(world);
        try {
            maid.readFromNBT((NBTTagCompound) backupData.copy());
        } catch (RuntimeException e) {
            return null;
        }
        if (!maid.isEntityAlive()) {
            return null;
        }
        maid.setHomeMode(false);
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        storeMaidData(photo, maid, writeMaidData(maid));
        return photo;
    }

    /** Delivers a restored photo to its owner; a failed drop leaves the backup available for retry. */
    public static boolean giveMaidPhoto(World world, NBTTagCompound backupData, EntityPlayer player) {
        if (world == null || player == null
            || backupData == null
            || player.worldObj != world
            || world.isRemote
            || !player.getUniqueID()
                .toString()
                .equals(backupData.getString("OwnerUUID"))) {
            return false;
        }
        ItemStack photo = createMaidPhoto(world, backupData);
        if (photo == null) {
            return false;
        }
        if (player.inventory.addItemStackToInventory(photo)) {
            return true;
        }
        EntityItem dropped = new EntityItem(world, player.posX, player.posY + 0.5D, player.posZ, photo);
        dropped.delayBeforeCanPickup = 10;
        return world.spawnEntityInWorld(dropped);
    }

    /** Closest owned maid whose hitbox the player's look vector crosses. */
    private static EntityMaid rayTraceMaid(EntityPlayer player, double distance) {
        Vec3 start = Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3 look = player.getLook(1.0F);
        Vec3 end = start.addVector(look.xCoord * distance, look.yCoord * distance, look.zCoord * distance);
        AxisAlignedBB search = player.boundingBox.expand(distance, distance, distance);
        EntityMaid best = null;
        double bestDistance = distance * distance;
        for (Object obj : player.worldObj.getEntitiesWithinAABB(EntityMaid.class, search)) {
            EntityMaid maid = (EntityMaid) obj;
            if (!maid.isEntityAlive() || !maid.isOwnedBy(player) || !player.canEntityBeSeen(maid)) {
                continue;
            }
            MovingObjectPosition hit = maid.boundingBox.expand(0.15D, 0.15D, 0.15D)
                .calculateIntercept(start, end);
            if (hit != null) {
                double squared = start.squareDistanceTo(hit.hitVec);
                if (squared < bestDistance) {
                    bestDistance = squared;
                    best = maid;
                }
            }
        }
        return best;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.DARK_GREEN + StatCollector.translateToLocal("tooltips.touhou_little_maid.camera.desc"));
    }
}
