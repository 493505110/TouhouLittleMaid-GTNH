package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIFollowOwner;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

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

    public EntityMaid(World world) {
        super(world);
        setSize(0.6F, 1.8F);
        getNavigator().setAvoidsWater(true);

        tasks.addTask(1, new EntityAISwimming(this));
        tasks.addTask(2, new EntityAIFollowOwner(this, FOLLOW_SPEED, 10.0F, 2.0F));
        tasks.addTask(6, new EntityAIWander(this, 1.0D));
        tasks.addTask(7, new EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.movementSpeed).setBaseValue(0.3D);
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
        if (!isTamed()) {
            setTamed(true);
            setMaidOwner(player.getCommandSenderName());
            setSitting(true);
            return true;
        }
        if (player.getCommandSenderName()
            .equals(getOwner())) {
            setSitting(!isSitting());
            player.addChatMessage(
                new net.minecraft.util.ChatComponentText("Maid " + (isSitting() ? "sitting" : "standing")));
            return true;
        }
        player.addChatMessage(new net.minecraft.util.ChatComponentText("Maid is owned by " + getOwner() + ", not you"));
        return super.interact(player);
    }

    /**
     * 1.7.10's {@code EntityTameable} exposes the owner setter under its SRG
     * name only; wrap it so call sites stay readable.
     */
    public void setMaidOwner(String name) {
        func_152115_b(name);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable ageable) {
        return new EntityMaid(worldObj);
    }
}
