package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.FishingHooks;

import com.github.tartaricacid.touhoulittlemaid.api.entity.fishing.IFishingType;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.fishing.FishingTypeManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFishing;

// PORT: upstream entity/projectile/MaidFishingHook — Forge FishingHooks replaces 1.20 fishing loot tables.
public class MaidFishingHook extends Entity {

    private static final int DATA_OWNER = 20;
    private static final int DATA_BITING = 21;
    private int waitTicks;
    private int approachTicks;
    private int biteTicks;
    private int lure;
    private int luck;
    private ItemStack castRod;
    private IFishingType fishingType;

    public MaidFishingHook(World world) {
        super(world);
        setSize(0.25F, 0.25F);
        noClip = true;
    }

    public MaidFishingHook(EntityMaid maid, Vec3 water) {
        this(maid.worldObj);
        dataWatcher.updateObject(DATA_OWNER, maid.getEntityId());
        setPosition(water.xCoord, water.yCoord, water.zCoord);
        castRod = maid.getHeldItem();
        fishingType = FishingTypeManager.getFishingType(castRod);
        lure = EnchantmentHelper.func_151387_h(maid);
        luck = EnchantmentHelper.func_151386_g(maid);
        waitTicks = Math.max(20, 100 + rand.nextInt(501) - lure * 100);
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(DATA_OWNER, -1);
        dataWatcher.addObject(DATA_BITING, (byte) 0);
    }

    public EntityMaid getMaidOwner() {
        Entity owner = worldObj.getEntityByID(dataWatcher.getWatchableObjectInt(DATA_OWNER));
        return owner instanceof EntityMaid ? (EntityMaid) owner : null;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (worldObj.isRemote) {
            if (dataWatcher.getWatchableObjectByte(DATA_BITING) != 0) {
                worldObj.spawnParticle("bubble", posX, posY, posZ, 0, 0.05D, 0);
            }
            return;
        }
        EntityMaid maid = getMaidOwner();
        if (!validOwner(maid)) {
            setDead();
            return;
        }
        int x = MathHelper.floor_double(posX);
        int y = MathHelper.floor_double(posY);
        int z = MathHelper.floor_double(posZ);
        if (!worldObj.blockExists(x, y, z) || !fishingType.suitableFishingHook(maid, worldObj, castRod, x, y, z)) {
            setDead();
            return;
        }
        if (biteTicks > 0) {
            if (--biteTicks == 0) {
                retrieve(maid);
            }
        } else if (approachTicks > 0) {
            if (--approachTicks == 0) {
                dataWatcher.updateObject(DATA_BITING, (byte) 1);
                playSound("random.splash", 0.25F, 1.0F);
                biteTicks = 2 + rand.nextInt(9);
            }
        } else {
            int speed = worldObj.canLightningStrikeAt(x, y + 1, z) && rand.nextFloat() < 0.25F ? 2 : 1;
            if (!worldObj.canBlockSeeTheSky(x, y + 1, z) && rand.nextFloat() < 0.5F) {
                speed--;
            }
            waitTicks -= speed;
            if (waitTicks <= 0) {
                approachTicks = 20 + rand.nextInt(61);
            }
        }
    }

    private boolean validOwner(EntityMaid maid) {
        return maid != null && maid.isEntityAlive()
            && maid.ridingEntity != null
            && !maid.isSitting()
            && maid.getBrain()
                .getBaseActivity() == MaidActivity.WORK
            && TaskFishing.ID.equals(maid.getTaskId())
            && maid.getHeldItem() == castRod
            && castRod != null
            && castRod.stackSize > 0
            && fishingType != null
            && fishingType.isFishingRod(castRod)
            && getDistanceSqToEntity(maid) < 256.0D;
    }

    private void retrieve(EntityMaid maid) {
        ItemStack result = FishingHooks.getRandomFishable(rand, rand.nextFloat(), luck, lure);
        if (result != null && result.stackSize > 0) {
            EntityItem drop = new EntityItem(worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, result);
            drop.motionX = 0;
            drop.motionY = 0.1D;
            drop.motionZ = 0;
            worldObj.spawnEntityInWorld(drop);
            worldObj.spawnEntityInWorld(
                new EntityXPOrb(worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, 1 + rand.nextInt(6)));
            castRod.damageItem(1, maid);
            if (castRod.stackSize <= 0) {
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
            }
            maid.swingItem();
        }
        setDead();
    }

    @Override
    public boolean writeToNBTOptional(NBTTagCompound tag) {
        return false;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        setDead();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {}
}
