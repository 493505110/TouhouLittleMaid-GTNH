package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;

/**
 * Minimal maid entity for milestone P1.
 *
 * <p>
 * Upstream {@code EntityMaid} extends {@code TamableAnimal} and drives
 * following through {@code MaidFollowOwnerTask} on a Brain. The 1.7.10 port
 * mirrors that task's thresholds (restrict radius 8, start 6, teleport 10,
 * stop 2) in {@link EntityAIMaidFollowOwner}.
 * </p>
 *
 * <p>
 * PORT: upstream {@code entity/passive/EntityMaid.java}.
 * </p>
 */
public class EntityMaid extends EntityTameable {

    /** Upstream {@code MaidFollowOwnerTask(0.5f, 2)} on a 0.7 base speed. */
    public static final double FOLLOW_SPEED = 1.0D;
    /** Upstream restrict radius default (MaidNonHomeRange = 8). */
    public static final int RESTRICT_RADIUS = 8;

    public EntityMaid(World world) {
        super(world);
        setSize(0.6F, 1.8F);
        getNavigator().setAvoidsWater(true);

        tasks.addTask(1, new EntityAISwimming(this));
        // EntityAISit stops the navigator while sitting.
        tasks.addTask(2, this.aiSit);
        tasks.addTask(3, new EntityAIMaidFollowOwner(this));
        tasks.addTask(6, new EntityAIWander(this, 1.0D));
        tasks.addTask(7, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        // 1.20 base 0.7 * follow speedModifier 0.5.
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.35D);
    }

    /**
     * Temporary interaction until the maid GUI lands: first click tames,
     * owner click toggles sitting.
     */
    @Override
    public boolean interact(EntityPlayer player) {
        if (worldObj.isRemote) {
            return super.interact(player);
        }
        EntityLivingBase owner = getOwner();
        if (owner == null) {
            setMaidOwner(player);
            // EntityWolf taming behaviour: let EntityAISit own the sitting flag.
            this.aiSit.setSitting(true);
            player.addChatMessage(new net.minecraft.util.ChatComponentText("Maid tamed"));
            return true;
        }
        if (owner == player) {
            // PORT: upstream/vanilla wolves toggle aiSit, not the DataWatcher.
            boolean nowSitting = !isSitting();
            this.aiSit.setSitting(nowSitting);
            player.addChatMessage(
                new net.minecraft.util.ChatComponentText("Maid " + (nowSitting ? "sitting" : "standing")));
            return true;
        }
        player.addChatMessage(
            new net.minecraft.util.ChatComponentText("Maid is owned by " + owner.getCommandSenderName() + ", not you"));
        return super.interact(player);
    }

    /**
     * 1.7.10's {@code EntityTameable} stores the owner as a UUID string in
     * DataWatcher 17 and resolves it back to an entity in {@code getOwner()}.
     * Passing a player name here silently yields a null owner.
     */
    public void setMaidOwner(EntityPlayer player) {
        func_152115_b(
            player.getUniqueID()
                .toString());
        setTamed(true);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable ageable) {
        return new EntityMaid(worldObj);
    }

    /**
     * PORT: upstream {@code EntityMaid#teleportToOwner} — ten random attempts
     * in a 7x3x7 box around the owner, rejecting positions closer than two
     * blocks horizontally and positions that cannot be stood on.
     */
    public boolean teleportToOwner(EntityLivingBase owner) {
        int ownerX = MathHelper.floor_double(owner.posX);
        int ownerY = MathHelper.floor_double(owner.posY);
        int ownerZ = MathHelper.floor_double(owner.posZ);
        for (int i = 0; i < 10; i++) {
            int x = ownerX + this.rand.nextInt(7) - 3;
            int y = ownerY + this.rand.nextInt(3) - 1;
            int z = ownerZ + this.rand.nextInt(7) - 3;
            if (maybeTeleportTo(owner, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private boolean maybeTeleportTo(EntityLivingBase owner, int x, int y, int z) {
        if (Math.abs(x - owner.posX) < 2.0D && Math.abs(z - owner.posZ) < 2.0D) {
            return false;
        }
        if (!canTeleportTo(x, y, z)) {
            return false;
        }
        setLocationAndAngles(x + 0.5D, (double) y, z + 0.5D, this.rotationYaw, this.rotationPitch);
        getNavigator().clearPathEntity();
        return true;
    }

    private boolean canTeleportTo(int x, int y, int z) {
        Block below = worldObj.getBlock(x, y - 1, z);
        if (below == Blocks.lava || below == Blocks.flowing_lava || below == Blocks.fire || below == Blocks.cactus) {
            return false;
        }
        if (!World.doesBlockHaveSolidTopSurface(worldObj, x, y - 1, z)) {
            return false;
        }
        return isFree(worldObj, x, y, z) && isFree(worldObj, x, y + 1, z);
    }

    private static boolean isFree(World world, int x, int y, int z) {
        return world.isAirBlock(x, y, z) || world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z);
    }
}
