package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import static com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyEntityAnimation.rotate;
import static com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyEntityAnimation.setHidden;
import static com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyEntityAnimation.setVisiblePair;

import java.util.List;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;

// PORT: upstream client/animation/inner/SpecialAnimation and maid appearance actions.
public enum LegacyMaidAnimation implements LegacyAnimation {

    HECATIA_DIMENSION,
    WAKASAGIHIME_SIT,
    BLINK,
    REVERSE_BLINK,
    BEG,
    HURT,
    EARS,
    BEGGING_EARS,
    HAIR,
    PONYTAIL,
    TAIL,
    WINGS,
    SKIRT_HIDDEN,
    SKIRT_ROTATION,
    SKIRT_SWING,
    SLEEP,
    ARMOR,
    ARMOR_REVERSE,
    HEALTH_LESS,
    HEALTH_MORE,
    HEALTH_ROTATION,
    BACKPACK,
    BACKPACK_LEVEL,
    SASIMONO;

    private static final String[] CHEST_BONES = { "chestPlate", "chestPlateLeft", "chestPlateMiddle",
        "chestPlateRight" };
    private static final String[] LEGGING_BONES = { "leggings", "leggingsLeft", "leggingsMiddle", "leggingsRight" };
    private static final String[] BOOT_BONES = { "bootsLeft", "bootsRight" };
    public static final List<LegacyAnimation> DEFAULT_ACTIONS = List.of(
        LegacyMaidPose.HEAD,
        BLINK,
        BEG,
        LegacyMaidPose.HEAD_MUSIC,
        LegacyMaidPose.LEGS,
        LegacyMaidPose.ARMS,
        LegacyMaidPose.ARM_SWING,
        LegacyMaidPose.ARM_VERTICAL,
        LegacyMaidPose.SIT,
        ARMOR,
        ARMOR_REVERSE,
        WINGS,
        TAIL,
        SKIRT_ROTATION,
        LegacyEntityAnimation.BOB);

    public static LegacyMaidAnimation fromResource(ResourceLocation id) {
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/special/hecatia_dimension.js" -> HECATIA_DIMENSION;
            case "animation/special/wakasagihime_sit.js" -> WAKASAGIHIME_SIT;
            case "animation/maid/default/head/blink.js" -> BLINK;
            case "animation/maid/default/head/reverse_blink.js" -> REVERSE_BLINK;
            case "animation/maid/default/head/beg.js" -> BEG;
            case "animation/maid/default/head/hurt.js" -> HURT;
            case "animation/maid/default/head/ear_shake.js" -> EARS;
            case "animation/maid/default/head/ear_beg_shake.js" -> BEGGING_EARS;
            case "animation/maid/default/head/hair_swing.js" -> HAIR;
            case "animation/maid/default/head/hair_ponytail_swing.js" -> PONYTAIL;
            case "animation/maid/default/tail/default.js" -> TAIL;
            case "animation/maid/default/wing/default.js" -> WINGS;
            case "animation/maid/default/sit/skirt_hidden.js" -> SKIRT_HIDDEN;
            case "animation/maid/default/sit/skirt_rotation.js" -> SKIRT_ROTATION;
            case "animation/maid/default/sit/skirt_rotation_swing.js" -> SKIRT_SWING;
            case "animation/maid/default/sleep/default.js" -> SLEEP;
            case "animation/maid/default/armor/default.js" -> ARMOR;
            case "animation/maid/default/armor/reverse.js" -> ARMOR_REVERSE;
            case "animation/maid/default/health/less_show.js" -> HEALTH_LESS;
            case "animation/maid/default/health/more_show.js" -> HEALTH_MORE;
            case "animation/maid/default/health/rotation.js" -> HEALTH_ROTATION;
            case "animation/maid/default/status/backpack.js" -> BACKPACK;
            case "animation/maid/default/status/backpack_level.js" -> BACKPACK_LEVEL;
            case "animation/maid/default/status/sasimono.js" -> SASIMONO;
            default -> null;
        };
    }

    // PORT: upstream MaidTaskAnimation. Task IDs are resource names, while bone names use camel case.
    public static LegacyAnimation taskAction(ResourceLocation id) {
        String prefix = "animation/maid/default/task/";
        String path = id.getResourcePath();
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain()) || !path.startsWith(prefix)
            || !path.endsWith(".js")) {
            return null;
        }
        String name = path.substring(prefix.length(), path.length() - 3);
        String bonePrefix = switch (name) {
            case "danmaku_attack" -> "danmakuAttack";
            case "feed_animal" -> "feedAnimal";
            case "sugar_cane" -> "sugarCane";
            case "ranged_attack" -> "rangedAttack";
            case "attack", "farm", "idle", "milk", "shears", "cocoa", "extinguishing", "feed", "grass", "melon", "snow", "torch" -> name;
            default -> null;
        };
        if (bonePrefix == null) {
            return null;
        }
        String task = "feed".equals(name) ? "feed_owner" : name;
        String show = bonePrefix + "Show";
        String hidden = bonePrefix + "Hidden";
        return (maid, model, age) -> {
            String taskId = maid.getTaskId();
            int pathStart = taskId.indexOf(':') + 1;
            boolean selected = taskId.length() - pathStart == task.length() && taskId.startsWith(task, pathStart);
            setHidden(model, show, !selected);
            setHidden(model, hidden, selected);
        };
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        switch (this) {
            case HECATIA_DIMENSION -> applyHecatia(maid, model);
            case WAKASAGIHIME_SIT -> {
                if (maid.isSitting()) {
                    poseArm(model.leftArm(), 0.274F);
                    poseArm(model.rightArm(), -0.274F);
                }
            }
            case BLINK -> {
                float cycle = animationPhase(maid, age, 60);
                boolean hide = !maid.isSleeping() && cycle <= 55.0F;
                setHidden(model, "blink", hide);
                setHidden(model, "blink2", hide);
            }
            case REVERSE_BLINK -> {
                boolean blink = animationPhase(maid, age, 60) > 55.0F;
                setHidden(model, "_bink", blink);
                setHidden(model, "_blink", blink);
            }
            case BEG -> {
                boolean begging = maid.isBegging();
                AnimatedGeoBone head = model.head();
                if (head != null && begging) {
                    head.setRotationZ(0.139F);
                }
                rotateFromRest(model, "ahoge", 'x', begging ? (float) Math.cos(age) * 0.05F : 0.0F);
                rotateFromRest(model, "ahoge", 'z', begging ? (float) Math.sin(age) * 0.05F : 0.0F);
                setHidden(model, "begShow", !begging);
            }
            case HURT -> setHidden(model, "hurtBlink", maid.hurtTime <= 0);
            case EARS, BEGGING_EARS -> {
                boolean begging = this == BEGGING_EARS;
                float cycle = animationPhase(maid, age, 40);
                float roll = cycle < Math.PI * 4 && (!begging || maid.isBegging())
                    ? (float) Math.abs(Math.sin(cycle * 0.25D)) * 0.4F
                    : 0.0F;
                rotateFromRest(model, begging ? "earLeftBegShake" : "earLeftShake", 'z', roll);
                rotateFromRest(model, begging ? "earRightBegShake" : "earRightShake", 'z', -roll);
            }
            case HAIR -> {
                float roll = (float) Math.sin(age * 0.05D) * 0.04F;
                rotateFromRest(model, "hairLeftSwing", 'z', roll);
                rotateFromRest(model, "hairRightSwing", 'z', -roll);
            }
            case PONYTAIL -> rotateFromRest(model, "hairPonytailSwing", 'z', (float) Math.sin(age * 0.05D) * 0.06F);
            case TAIL -> {
                rotateFromRest(model, "tail", 'x', (float) Math.sin(age * 0.2D) * 0.05F);
                rotateFromRest(model, "tail", 'z', (float) Math.cos(age * 0.2D) * 0.1F);
                setHidden(model, "tail", maid.isSleeping());
            }
            case WINGS -> {
                float yaw = (float) Math.cos(age * 0.3D) * 0.2F;
                rotateFromRest(model, "wingLeft", 'y', -yaw);
                rotateFromRest(model, "wingRight", 'y', yaw);
                setHidden(model, "wingLeft", maid.isSleeping());
                setHidden(model, "wingRight", maid.isSleeping());
            }
            case SKIRT_HIDDEN -> {
                boolean sitting = maid.isSitting() || maid.ridingEntity != null && !maid.isSleeping();
                setHidden(model, "sittingHiddenSkirt", sitting);
                setHidden(model, "_sittingHiddenSkirt", !sitting);
            }
            case SKIRT_ROTATION -> poseSkirt(
                model,
                "sittingRotationSkirt",
                maid.isSitting() || maid.ridingEntity != null && !maid.isSleeping());
            case SKIRT_SWING -> {
                boolean sitting = maid.isSitting() || maid.ridingEntity != null && !maid.isSleeping();
                poseSkirt(model, "sittingRotationSwingSkirt", sitting);
                rotateFromRest(
                    model,
                    "sittingRotationSwingSkirt",
                    'z',
                    sitting ? 0.0F : (float) Math.sin(age * 0.05D) * 0.03F);
            }
            case SLEEP -> {
                setHidden(model, "sleepHide", maid.isSleeping());
                setHidden(model, "sleepShow", !maid.isSleeping());
            }
            case ARMOR, ARMOR_REVERSE -> applyArmor(maid, model, this == ARMOR_REVERSE);
            case HEALTH_LESS, HEALTH_MORE -> {
                float ratio = maid.getHealth() / maid.getMaxHealth();
                boolean more = this == HEALTH_MORE;
                String prefix = more ? "healthMore" : "healthLess";
                setHidden(model, prefix + "QuarterShow", (ratio > 0.25F) != more);
                setHidden(model, prefix + "HalfShow", (ratio > 0.5F) != more);
                setHidden(model, prefix + "ThreeQuartersShow", (ratio > 0.75F) != more);
            }
            case HEALTH_ROTATION -> {
                float ratio = maid.getHealth() / maid.getMaxHealth();
                rotate(model, "healthRotationX90", 'x', (float) (Math.PI / 4.0D - Math.PI / 2.0D * ratio));
            }
            case BACKPACK -> setVisiblePair(
                model,
                "backpack",
                !maid.getMaidBackpackId()
                    .isEmpty());
            // The upstream backpack-level action is empty, and sasimono is always absent.
            case BACKPACK_LEVEL -> {}
            case SASIMONO -> setVisiblePair(model, "sasimono", false);
        }
    }

    private static float animationPhase(EntityMaid maid, float age, int period) {
        return (age + Math.abs(
            maid.getUniqueID()
                .getLeastSignificantBits() % 10L))
            % period;
    }

    private static void poseSkirt(AnimatedGeoModel model, String name, boolean sitting) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone != null) {
            bone.setRotationX(sitting ? 0.567F : bone.getInitialSnapshot().rotationValueX);
        }
    }

    private static void applyArmor(EntityMaid maid, AnimatedGeoModel model, boolean reverse) {
        setHidden(model, reverse ? "_helmet" : "helmet", equipmentHidden(maid, MaidInventory.HEAD, reverse));
        hideArmorBones(maid, model, reverse, MaidInventory.CHEST, CHEST_BONES);
        hideArmorBones(maid, model, reverse, MaidInventory.LEGS, LEGGING_BONES);
        hideArmorBones(maid, model, reverse, MaidInventory.FEET, BOOT_BONES);
    }

    private static void hideArmorBones(EntityMaid maid, AnimatedGeoModel model, boolean reverse, int slot,
        String[] names) {
        boolean hidden = equipmentHidden(maid, slot, reverse);
        for (String name : names) {
            setHidden(model, reverse ? "_" + name : name, hidden);
        }
    }

    private static boolean equipmentHidden(EntityMaid maid, int slot, boolean reverse) {
        return (maid.getMaidInventory()
            .getStackInSlot(slot) == null) != reverse;
    }

    private static void rotateFromRest(AnimatedGeoModel model, String name, char axis, float angle) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone == null) {
            return;
        }
        switch (axis) {
            case 'x' -> bone.setRotationX(bone.getInitialSnapshot().rotationValueX - angle);
            case 'y' -> bone.setRotationY(bone.getInitialSnapshot().rotationValueY - angle);
            case 'z' -> bone.setRotationZ(bone.getInitialSnapshot().rotationValueZ + angle);
        }
    }

    private static void applyHecatia(EntityMaid maid, AnimatedGeoModel model) {
        boolean helmet = maid.getMaidInventory()
            .getStackInSlot(MaidInventory.HEAD) != null;
        boolean earth = maid.dimension == 0;
        boolean moon = maid.dimension == 1;
        boolean other = !earth && !moon;
        hecatiaSet(model, "earth", "Earth", earth, other, moon, helmet);
        hecatiaSet(model, "moon", "Moon", moon, earth, other, helmet);
        hecatiaSet(model, "other", "Other", other, moon, earth, helmet);
    }

    private static void hecatiaSet(AnimatedGeoModel model, String lower, String upper, boolean active, boolean left,
        boolean right, boolean helmet) {
        setHidden(model, lower + "Hair", !active);
        setHidden(model, "logo" + upper, !active);
        setHidden(model, lower + "Top", !active || helmet);
        setHidden(model, lower + "SideLeft", !left);
        setHidden(model, lower + "SideRight", !right);
    }

    private static void poseArm(AnimatedGeoBone arm, float roll) {
        if (arm != null) {
            arm.setRotationX(0.798F);
            arm.setRotationZ(roll);
        }
    }

}
