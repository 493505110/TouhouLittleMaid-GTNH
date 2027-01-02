package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.joml.Quaternionf;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.LambdaFunction;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.SerializableCallable;
import org.mozilla.javascript.Undefined;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.mojang.blaze3d.vertex.PoseStack;

// PORT: upstream CustomJsAnimationManger and the script wrappers. Only animation data enters the script.
public final class LegacyScriptAnimation implements LegacyAnimation {

    private static final String GL_WRAPPER = "com.github.tartaricacid.touhoulittlemaid.client.animation.script.GlWrapper";
    private static final Object POSE = new Object();
    private static final int READ_ONLY = ScriptableObject.READONLY | ScriptableObject.PERMANENT;
    private static final ContextFactory ENGINE = new ContextFactory() {

        @Override
        protected Context makeContext() {
            Context context = super.makeContext();
            context.setInterpretedMode(true);
            context.setMaximumInterpreterStackDepth(128);
            context.setClassShutter(name -> false);
            context.setInstructionObserverThreshold(25_000);
            return context;
        }

        @Override
        protected void observeInstructionCount(Context context, int count) {
            throw new InstructionLimit();
        }
    };

    private final ResourceLocation id;
    private final Scriptable scope;
    private final Scriptable receiver;
    private final Function function;
    private boolean failed;

    private LegacyScriptAnimation(ResourceLocation id, Scriptable scope, Scriptable receiver, Function function) {
        this.id = id;
        this.scope = scope;
        this.receiver = receiver;
        this.function = function;
    }

    public static LegacyScriptAnimation load(ResourceLocation id, String source) {
        try {
            return compile(id, source);
        } catch (InstructionLimit failure) {
            throw new IllegalArgumentException(failure.getMessage(), failure);
        }
    }

    public static LegacyChairAnimation loadChair(ResourceLocation id, String source) {
        return load(id, source)::applyChair;
    }

    private static LegacyScriptAnimation compile(ResourceLocation id, String source) {
        return ENGINE.call(context -> {
            ScriptableObject scope = context.initSafeStandardObjects(null, true);
            ScriptableObject java = object(context, scope);
            ScriptableObject gl = glWrapper(context, scope);
            method(java, "asJSONCompatible", 1, (cx, sc, self, args) -> argument(args, 0));
            method(java, "type", 1, (cx, sc, self, args) -> {
                if (GL_WRAPPER.equals(Context.toString(argument(args, 0)))) {
                    return gl;
                }
                throw Context.reportRuntimeError("Only the legacy animation GlWrapper is available");
            });
            scope.defineProperty("Java", java, READ_ONLY);
            Object exports = context.evaluateString(scope, source, id.toString(), 1, null);
            if (exports instanceof Scriptable receiver
                && ScriptableObject.getProperty(receiver, "animation") instanceof Function function) {
                return new LegacyScriptAnimation(id, scope, receiver, function);
            }
            throw new IllegalArgumentException("Script must return an object with an animation function");
        });
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        apply(maid, model, age, 0.0F, new PoseStack());
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age, float partialTicks, PoseStack transform) {
        applyScript("maid", transform, context -> {
            float bodyYaw = maid.prevRotationYaw
                + partialTicks * MathHelper.wrapAngleTo180_float(maid.rotationYaw - maid.prevRotationYaw);
            float headYaw = maid.prevRotationYawHead
                + partialTicks * MathHelper.wrapAngleTo180_float(maid.rotationYawHead - maid.prevRotationYawHead);
            float pitch = maid.prevRotationPitch + (maid.rotationPitch - maid.prevRotationPitch) * partialTicks;
            return new Object[] { maidData(context, maid, partialTicks), maid.limbSwing, maid.limbSwingAmount, age,
                MathHelper.wrapAngleTo180_float(headYaw - bodyYaw), pitch, 0.0625F, modelMap(context, model, true) };
        });
    }

    private void applyChair(EntityChair chair, AnimatedGeoModel model, float partialTicks, PoseStack transform) {
        applyScript("chair", transform, context -> {
            float pitch = chair.prevRotationPitch + (chair.rotationPitch - chair.prevRotationPitch) * partialTicks;
            return new Object[] { chairData(context, chair), 0.0F, 0.0F, chair.ticksExisted + partialTicks, 0.0F, pitch,
                0.0625F, modelMap(context, model, false) };
        });
    }

    private void applyScript(String entityKind, PoseStack transform,
        java.util.function.Function<Context, Object[]> arguments) {
        if (this.failed) {
            return;
        }
        PoseStack scriptPose = new PoseStack();
        try {
            ENGINE.call(context -> {
                context.putThreadLocal(POSE, scriptPose);
                try {
                    this.function.call(context, this.scope, this.receiver, arguments.apply(context));
                    return null;
                } finally {
                    context.removeThreadLocal(POSE);
                }
            });
            if (!scriptPose.isEmpty()) {
                throw new IllegalStateException("Unbalanced animation matrix stack");
            }
            transform.mulPose(
                scriptPose.last()
                    .pose());
        } catch (RuntimeException | InstructionLimit failure) {
            this.failed = true;
            TouhouLittleMaid.LOGGER.warn("Disabling legacy {} animation {}", entityKind, this.id, failure);
        }
    }

    private ScriptableObject chairData(Context context, EntityChair chair) {
        Entity passenger = chair.riddenByEntity;
        boolean ridden = passenger != null;
        boolean playerRider = passenger instanceof EntityPlayer;
        float passengerYaw = ridden ? passenger.rotationYaw : 0.0F;
        float passengerPitch = ridden ? passenger.rotationPitch : 0.0F;
        float yaw = chair.rotationYaw;
        long seed = Math.abs(
            chair.getUniqueID()
                .getLeastSignificantBits());
        int dimension = chair.dimension;
        long worldTime = chair.worldObj.getWorldTime();
        boolean day = Math.floorMod(worldTime, 24000) < 13000;
        boolean rain = chair.worldObj.isRaining();
        boolean thunder = chair.worldObj.isThundering();

        ScriptableObject world = object(context, this.scope);
        value(world, "getWorldTime", () -> worldTime);
        value(world, "isDay", () -> day);
        value(world, "isNight", () -> !day);
        value(world, "isRaining", () -> rain);
        value(world, "isThundering", () -> thunder);

        ScriptableObject data = object(context, this.scope);
        value(data, "hasPassenger", () -> ridden);
        value(data, "isRidingPlayer", () -> playerRider);
        value(data, "getPassengerYaw", () -> passengerYaw);
        value(data, "getPassengerPitch", () -> passengerPitch);
        value(data, "getYaw", () -> yaw);
        value(data, "getWorld", () -> world);
        value(data, "getSeed", () -> seed);
        value(data, "getDim", () -> dimension);
        return data;
    }

    private ScriptableObject maidData(Context context, EntityMaid maid, float partialTicks) {
        ScriptableObject data = object(context, this.scope);
        value(
            data,
            "getTask",
            () -> maid.getTask()
                .getId());
        equipment(data, maid, MaidInventory.MAIN_HAND, "hasItemMainhand", "getItemMainhand");
        equipment(data, maid, MaidInventory.OFF_HAND, "hasItemOffhand", "getItemOffhand");
        equipment(data, maid, MaidInventory.HEAD, "hasHelmet", "getHelmet");
        equipment(data, maid, MaidInventory.CHEST, "hasChestPlate", "getChestPlate");
        equipment(data, maid, MaidInventory.LEGS, "hasLeggings", "getLeggings");
        equipment(data, maid, MaidInventory.FEET, "hasBoots", "getBoots");
        value(data, "getDim", () -> maid.dimension);
        value(
            data,
            "getSeed",
            () -> maid.getUniqueID()
                .getLeastSignificantBits());
        value(data, "isSitting", maid::isSitting);
        value(data, "isRiding", () -> maid.ridingEntity != null && !maid.isSleeping());
        value(data, "isRidingPlayer", () -> maid.ridingEntity instanceof EntityPlayer);
        value(
            data,
            "isRidingMarisaBroom",
            () -> maid.ridingEntity instanceof EntityBroom || maid.ridingEntity instanceof EntityBroomSeat);
        value(data, "isSleep", maid::isSleeping);
        value(data, "isBegging", maid::isBegging);
        value(data, "inWater", maid::isInWater);
        value(data, "inRain", () -> maid.isWet() && !maid.isInWater());
        value(
            data,
            "getAtBiome",
            () -> maid.worldObj.getBiomeGenForCoords(
                MathHelper.floor_double(maid.posX),
                MathHelper.floor_double(maid.posZ)).biomeName);
        value(data, "isOnGround", () -> maid.onGround);
        value(
            data,
            "getAtBiomeTemp",
            () -> LegacyArmorAnimation.biomeTemperature(maid)
                .name());
        value(data, "getHealth", maid::getHealth);
        value(data, "getMaxHealth", maid::getMaxHealth);
        value(data, "getArmorValue", maid::getTotalArmorValue);
        value(data, "getFavorability", maid::getFavorability);
        value(data, "onHurt", () -> maid.hurtTime > 0);
        value(data, "isSwingingArms", () -> maid.isSwingInProgress);
        value(data, "isSwingLeftHand", () -> maid.getSwingingHand() == MaidInventory.OFF_HAND);
        value(data, "getSwingProgress", () -> maid.getSwingProgress(partialTicks));
        value(
            data,
            "hasBackpack",
            () -> !maid.getMaidBackpackId()
                .isEmpty());
        value(data, "getBackpackLevel", () -> 0);
        for (String name : new String[] { "isHoldTrolley", "isHoldVehicle", "isPortableAudioPlay", "hasSasimono" }) {
            value(data, name, () -> false);
        }
        return data;
    }

    private static void equipment(ScriptableObject data, EntityMaid maid, int slot, String hasMethod,
        String getMethod) {
        value(
            data,
            hasMethod,
            () -> maid.getMaidInventory()
                .getStackInSlot(slot) != null);
        value(data, getMethod, () -> {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack == null) {
                return "";
            }
            String id = Item.itemRegistry.getNameForObject(stack.getItem());
            return id == null ? "" : id;
        });
    }

    private ScriptableObject modelMap(Context context, AnimatedGeoModel model, boolean maid) {
        ScriptableObject map = object(context, this.scope);
        Map<String, ScriptableObject> wrappers = new HashMap<>();
        method(map, "get", 1, (cx, sc, self, args) -> {
            String name = Context.toString(argument(args, 0));
            String geckoName = maid ? switch (name) {
                case "head" -> "Head";
                case "hat" -> "Hat";
                case "body" -> "Body";
                case "armLeft" -> "LeftArm";
                case "armRight" -> "RightArm";
                case "legLeft" -> "LeftLeg";
                case "legRight" -> "RightLeg";
                default -> name;
            } : name;
            AnimatedGeoBone bone = model.bones()
                .get(geckoName);
            return bone == null ? Undefined.instance : wrappers.computeIfAbsent(geckoName, ignored -> bone(cx, bone));
        });
        return map;
    }

    private ScriptableObject bone(Context context, AnimatedGeoBone bone) {
        ScriptableObject data = object(context, this.scope);
        value(data, "isHidden", bone::isHidden);
        method(data, "setHidden", 1, (cx, sc, self, args) -> {
            bone.setHidden(Context.toBoolean(argument(args, 0)));
            return Undefined.instance;
        });
        for (char axis : new char[] { 'X', 'Y', 'Z' }) {
            value(data, "getRotateAngle" + axis, () -> switch (axis) {
                case 'X' -> -bone.getRotationX();
                case 'Y' -> -bone.getRotationY();
                default -> bone.getRotationZ();
            });
            value(data, "getInitRotateAngle" + axis, () -> switch (axis) {
                case 'X' -> -bone.getInitialSnapshot().rotationValueX;
                case 'Y' -> -bone.getInitialSnapshot().rotationValueY;
                default -> bone.getInitialSnapshot().rotationValueZ;
            });
            value(data, "getOffset" + axis, () -> switch (axis) {
                case 'X' -> -bone.getPositionX() / 16.0F;
                case 'Y' -> -bone.getPositionY() / 16.0F;
                default -> bone.getPositionZ() / 16.0F;
            });
            value(data, "getRotationPoint" + axis, () -> switch (axis) {
                case 'X' -> -bone.getPivotX();
                case 'Y' -> -bone.getPivotY();
                default -> bone.getPivotZ();
            });
            method(data, "setRotateAngle" + axis, 1, (cx, sc, self, args) -> {
                float amount = number(args, 0);
                switch (axis) {
                    case 'X' -> bone.setRotationX(-amount);
                    case 'Y' -> bone.setRotationY(-amount);
                    default -> bone.setRotationZ(amount);
                }
                return Undefined.instance;
            });
            method(data, "setOffset" + axis, 1, (cx, sc, self, args) -> {
                float amount = number(args, 0) * 16.0F;
                switch (axis) {
                    case 'X' -> bone.setPositionX(-amount);
                    case 'Y' -> bone.setPositionY(-amount);
                    default -> bone.setPositionZ(amount);
                }
                return Undefined.instance;
            });
        }
        return data;
    }

    private static ScriptableObject glWrapper(Context context, Scriptable scope) {
        ScriptableObject gl = object(context, scope);
        method(gl, "translate", 3, (cx, sc, self, args) -> {
            pose(cx).translate(number(args, 0), number(args, 1), number(args, 2));
            return Undefined.instance;
        });
        method(gl, "scale", 3, (cx, sc, self, args) -> {
            pose(cx).scale(number(args, 0), number(args, 1), number(args, 2));
            return Undefined.instance;
        });
        method(gl, "rotate", 4, (cx, sc, self, args) -> {
            float x = Math.signum(number(args, 1));
            float y = Math.signum(number(args, 2));
            float z = Math.signum(number(args, 3));
            if (x != 0 || y != 0 || z != 0) {
                pose(cx).mulPose(new Quaternionf().rotateAxis((float) Math.toRadians(number(args, 0)), x, y, z));
            }
            return Undefined.instance;
        });
        method(gl, "pushMatrix", 0, (cx, sc, self, args) -> {
            pose(cx).pushPose();
            return Undefined.instance;
        });
        method(gl, "popMatrix", 0, (cx, sc, self, args) -> {
            pose(cx).popPose();
            return Undefined.instance;
        });
        return gl;
    }

    private static PoseStack pose(Context context) {
        if (context.getThreadLocal(POSE) instanceof PoseStack pose) {
            return pose;
        }
        throw Context.reportRuntimeError("Model transforms are available during animation only");
    }

    private static ScriptableObject object(Context context, Scriptable scope) {
        return (ScriptableObject) context.newObject(scope);
    }

    private static void value(ScriptableObject target, String name, Supplier<?> supplier) {
        method(target, name, 0, (cx, scope, receiver, args) -> supplier.get());
    }

    private static void method(ScriptableObject target, String name, int arity, SerializableCallable callable) {
        target.defineProperty(name, new LambdaFunction(target.getParentScope(), name, arity, callable), READ_ONLY);
    }

    private static Object argument(Object[] args, int index) {
        return index < args.length ? args[index] : Undefined.instance;
    }

    private static float number(Object[] args, int index) {
        float value = (float) Context.toNumber(argument(args, index));
        if (!Float.isFinite(value)) {
            throw Context.reportRuntimeError("Animation argument must be a finite number");
        }
        return value;
    }

    private static final class InstructionLimit extends Error {

        private InstructionLimit() {
            super("Animation exceeded its instruction limit");
        }
    }
}
