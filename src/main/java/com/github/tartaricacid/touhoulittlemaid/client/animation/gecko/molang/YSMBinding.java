package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import java.lang.reflect.Field;

import net.minecraft.block.BlockLadder;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang.variable.MoveInputVariable;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query.EmptyFunction;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.processor.IBone;

import cpw.mods.fml.relauncher.ReflectionHelper;

/** YSM bindings used by upstream Gecko model packs. */
public class YSMBinding extends ContextBinding {

    public static final YSMBinding INSTANCE = new YSMBinding();

    private YSMBinding() {
        MolangQueryFunctions.registerYsm(this);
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
        var(
            "weather",
            ctx -> ctx.level() == null ? 0
                : ctx.level()
                    .isThundering() ? 2
                        : ctx.level()
                            .isRaining() ? 1 : 0);
        var("dimension_name", ctx -> ctx.level() == null ? "" : dimensionName(ctx.level().provider.dimensionId));
        var("fps", ctx -> clientFps());

        entityVar("is_passenger", ctx -> ctx.entity().ridingEntity != null);
        entityVar("is_sleep", ctx -> MolangQueryFunctions.isSleeping(ctx.entity()));
        entityVar(
            "is_sneak",
            ctx -> ctx.entity().onGround && ctx.entity()
                .isSneaking());
        entityVar("is_open_air", ctx -> isOpenAir(ctx.entity()));
        entityVar(
            "eye_in_water",
            ctx -> ctx.entity()
                .isInsideOfMaterial(Material.water));
        entityVar(
            "air_supply",
            ctx -> ctx.entity()
                .getAir());
        var("first_person_mod_hide", ctx -> false);
        var("rendering_in_inventory", ctx -> false);
        livingEntityVar("food_level", ctx -> getFoodLevel(ctx.entity()));
        // 1.7.10 has no vanilla elytra equipment.
        livingEntityVar("has_elytra", ctx -> false);
        livingEntityVar("has_helmet", ctx -> MolangQueryFunctions.equipment(ctx.entity(), "head") != null);
        livingEntityVar("has_chest_plate", ctx -> MolangQueryFunctions.equipment(ctx.entity(), "chest") != null);
        livingEntityVar("has_leggings", ctx -> MolangQueryFunctions.equipment(ctx.entity(), "legs") != null);
        livingEntityVar("has_boots", ctx -> MolangQueryFunctions.equipment(ctx.entity(), "feet") != null);
        livingEntityVar("has_mainhand", ctx -> MolangQueryFunctions.equipment(ctx.entity(), "mainhand") != null);
        livingEntityVar("has_offhand", ctx -> MolangQueryFunctions.equipment(ctx.entity(), "offhand") != null);
        livingEntityVar("is_close_eyes", YSMBinding::isCloseEyes);
        livingEntityVar(
            "armor_value",
            ctx -> ctx.entity()
                .getTotalArmorValue());
        livingEntityVar("hurt_time", ctx -> ctx.entity().hurtTime);
        livingEntityVar(
            "on_ladder",
            ctx -> ctx.entity()
                .isOnLadder());
        livingEntityVar("ladder_facing", ctx -> ladderFacing(ctx.entity()));
        livingEntityVar(
            "arrow_count",
            ctx -> ctx.entity()
                .getArrowCountInEntity());
        livingEntityVar("attack_damage", ctx -> attribute(ctx.entity(), SharedMonsterAttributes.attackDamage));
        livingEntityVar("movement_speed", ctx -> attribute(ctx.entity(), SharedMonsterAttributes.movementSpeed));
        livingEntityVar(
            "knockback_resistance",
            ctx -> attribute(ctx.entity(), SharedMonsterAttributes.knockbackResistance));

        // Keep upstream's explicitly inert debugging/YSM-only compatibility values parseable.
        function("dump_equipped_item", new EmptyFunction());
        function("dump_relative_block", new EmptyFunction());
        function("bone_pivot_abs", new EmptyFunction());
        for (String name : new String[] { "dump_mods", "elytra_rot_x", "elytra_rot_y", "elytra_rot_z", "dump_effects",
            "dump_biome", "biome_category", "left_shoulder_parrot_variant", "right_shoulder_parrot_variant" }) {
            constValue(name, 0);
        }
        constValue("texture_name", "");
        var("has_left_shoulder_parrot", ctx -> false);
        var("has_right_shoulder_parrot", ctx -> false);
    }

    private static int getFoodLevel(EntityLivingBase entity) {
        var attribute = entity.getEntityAttribute(EntityMaid.MAID_HUNGER);
        return attribute == null ? 20 : (int) attribute.getAttributeValue();
    }

    private static boolean isCloseEyes(IContext<EntityLivingBase> context) {
        EntityLivingBase entity = context.entity();
        if (MolangQueryFunctions.isSleeping(entity)) return true;
        long phase = Math.abs(
            entity.getUniqueID()
                .getLeastSignificantBits())
            % 10;
        double tick = context.animationEvent() == null ? entity.ticksExisted
            : context.animationEvent()
                .getAnimationTick();
        double remainder = (tick + phase) % 90;
        return remainder > 85.0D && remainder < 90.0D;
    }

    private static double attribute(EntityLivingBase entity, IAttribute attribute) {
        var value = entity.getEntityAttribute(attribute);
        return value == null ? 0 : value.getAttributeValue();
    }

    private static int clientFps() {
        try {
            return FpsField.VALUE.getInt(null);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read native Minecraft FPS", failure);
        }
    }

    private static final class FpsField {

        // PORT: upstream Minecraft#getFps — 1.7.10 exposes only the private once-per-second counter.
        private static final Field VALUE = ReflectionHelper.findField(Minecraft.class, "debugFPS", "field_71470_ab");
    }

    private static boolean isOpenAir(Entity entity) {
        int x = MathHelper.floor_double(entity.posX);
        int y = MathHelper.floor_double(entity.posY);
        int z = MathHelper.floor_double(entity.posZ);
        // 1.7.10's height map replaces the modern MOTION_BLOCKING height map.
        return entity.worldObj.canBlockSeeTheSky(x, y, z) && entity.worldObj.getHeightValue(x, z) <= y;
    }

    private static int ladderFacing(EntityLivingBase entity) {
        if (!entity.isOnLadder()) return 0;
        int x = MathHelper.floor_double(entity.posX);
        int y = MathHelper.floor_double(entity.boundingBox.minY);
        int z = MathHelper.floor_double(entity.posZ);
        if (!(entity.worldObj.getBlock(x, y, z) instanceof BlockLadder)) return 0;
        return switch (entity.worldObj.getBlockMetadata(x, y, z)) {
            case 2 -> 2; // north
            case 3 -> 0; // south
            case 4 -> 1; // west
            case 5 -> 3; // east
            default -> 0;
        };
    }

    private static String dimensionName(int dimension) {
        return switch (dimension) {
            case 0 -> "minecraft:overworld";
            case -1 -> "minecraft:the_nether";
            case 1 -> "minecraft:the_end";
            default -> Integer.toString(dimension);
        };
    }
}
