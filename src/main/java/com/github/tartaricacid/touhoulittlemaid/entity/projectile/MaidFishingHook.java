package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.entity.fishing.IFishingType;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidFishedEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.fishing.FishingTypeManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
import com.github.tartaricacid.touhoulittlemaid.loot.PowerPointLoot;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFishing;

// PORT: upstream entity/projectile/MaidFishingHook — Forge FishingHooks replaces 1.20 fishing loot tables.
public class MaidFishingHook extends Entity {

    private static final int MAX_OUT_OF_WATER_TICKS = 10;
    private static final int DATA_OWNER = 20;
    private static final int DATA_BITING = 21;
    private int waitTicks;
    private int approachTicks;
    private int biteTicks;
    private int outOfWaterTicks;
    private int lure;
    private int luck;
    private boolean openWater = true;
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
        EntityMaid maid = getMaidOwner();
        if (isDead) return;
        if (worldObj.isRemote) {
            if (maid != null) maid.setFishingHook(this);
            if (dataWatcher.getWatchableObjectByte(DATA_BITING) != 0) {
                worldObj.spawnParticle("bubble", posX, posY, posZ, 0, 0.05D, 0);
            }
            return;
        }
        if (!validOwner(maid)) {
            setDead();
            return;
        }
        // A hook from a replaced rod must not overwrite the new cast before it dies.
        maid.setFishingHook(this);
        int x = MathHelper.floor_double(posX);
        int y = MathHelper.floor_double(posY);
        int z = MathHelper.floor_double(posZ);
        if (!worldObj.blockExists(x, y, z)) {
            setDead();
            return;
        }
        boolean onWaterSurface = worldObj.getBlock(x, y, z)
            .getMaterial() == Material.water;
        updateOpenWater(x, y, z);
        boolean suitable = fishingType.suitableFishingHook(maid, worldObj, castRod, x, y, z);
        if (!suitable && !allowsTemporaryDrySurface(x, y, z)) {
            setDead();
            return;
        }
        updateOutOfWaterTicks(onWaterSurface);
        // Only a tolerated dry tick pauses the hook. Custom fishing surfaces remain active.
        if (!suitable) return;
        tickFishing(maid, x, y, z);
    }

    // PORT: upstream MaidFishingHook#catchingFish and #onNibble.
    private void tickFishing(EntityMaid maid, int x, int y, int z) {
        if (biteTicks > 0) {
            if (--biteTicks <= 2 + rand.nextInt(9)) retrieve(maid);
            return;
        }
        if (approachTicks <= 0 && waitTicks <= 0) {
            waitTicks = 100 + rand.nextInt(501) - lure * 100;
            return;
        }
        int speed = worldObj.canLightningStrikeAt(x, y + 1, z) && rand.nextFloat() < 0.25F ? 2 : 1;
        if (!worldObj.canBlockSeeTheSky(x, y + 1, z) && rand.nextFloat() < 0.5F) speed--;
        if (approachTicks > 0) {
            approachTicks -= speed;
            if (approachTicks <= 0) {
                dataWatcher.updateObject(DATA_BITING, (byte) 1);
                playSound("random.splash", 0.25F, 1.0F);
                biteTicks = 20 + rand.nextInt(21);
            }
        } else {
            waitTicks -= speed;
            if (waitTicks <= 0) approachTicks = 20 + rand.nextInt(61);
        }
    }

    private void updateOutOfWaterTicks(boolean onWaterSurface) {
        if (onWaterSurface) {
            outOfWaterTicks = Math.max(0, outOfWaterTicks - 1);
        } else {
            outOfWaterTicks = Math.min(MAX_OUT_OF_WATER_TICKS, outOfWaterTicks + 1);
        }
    }

    private boolean allowsTemporaryDrySurface(int x, int y, int z) {
        return fishingType.allowsTemporaryOutOfWater() && worldObj.isAirBlock(x, y, z)
            && outOfWaterTicks < MAX_OUT_OF_WATER_TICKS;
    }

    private void updateOpenWater(int x, int y, int z) {
        if (biteTicks <= 0 && approachTicks <= 0) {
            openWater = true;
            return;
        }
        openWater = openWater && outOfWaterTicks < MAX_OUT_OF_WATER_TICKS && calculateOpenWater(x, y, z);
    }

    private boolean calculateOpenWater(int x, int y, int z) {
        OpenWaterType previousLayer = OpenWaterType.INVALID;
        for (int dy = -1; dy <= 2; dy++) {
            OpenWaterType layer = getOpenWaterTypeForArea(x, y + dy, z);
            if (layer == OpenWaterType.INVALID
                || (layer == OpenWaterType.ABOVE_WATER && previousLayer == OpenWaterType.INVALID)
                || (layer == OpenWaterType.INSIDE_WATER && previousLayer == OpenWaterType.ABOVE_WATER)) {
                return false;
            }
            previousLayer = layer;
        }
        return true;
    }

    private OpenWaterType getOpenWaterTypeForArea(int centerX, int y, int centerZ) {
        OpenWaterType areaType = null;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int x = centerX + dx;
                int z = centerZ + dz;
                OpenWaterType blockType = getOpenWaterTypeForBlock(x, y, z);
                if (blockType == OpenWaterType.INVALID || (areaType != null && blockType != areaType)) {
                    return OpenWaterType.INVALID;
                }
                areaType = blockType;
            }
        }
        return areaType == null ? OpenWaterType.INVALID : areaType;
    }

    private OpenWaterType getOpenWaterTypeForBlock(int x, int y, int z) {
        if (!worldObj.blockExists(x, y, z)) {
            return OpenWaterType.INVALID;
        }
        Block block = worldObj.getBlock(x, y, z);
        if (worldObj.isAirBlock(x, y, z) || block == Blocks.waterlily) {
            return OpenWaterType.ABOVE_WATER;
        }
        if ((block == Blocks.water || block == Blocks.flowing_water) && worldObj.getBlockMetadata(x, y, z) == 0
            && block.getCollisionBoundingBoxFromPool(worldObj, x, y, z) == null) {
            return OpenWaterType.INSIDE_WATER;
        }
        return OpenWaterType.INVALID;
    }

    public boolean isOpenWaterFishing() {
        return openWater;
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
        List<ItemStack> loot = new ArrayList<>(getLoot());
        addExtraLoot(loot);
        MaidFishedEvent event = new MaidFishedEvent(loot, onGround ? 2 : 1, this);
        if (!MinecraftForge.EVENT_BUS.post(event)) {
            spawnLoot(event.getDrops(), maid);
            afterFishing();
        }
        hurtRod(maid, castRod, event.getRodDamage());
        maid.swingItem();
        maid.playSound("random.bow", 1.0F, 0.4F / (rand.nextFloat() * 0.4F + 0.8F));
        setDead();
    }

    protected List<ItemStack> getLoot() {
        return PowerPointLoot.getFishingLoot(rand, rand.nextFloat(), luck, lure);
    }

    protected void addExtraLoot(List<ItemStack> loot) {}

    protected void spawnLoot(List<ItemStack> loot, EntityMaid maid) {
        for (ItemStack result : loot) {
            if (result == null || result.stackSize <= 0) {
                continue;
            }
            EntityItem drop = new EntityItem(worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, result);
            drop.motionX = 0;
            drop.motionY = 0.1D;
            drop.motionZ = 0;
            worldObj.spawnEntityInWorld(drop);
            worldObj.spawnEntityInWorld(
                new EntityXPOrb(worldObj, maid.posX, maid.posY + 0.5D, maid.posZ, 1 + rand.nextInt(6)));
            if (result.getItem() == Items.enchanted_book) {
                MaidAchievements.MAID_FISHING_ENCHANTED_BOOK.award(maid.getOwner());
            }
        }
    }

    protected void afterFishing() {
        EntityMaid maid = getMaidOwner();
        if (maid != null) {
            MaidAchievements.MAID_FISHING.award(maid.getOwner());
        }
    }

    protected void hurtRod(EntityMaid maid, ItemStack rod, int damage) {
        if (damage <= 0 || rod.stackSize <= 0) {
            return;
        }
        ToolDurability.hurtAndBreak(rod, Math.min(damage, Integer.MAX_VALUE - Math.max(0, rod.getItemDamage())), maid);
        if (rod.stackSize <= 0 && maid.getHeldItem() == rod) {
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        }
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

    private enum OpenWaterType {
        ABOVE_WATER,
        INSIDE_WATER,
        INVALID
    }
}
