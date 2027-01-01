package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin;

import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang.MolangQueryFunctions;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query.EmptyFunction;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query.ItemNameAny;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query.Position;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query.PositionDelta;

/** Bedrock queries mapped to the native 1.7.10 entity and equipment state. */
public class QueryBinding extends ContextBinding {
    public static final QueryBinding INSTANCE = new QueryBinding();

    private QueryBinding() {
        MolangQueryFunctions.registerQuery(this);
        function("debug_output", new EmptyFunction());
        function("is_item_name_any", new ItemNameAny());
        function("position", new Position());
        function("position_delta", new PositionDelta());

        var("anim_time", ctx -> ctx.animationControllerContext().animTime());
        var("life_time", ctx -> ctx.geoInstance().getSeekTime() / 20.0D);
        var("head_x_rotation", ctx -> ctx.data().netHeadYaw);
        var("head_y_rotation", ctx -> ctx.data().headPitch);
        var("time_stamp", ctx -> ctx.level() == null ? 0.0D : ctx.level().getWorldTime());
        var("time_of_day", ctx -> ctx.level() == null ? 0.0D : Math.floorMod(ctx.level().getWorldTime() % 24000L + 6000L, 24000L) / 24000.0D);
        var("actor_count", ctx -> ctx.level() == null ? 0 : ctx.level().loadedEntityList.size());
        var("moon_phase", ctx -> ctx.level() == null ? 0 : ctx.level().getMoonPhase());

        entityVar("ground_speed", ctx -> getGroundSpeed(ctx.entity()));
        entityVar("vertical_speed", ctx -> 20.0D * (ctx.entity().posY - ctx.entity().prevPosY));
        entityVar("yaw_speed", ctx -> 20.0D * (ctx.entity().rotationYaw - ctx.entity().prevRotationYaw));
        entityVar("modified_distance_moved", ctx -> ctx.entity().distanceWalkedModified);
        entityVar("is_in_water", ctx -> ctx.entity().isInWater() ? 1.0D : 0.0D);
        entityVar("is_in_water_or_rain", ctx -> ctx.entity().isWet() ? 1.0D : 0.0D);
        entityVar("is_on_ground", ctx -> ctx.entity().onGround ? 1.0D : 0.0D);
        entityVar("is_riding", ctx -> ctx.entity().ridingEntity != null ? 1.0D : 0.0D);
        entityVar("has_rider", ctx -> ctx.entity().riddenByEntity != null ? 1.0D : 0.0D);
        entityVar("is_sprinting", ctx -> ctx.entity().isSprinting() ? 1.0D : 0.0D);
        entityVar("is_on_fire", ctx -> ctx.entity().isBurning() ? 1.0D : 0.0D);
        entityVar("is_sneaking", ctx -> ctx.entity().onGround && ctx.entity().isSneaking() ? 1.0D : 0.0D);
        entityVar("is_swimming", ctx -> ctx.entity() instanceof EntityMaid maid && maid.isMaidSwimming());
        entityVar("cardinal_facing_2d", ctx -> cardinalFacing(ctx.entity().rotationYaw));
        entityVar("distance_from_camera", ctx -> {
            EntityLivingBase view = ctx.mc().renderViewEntity;
            if (view == null) return 0.0D;
            // PORT: upstream QueryBinding uses the main camera. ActiveRenderInfo unprojects
            // the near-plane center relative to the render origin, including third-person zoom.
            double t = ctx.animationEvent() == null ? 1 : ctx.animationEvent().getPartialTick();
            double x = view.lastTickPosX + (view.posX - view.lastTickPosX) * t + ActiveRenderInfo.objectX;
            double y = view.lastTickPosY + (view.posY - view.lastTickPosY) * t + ActiveRenderInfo.objectY;
            double z = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * t + ActiveRenderInfo.objectZ;
            return Math.sqrt(ctx.entity().getDistanceSq(x, y, z));
        });
        entityVar("eye_target_x_rotation", ctx -> ctx.entity().prevRotationPitch + (ctx.animationEvent() == null ? 0 : ctx.animationEvent().getPartialTick()) * (ctx.entity().rotationPitch - ctx.entity().prevRotationPitch));
        entityVar("eye_target_y_rotation", ctx -> ctx.entity().prevRotationYaw + (ctx.animationEvent() == null ? 0 : ctx.animationEvent().getPartialTick()) * (ctx.entity().rotationYaw - ctx.entity().prevRotationYaw));
        entityVar("walk_distance", ctx -> ctx.entity().distanceWalkedOnStepModified);
        var("is_first_person", ctx -> ctx.mc().gameSettings.thirdPersonView == 0);
        // No spectator game mode exists in vanilla 1.7.10.
        var("is_spectator", ctx -> false);

        livingEntityVar("body_x_rotation", QueryBinding::bodyXRotation);
        livingEntityVar("body_y_rotation", QueryBinding::bodyYRotation);
        livingEntityVar("health", ctx -> ctx.entity().getHealth());
        livingEntityVar("max_health", ctx -> ctx.entity().getMaxHealth());
        livingEntityVar("hurt_time", ctx -> ctx.entity().hurtTime);
        livingEntityVar("is_playing_dead", ctx -> ctx.entity().getHealth() <= 0);
        livingEntityVar("equipment_count", ctx -> armorCount(ctx.entity()));
        livingEntityVar("is_using_item", ctx -> isUsingItem(ctx.entity()));
        livingEntityVar("is_eating", ctx -> {
            ItemStack stack = itemInUse(ctx.entity());
            return stack != null && stack.getItemUseAction() == EnumAction.eat;
        });
        livingEntityVar("is_sleeping", ctx -> isSleeping(ctx.entity()));
        livingEntityVar("item_in_use_duration", ctx -> ticksUsingItem(ctx.entity()) / 20.0D);
        livingEntityVar("item_max_use_duration", ctx -> {
            ItemStack stack = itemInUse(ctx.entity());
            return stack == null ? 0.0D : stack.getMaxItemUseDuration() / 20.0D;
        });
        livingEntityVar("item_remaining_use_duration", ctx -> remainingUseTicks(ctx.entity()) / 20.0D);

        var("has_cape", ctx -> 0.0D);
        var("cape_flap_amount", ctx -> 0.0D);
        mobEntityVar("is_jumping", ctx -> ctx.entity().ridingEntity == null && !ctx.entity().onGround && !ctx.entity().isInWater() ? 1.0D : 0.0D);
        maidEntityVar("player_level", ctx -> ctx.entity().getExperience());
    }

    private static int armorCount(EntityLivingBase entity) {
        int count = 0;
        for (String slot : new String[] { "head", "chest", "legs", "feet" }) {
            if (MolangQueryFunctions.equipment(entity, slot) != null) count++;
        }
        return count;
    }

    private static int cardinalFacing(float yaw) {
        // Modern Direction#get3DDataValue: south=3, west=4, north=2, east=5.
        return switch (MathHelper.floor_double(yaw / 90.0D + 0.5D) & 3) {
            case 0 -> 3;
            case 1 -> 4;
            case 2 -> 2;
            default -> 5;
        };
    }

    // PORT: upstream QueryBinding — 1.7.10 only players expose native item-use state.
    private static boolean isUsingItem(EntityLivingBase entity) {
        return entity instanceof EntityMaid maid ? maid.isUsingItem()
            : entity instanceof EntityPlayer player && player.isUsingItem();
    }

    private static ItemStack itemInUse(EntityLivingBase entity) {
        if (entity instanceof EntityMaid maid) {
            return maid.isUsingItem() ? maid.getItemInHand(maid.getUsedItemHand()) : null;
        }
        return entity instanceof EntityPlayer player ? player.getItemInUse() : null;
    }

    private static boolean isSleeping(EntityLivingBase entity) {
        return entity instanceof EntityMaid maid ? maid.isSleeping()
            : entity instanceof EntityPlayer player && player.isPlayerSleeping();
    }

    private static int ticksUsingItem(EntityLivingBase entity) {
        return entity instanceof EntityMaid maid ? maid.getTicksUsingItem()
            : entity instanceof EntityPlayer player ? player.getItemInUseDuration() : 0;
    }

    private static int remainingUseTicks(EntityLivingBase entity) {
        return entity instanceof EntityMaid maid ? maid.getItemUseRemainingTicks()
            : entity instanceof EntityPlayer player ? player.getItemInUseCount() : 0;
    }

    private static double bodyXRotation(com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext<EntityLivingBase> ctx) {
        float partial = ctx.animationEvent().getPartialTick();
        return ctx.entity().prevRotationPitch + partial * (ctx.entity().rotationPitch - ctx.entity().prevRotationPitch);
    }

    private static double bodyYRotation(com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext<EntityLivingBase> ctx) {
        float partial = ctx.animationEvent().getPartialTick();
        return MathHelper.wrapAngleTo180_float(
            ctx.entity().prevRenderYawOffset + partial * (ctx.entity().renderYawOffset - ctx.entity().prevRenderYawOffset));
    }

    private static double getGroundSpeed(net.minecraft.entity.Entity entity) {
        return Math.hypot(entity.motionX, entity.motionZ) * 20.0D;
    }
}
