package com.github.tartaricacid.touhoulittlemaid.entity.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemNameTag;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

// PORT: upstream entity/item/AbstractEntityFromItem — vehicles use Entity and a synced name in 1.7.10.
public abstract class AbstractEntityFromItem extends Entity {

    private static final int DATA_CUSTOM_NAME = 24;

    protected AbstractEntityFromItem(World world) {
        super(world);
    }

    @Override
    protected void entityInit() {
        dataWatcher.addObject(DATA_CUSTOM_NAME, "");
    }

    public void copyNameFrom(ItemStack stack) {
        if (stack.hasDisplayName()) {
            dataWatcher.updateObject(DATA_CUSTOM_NAME, stack.getDisplayName());
        }
    }

    public String getCustomName() {
        return dataWatcher.getWatchableObjectString(DATA_CUSTOM_NAME);
    }

    protected boolean interactNameTag(EntityPlayer player) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || !(held.getItem() instanceof ItemNameTag) || !held.hasDisplayName()) {
            return false;
        }
        // PORT: upstream NameTagItem accepts these LivingEntity vehicles; the 1.7.10 item only accepts EntityLiving.
        // A named tag consumes the interaction even for a dead target, but only live server entities are mutated.
        if (!worldObj.isRemote && isEntityAlive()) {
            copyNameFrom(held);
            --held.stackSize;
        }
        return true;
    }

    @Override
    public String getCommandSenderName() {
        return getCustomName().isEmpty() ? super.getCommandSenderName() : getCustomName();
    }

    protected abstract ItemStack createDrop();

    protected abstract boolean canRecover(EntityPlayer player);

    @Override
    public boolean hitByEntity(Entity attacker) {
        // PORT: skipAttackInteraction runs before the player's attack and its side effects.
        return attacker instanceof EntityPlayer player && !worldObj.canMineBlock(
            player,
            MathHelper.floor_double(posX),
            MathHelper.floor_double(posY),
            MathHelper.floor_double(posZ));
    }

    // 1.7.10 sprint attacks call addVelocity directly, bypassing canBePushed.
    @Override
    public void addVelocity(double x, double y, double z) {}

    @Override
    public void onStruckByLightning(EntityLightningBolt lightningBolt) {}

    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (worldObj.isRemote || isDead
            || isEntityInvulnerable()
            || source.getSourceOfDamage() != source.getEntity()
            || !(source.getEntity() instanceof EntityPlayer player)
            || hitByEntity(player)) {
            return false;
        }
        if (player.isSneaking()) {
            if (riddenByEntity != null) {
                riddenByEntity.mountEntity(null);
            }
            playSound("dig.cloth", 1.0F, 1.0F);
            if (player.capabilities.isCreativeMode || canRecover(player)) {
                setDead();
                // Forge 1.7.10 worlds lack this gamerule by default.
                if (!worldObj.getGameRules()
                    .hasRule("doEntityDrops") || worldObj.getGameRules()
                        .getGameRuleBooleanValue("doEntityDrops")) {
                    ItemStack stack = createDrop();
                    if (!getCustomName().isEmpty()) {
                        stack.setStackDisplayName(getCustomName());
                    }
                    entityDropItem(stack, 0.0F);
                }
            }
        }
        return true;
    }

    @Override
    public ItemStack getPickedResult(MovingObjectPosition target) {
        // PORT: upstream getPickedResult returns getKilledStack directly; only recovery copies the entity name.
        return createDrop();
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        dataWatcher.updateObject(DATA_CUSTOM_NAME, tag.getString("CustomName"));
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        if (!getCustomName().isEmpty()) {
            tag.setString("CustomName", getCustomName());
        }
    }
}
