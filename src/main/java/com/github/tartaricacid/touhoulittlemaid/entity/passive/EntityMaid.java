package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIFollowOwner;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * Minimal maid entity for milestone P1.
 *
 * <p>
 * Deliberately uses the vanilla biped model as a placeholder: the Gecko
 * model runtime arrives in P1.2. Upstream {@code EntityMaid} extends
 * {@code TamableAnimal} and carries ~123 KB of behaviour; this class grows
 * incrementally per {@code docs/PLAN.md}.
 * </p>
 *
 * <p>
 * PORT: upstream {@code entity/passive/EntityMaid.java}.
 * </p>
 */
public class EntityMaid extends EntityTameable {

    /** 1.7.10 {@code EntityTameable} stores the owner as a player name. */
    private static final double FOLLOW_SPEED = 1.0D;

    private int followCooldown;

    public EntityMaid(World world) {
        super(world);
        setSize(0.6F, 1.8F);
        getNavigator().setAvoidsWater(true);

        tasks.addTask(1, new EntityAISwimming(this));
        // EntityAISit stops the navigator while sitting. Without it the wander
        // task kept moving the maid after sitting down.
        tasks.addTask(2, this.aiSit);
        // Follow beyond two blocks, stop inside one.
        tasks.addTask(3, new EntityAIFollowOwner(this, FOLLOW_SPEED, 2.0F, 1.0F));
        tasks.addTask(6, new EntityAIWander(this, 1.0D));
        tasks.addTask(7, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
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
            setSitting(true);
            player.addChatMessage(new net.minecraft.util.ChatComponentText("Maid tamed"));
            return true;
        }
        if (owner == player) {
            setSitting(!isSitting());
            player.addChatMessage(
                new net.minecraft.util.ChatComponentText("Maid " + (isSitting() ? "sitting" : "standing")));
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

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (worldObj.isRemote) {
            return;
        }
        EntityLivingBase owner = getOwner();
        if (!isSitting() && owner != null && getDistanceSqToEntity(owner) > 4.0D) {
            // EntityAIFollowOwner did not produce paths in this setup, so keep
            // a direct fallback. Repath every ten ticks like vanilla wolves so
            // a moving player's new position is picked up promptly.
            if (--this.followCooldown <= 0) {
                this.followCooldown = 10;
                getNavigator().tryMoveToEntityLiving(owner, FOLLOW_SPEED);
                // Diagnostic: drive the move helper directly as well, to see
                // whether navigation or the move executor is the blocker.
                getMoveHelper().setMoveTo(owner.posX, owner.posY, owner.posZ, FOLLOW_SPEED);
            }
        }
        if (ticksExisted % 20 == 0) {
            TouhouLittleMaid.LOGGER.info(
                "maid debug: pos={} {} {} dist={} noPath={}",
                String.format("%.2f", posX),
                String.format("%.2f", posY),
                String.format("%.2f", posZ),
                owner == null ? "null" : String.format("%.2f", Math.sqrt(getDistanceSqToEntity(owner))),
                getNavigator().noPath());
        }
    }
}
