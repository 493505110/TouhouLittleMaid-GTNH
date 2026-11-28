package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import net.minecraft.entity.EntityLivingBase;

import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang.variable.MoveInputVariable;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.processor.IBone;

/** YSM bindings used by upstream Gecko model packs. */
public class YSMBinding extends ContextBinding {

    public static final YSMBinding INSTANCE = new YSMBinding();

    private YSMBinding() {
        function(
            "bone_rot",
            new BoneTransformFunction(
                bone -> -Math.toDegrees(bone.getRotationX()),
                bone -> -Math.toDegrees(bone.getRotationY()),
                bone -> Math.toDegrees(bone.getRotationZ())));
        function("bone_pos", new BoneTransformFunction(IBone::getPositionX, IBone::getPositionY, IBone::getPositionZ));
        function("bone_scale", new BoneTransformFunction(IBone::getScaleX, IBone::getScaleY, IBone::getScaleZ));
        function("first_order", new FirstOrderFunction());
        function("second_order", new SecondOrderFunction());

        entityVar("input_vertical", MoveInputVariable::getVertical);
        entityVar("input_horizontal", MoveInputVariable::getHorizontal);

        var("head_yaw", ctx -> ctx.data().netHeadYaw);
        var("head_pitch", ctx -> ctx.data().headPitch);
        var("first_person_mod_hide", ctx -> false);
        var("rendering_in_inventory", ctx -> false);
        livingEntityVar("food_level", ctx -> getFoodLevel(ctx.entity()));
        // 1.7.10 has no vanilla elytra equipment.
        livingEntityVar("has_elytra", ctx -> false);
        livingEntityVar("has_helmet", ctx -> hasArmor(ctx.entity(), MaidInventory.HEAD));
        livingEntityVar("has_chest_plate", ctx -> hasArmor(ctx.entity(), MaidInventory.CHEST));
        livingEntityVar("has_leggings", ctx -> hasArmor(ctx.entity(), MaidInventory.LEGS));
        livingEntityVar("has_boots", ctx -> hasArmor(ctx.entity(), MaidInventory.FEET));
        livingEntityVar(
            "has_mainhand",
            ctx -> ctx.entity()
                .getHeldItem() != null ? 1.0D : 0.0D);
        livingEntityVar(
            "has_offhand",
            ctx -> ctx.entity() instanceof EntityMaid maid && maid.getItemInHand(MaidInventory.OFF_HAND) != null ? 1.0D
                : 0.0D);
        livingEntityVar("is_close_eyes", ctx -> isCloseEyes(ctx.entity()) ? 1.0D : 0.0D);
    }

    private static int getFoodLevel(EntityLivingBase entity) {
        var attribute = entity.getEntityAttribute(EntityMaid.MAID_HUNGER);
        return attribute == null ? 20 : (int) attribute.getAttributeValue();
    }

    private static boolean hasArmor(EntityLivingBase entity, int maidSlot) {
        return entity instanceof EntityMaid maid ? maid.getMaidInventory()
            .getStackInSlot(maidSlot) != null
            : entity.getEquipmentInSlot(MaidInventory.EQUIPMENT_SLOTS - maidSlot) != null;
    }

    private static boolean isCloseEyes(EntityLivingBase entity) {
        long phase = Math.abs(
            entity.getUniqueID()
                .getLeastSignificantBits())
            % 10;
        double remainder = (entity.ticksExisted + phase) % 90;
        return remainder > 85.0D && remainder < 90.0D;
    }
}
