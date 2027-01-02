package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionArmor;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalChair;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalHold;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalPassenger;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalSwing;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalUse;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalVehicle;
import com.github.tartaricacid.touhoulittlemaid.compat.immersivemelodies.client.ImmersiveMelodiesCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.ILoopType;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;

/**
 * PORT: upstream {@code client/animation/gecko/AnimationManager}.
 *
 * <p>
 * Owns the priority-ordered state table plus the extra controllers (swing,
 * use, hold, passenger, armor). The 1.20 version dispatches on {@code IMaid}
 * and {@code InteractionHand}; 1.7.10 has neither, so hands are the
 * {@link MaidInventory} slot constants and the entity type is
 * {@link EntityMaid}.
 * </p>
 */
public final class AnimationManager {

    private static final String EMPTY = "empty";

    private static AnimationManager MANAGER;

    @SuppressWarnings("unchecked")
    private final List<AnimationState>[] data = new List[Priority.LOWEST + 1];

    public AnimationManager() {
        for (int i = 0; i <= Priority.LOWEST; i++) {
            this.data[i] = new ArrayList<>(6);
        }
    }

    public static AnimationManager getInstance() {
        if (MANAGER == null) {
            MANAGER = new AnimationManager();
        }
        return MANAGER;
    }

    public void register(AnimationState state) {
        this.data[state.getPriority()].add(state);
    }

    public PlayState predicateMain(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        for (int priority = Priority.HIGHEST; priority <= Priority.LOWEST; priority++) {
            // PORT: upstream checks vehicle conditions once at Priority.HIGH.
            if (priority == Priority.HIGH) {
                PlayState vehicleAnimation = getVehicleAnimation(event);
                if (vehicleAnimation != null) {
                    return vehicleAnimation;
                }
            }
            List<AnimationState> states = this.data[priority];
            for (int i = 0; i < states.size(); i++) {
                AnimationState state = states.get(i);
                if (state.getPredicate()
                    .test(maid, event) && hasAnimation(event, state.getAnimationName())) {
                    return play(event, state.getAnimationName(), state.getLoopType());
                }
            }
        }
        return PlayState.STOP;
    }

    public PlayState predicateSwing(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        if (!maid.isSleeping() && maid.isSwingInProgress) {
            // PORT: native hand-swing statuses start at -1, then advance to 0 on the next living tick.
            if (maid.swingProgressInt <= 0) {
                event.getController()
                    .markNeedsReload();
            }
            boolean offhand = maid.getSwingingHand() == MaidInventory.OFF_HAND;
            ResourceLocation id = event.getAnimatableEntity()
                .getAnimationFileLocation();
            ConditionalSwing conditionalSwing = offhand ? ConditionManager.getSwingOffhand(id)
                : ConditionManager.getSwingMainhand(id);
            if (conditionalSwing != null) {
                String name = conditionalSwing.doTest(maid);
                if (!name.isEmpty()) {
                    return playOrStop(event, name, ILoopType.EDefaultLoopTypes.PLAY_ONCE);
                }
            }
            return playOrStop(event, offhand ? "swing_offhand" : "swing_hand", ILoopType.EDefaultLoopTypes.PLAY_ONCE);
        }
        return PlayState.CONTINUE;
    }

    public PlayState predicateUse(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        if (!maid.isUsingItem() || maid.isSleeping()) {
            return PlayState.STOP;
        }
        if (maid.getTicksUsingItem() == 1) {
            playIfPresent(event, EMPTY, ILoopType.EDefaultLoopTypes.PLAY_ONCE);
        }
        boolean offhand = maid.getUsedItemHand() == MaidInventory.OFF_HAND;
        ResourceLocation id = event.getAnimatableEntity()
            .getAnimationFileLocation();
        ConditionalUse conditionalUse = offhand ? ConditionManager.getUseOffhand(id)
            : ConditionManager.getUseMainhand(id);
        if (conditionalUse != null) {
            String name = conditionalUse.doTest(maid);
            if (!name.isEmpty()) {
                return playOrStop(event, name, ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        return playOrStop(event, offhand ? "use_offhand" : "use_mainhand", ILoopType.EDefaultLoopTypes.LOOP);
    }

    public PlayState predicateMainhandHold(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        if (isHandBusy(maid, MaidInventory.MAIN_HAND)) {
            return PlayState.STOP;
        }
        if (!maid.isSwingInProgress && !maid.isUsingItem()
            && maid.hasFishingHook()
            && hasAnimation(event, "hold_mainhand:fishing")) {
            return play(event, "hold_mainhand:fishing", ILoopType.EDefaultLoopTypes.LOOP);
        }
        ItemStack mainHandItem = maid.getRenderedHandItem(MaidInventory.MAIN_HAND);
        if (!isSameItem(event, mainHandItem, MaidInventory.MAIN_HAND)) {
            event.getAnimatableEntity()
                .getHandItemsForAnimation()[MaidInventory.MAIN_HAND] = mainHandItem;
            playIfPresent(event, EMPTY, ILoopType.EDefaultLoopTypes.PLAY_ONCE);
        }
        ResourceLocation id = event.getAnimatableEntity()
            .getAnimationFileLocation();
        ConditionalHold conditionalHold = ConditionManager.getHoldMainhand(id);
        if (conditionalHold != null) {
            String name = conditionalHold.doTest(maid);
            if (!name.isEmpty()) {
                return playOrStop(event, name, ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        return PlayState.STOP;
    }

    public PlayState predicateOffhandHold(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        if (isHandBusy(maid, MaidInventory.OFF_HAND)) {
            return PlayState.STOP;
        }
        ItemStack offHandItem = maid.getRenderedHandItem(MaidInventory.OFF_HAND);
        if (!isSameItem(event, offHandItem, MaidInventory.OFF_HAND)) {
            event.getAnimatableEntity()
                .getHandItemsForAnimation()[MaidInventory.OFF_HAND] = offHandItem;
            playIfPresent(event, EMPTY, ILoopType.EDefaultLoopTypes.PLAY_ONCE);
        }
        ResourceLocation id = event.getAnimatableEntity()
            .getAnimationFileLocation();
        ConditionalHold conditionalHold = ConditionManager.getHoldOffhand(id);
        if (conditionalHold != null) {
            String name = conditionalHold.doTest(maid);
            if (!name.isEmpty()) {
                return playOrStop(event, name, ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        return PlayState.STOP;
    }

    public PlayState predicateMisc(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid != null && maid.ridingEntity instanceof EntitySit) {
            if (maid.isGameWin()) {
                return playOrStop(event, "game_win", ILoopType.EDefaultLoopTypes.LOOP);
            }
            if (maid.isGameLost()) {
                return playOrStop(event, "game_lost", ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        if (maid != null && maid.isBegging()) {
            return playOrStop(event, "beg", ILoopType.EDefaultLoopTypes.LOOP);
        }
        if (maid != null && maid.isPickingUpSnowball()) {
            return playOrStop(event, "pick_up_snowball", ILoopType.EDefaultLoopTypes.PLAY_ONCE);
        }
        // Re-entering a one-shot pose must restart it even if the last clip had the same name.
        event.getController()
            .markNeedsReload();
        return PlayState.STOP;
    }

    public PlayState predicatePassenger(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        if (maid.riddenByEntity == null || !maid.riddenByEntity.isEntityAlive()) {
            return PlayState.STOP;
        }
        ResourceLocation id = event.getAnimatableEntity()
            .getAnimationFileLocation();
        ConditionalPassenger conditionalPassenger = ConditionManager.getPassenger(id);
        if (conditionalPassenger != null) {
            String name = conditionalPassenger.doTest(maid);
            if (!name.isEmpty()) {
                return playOrStop(event, name, ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        return PlayState.STOP;
    }

    public PlayState predicateArmor(AnimationEvent<MaidAnimatable> event, int slot, String slotName) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return PlayState.STOP;
        }
        ItemStack stack = maid.getMaidInventory()
            .getStackInSlot(slot);
        if (stack == null) {
            return PlayState.STOP;
        }
        ResourceLocation id = event.getAnimatableEntity()
            .getAnimationFileLocation();
        ConditionArmor conditionArmor = ConditionManager.getArmor(id);
        if (conditionArmor != null) {
            String name = conditionArmor.doTest(maid, slot, slotName);
            if (!name.isEmpty()) {
                return playOrStop(event, name, ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        String defaultName = slotName + ":default";
        return playOrStop(event, defaultName, ILoopType.EDefaultLoopTypes.LOOP);
    }

    public PlayState predicateParallel(AnimationEvent<MaidAnimatable> event, String animationName) {
        if (!Minecraft.getMinecraft()
            .isGamePaused() && hasAnimation(event, animationName)) {
            return play(event, animationName, ILoopType.EDefaultLoopTypes.LOOP);
        }
        return PlayState.STOP;
    }

    /**
     * PORT: upstream {@code getVehicleAnimation}. Returning {@code null} lets
     * the priority table continue with its own boat / chair states.
     */
    public PlayState getVehicleAnimation(AnimationEvent<MaidAnimatable> event) {
        EntityMaid maid = event.getAnimatableEntity()
            .getEntity();
        if (maid == null) {
            return null;
        }
        net.minecraft.entity.Entity vehicle = maid.ridingEntity;
        if (vehicle == null || !vehicle.isEntityAlive()) {
            return null;
        }
        ResourceLocation id = event.getAnimatableEntity()
            .getAnimationFileLocation();
        if (vehicle instanceof EntityChair) {
            ConditionalChair conditionalChair = ConditionManager.getChair(id);
            if (conditionalChair != null) {
                String name = conditionalChair.doTest((EntityChair) vehicle);
                if (!name.isEmpty() && hasAnimation(event, name)) {
                    return play(event, name, ILoopType.EDefaultLoopTypes.LOOP);
                }
            }
        }
        ConditionalVehicle vehicleCondition = ConditionManager.getVehicle(id);
        if (vehicleCondition != null) {
            String name = vehicleCondition.doTest(maid);
            if (!name.isEmpty() && hasAnimation(event, name)) {
                return play(event, name, ILoopType.EDefaultLoopTypes.LOOP);
            }
        }
        return null;
    }

    private static boolean isHandBusy(EntityMaid maid, int hand) {
        // Instrument hold clips animate even without a voice and would override the bed pose.
        if (maid.isSleeping() && ImmersiveMelodiesCompat.isInstrument(maid.getItemInHand(hand))) return true;
        return (maid.isSwingInProgress && maid.getSwingingHand() == hand)
            || (maid.isUsingItem() && maid.getUsedItemHand() == hand)
            || maid.isPickingUpSnowball();
    }

    private boolean isSameItem(AnimationEvent<MaidAnimatable> event, ItemStack current, int slot) {
        ItemStack previous = event.getAnimatableEntity()
            .getHandItemsForAnimation()[slot];
        if (previous == current) {
            return true;
        }
        if (previous == null || current == null) {
            return false;
        }
        if (previous.isItemDamaged()) return previous.getItem() == current.getItem();
        return ItemStack.areItemStacksEqual(previous, current);
    }

    private boolean hasAnimation(AnimationEvent<MaidAnimatable> event, String animationName) {
        return event.getAnimatableEntity()
            .getAnimation(animationName) != null;
    }

    private PlayState playOrStop(AnimationEvent<MaidAnimatable> event, String animationName, ILoopType loopType) {
        if (!hasAnimation(event, animationName)) {
            return PlayState.STOP;
        }
        return play(event, animationName, loopType);
    }

    private void playIfPresent(AnimationEvent<MaidAnimatable> event, String animationName, ILoopType loopType) {
        if (hasAnimation(event, animationName)) {
            play(event, animationName, loopType);
        }
    }

    private PlayState play(AnimationEvent<MaidAnimatable> event, String animationName, ILoopType loopType) {
        event.getController()
            .setAnimation(new AnimationBuilder().addAnimation(animationName, loopType));
        return PlayState.CONTINUE;
    }
}
