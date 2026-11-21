package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.StatCollector;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code item/ItemCamera.java}. Right-clicking photographs a
 * nearby owned maid into an {@link ItemPhoto}. Upstream uses a ray trace
 * helper; 1.7.10 reimplements it with {@link AxisAlignedBB#calculateIntercept}.
 *
 * <p>
 * The 1.20 3D first-person camera model needs a custom item renderer; the
 * 1.7.10 port uses the flat {@code camera.png} icon for now.
 * </p>
 */
public class ItemCamera extends AbstractStoreMaidItem {

    private static final double SEARCH_DISTANCE = 8.0D;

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

    private static void takePhoto(ItemStack camera, World world, EntityPlayer player, EntityMaid maid) {
        if (!world.isRemote && maid.isEntityAlive()
            && maid.isOwnedBy(player)
            && player.getDistanceSqToEntity(maid) <= SEARCH_DISTANCE * SEARCH_DISTANCE
            && player.canEntityBeSeen(maid)
            && !(maid.ridingEntity instanceof EntitySit seat && EntitySit.MAID_BED.equals(seat.getJoyType()))) {
            ItemStack photo = new ItemStack(ModItems.PHOTO);
            storeMaidData(photo, maid);
            // Captured maids resume following after release instead of returning to their old home.
            var data = getMaidData(photo);
            data.setByte("MaidFlags", (byte) (data.getByte("MaidFlags") & ~1));
            setMaidData(photo, data);
            EntityItem dropped = new EntityItem(world, player.posX, player.posY + 0.5D, player.posZ, photo);
            dropped.delayBeforeCanPickup = 10;
            if (!world.spawnEntityInWorld(dropped)) {
                return;
            }
            if (maid.ridingEntity != null) {
                maid.mountEntity(null);
            }
            maid.setDead();
            if (!player.capabilities.isCreativeMode) {
                camera.damageItem(1, player);
            }
            world.playSoundEffect(
                player.posX,
                player.posY,
                player.posZ,
                "random.click",
                1.0F,
                world.rand.nextFloat() * 0.1F + 0.9F);
        }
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
