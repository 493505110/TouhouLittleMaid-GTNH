package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.util.Objects;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.IExtendedEntityProperties;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream GeckoEntityMaidRenderer — adapt a Forge 1.7.10 mob to the port's maid animation renderer.
public final class RenderConvertedMaid extends RenderLiving {

    private static final String VIEW_KEY = TouhouLittleMaid.MOD_ID + ":render_view";
    private final Render original;
    private final RenderMaid maidRenderer = new RenderMaid();

    /** Register this for an entity class with RenderingRegistry. */
    public RenderConvertedMaid(Render original, float shadowSize) {
        super(new ModelBase() {}, shadowSize);
        this.original = Objects.requireNonNull(original);
    }

    @Override
    public void setRenderManager(RenderManager manager) {
        super.setRenderManager(manager);
        this.original.setRenderManager(manager);
        this.maidRenderer.setRenderManager(manager);
    }

    @Override
    public void doRender(EntityLiving mob, double x, double y, double z, float yaw, float partialTicks) {
        IMaid maid = mob.isInvisible() ? null : IMaid.convert(mob);
        String model = maid == null ? null : maid.getModelId();
        if (model == null || !MaidModelPacks.exists(model)
            || !renderConverted(mob, maid, model, x, y, z, partialTicks)) {
            this.original.doRender(mob, x, y, z, yaw, partialTicks);
            return;
        }
        passSpecialRender(mob, x, y, z);
        func_110827_b(mob, x, y, z, yaw, partialTicks);
    }

    private boolean renderConverted(EntityLiving mob, IMaid maid, String model, double x, double y, double z,
        float partialTicks) {
        var properties = mob.getExtendedProperties(VIEW_KEY);
        RenderView view;
        if (properties instanceof RenderView existing) {
            view = existing;
        } else {
            view = new RenderView(mob.worldObj);
            mob.registerExtendedProperties(VIEW_KEY, view);
        }
        view.copyPose(mob, maid, model);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            return this.maidRenderer.renderAppearance(view, x, y, z, partialTicks, false);
        } finally {
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        var entry = MaidModelPacks.defaultEntry();
        return entry == null ? null : entry.texture();
    }

    private static final class RenderView extends EntityMaid implements IExtendedEntityProperties {

        private IMaidTask task;

        private RenderView(World world) {
            super(world);
        }

        private void copyPose(EntityLiving mob, IMaid maid, String model) {
            setSkinId(model);
            this.task = maid.getTask();
            this.ticksExisted = mob.ticksExisted;
            setPosition(mob.posX, mob.posY, mob.posZ);
            this.prevPosX = mob.prevPosX;
            this.prevPosY = mob.prevPosY;
            this.prevPosZ = mob.prevPosZ;
            this.motionX = mob.motionX;
            this.motionY = mob.motionY;
            this.motionZ = mob.motionZ;
            this.rotationYaw = mob.renderYawOffset;
            this.prevRotationYaw = mob.prevRenderYawOffset;
            this.rotationYawHead = mob.rotationYawHead;
            this.prevRotationYawHead = mob.prevRotationYawHead;
            this.rotationPitch = mob.rotationPitch;
            this.prevRotationPitch = mob.prevRotationPitch;
            this.limbSwing = mob.limbSwing;
            this.limbSwingAmount = mob.limbSwingAmount;
            this.prevLimbSwingAmount = mob.prevLimbSwingAmount;
            this.onGround = mob.onGround;
            this.inWater = mob.isInWater();
            this.ridingEntity = mob.ridingEntity;
            this.riddenByEntity = mob.riddenByEntity;
            this.hurtTime = mob.hurtTime;
            this.deathTime = mob.deathTime;
            this.swingProgress = mob.swingProgress;
            this.prevSwingProgress = mob.prevSwingProgress;
            this.isSwingInProgress = mob.isSwingInProgress;
            setSitting(maid.isMaidInSittingPose());
            setBegging(maid.isBegging());
            setSneaking(mob.isSneaking());
            setSprinting(mob.isSprinting());
            setGrowingAge(mob.isChild() ? -1 : 0);
            getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(mob.getMaxHealth());
            setHealth(mob.getHealth());
            var hunger = mob.getEntityAttribute(MAID_HUNGER);
            getEntityAttribute(MAID_HUNGER).setBaseValue(hunger == null ? 20.0D : hunger.getAttributeValue());
            for (int armorSlot = 1; armorSlot <= 4; armorSlot++) {
                copyEquipment(MaidInventory.EQUIPMENT_SLOTS - armorSlot, mob.getEquipmentInSlot(armorSlot));
            }
            copyEquipment(MaidInventory.MAIN_HAND, maid.getItemInHand(mob, MaidInventory.MAIN_HAND));
            copyEquipment(MaidInventory.OFF_HAND, maid.getItemInHand(mob, MaidInventory.OFF_HAND));
        }

        private void copyEquipment(int slot, ItemStack source) {
            MaidInventory inventory = getMaidInventory();
            if (!ItemStack.areItemStacksEqual(source, inventory.getStackInSlot(slot))) {
                inventory.setInventorySlotContents(slot, source == null ? null : source.copy());
            }
        }

        @Override
        public IMaidTask getTask() {
            return this.task == null ? super.getTask() : this.task;
        }

        @Override
        public String getTaskId() {
            return this.task == null ? super.getTaskId() : this.task.getId();
        }

        @Override
        public void saveNBTData(NBTTagCompound tag) {}

        @Override
        public void loadNBTData(NBTTagCompound tag) {}

        @Override
        public void init(Entity entity, World world) {}
    }
}
