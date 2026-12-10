package com.github.tartaricacid.touhoulittlemaid.api.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidSnowballFight;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * Public maid task contract.
 *
 * <p>
 * PORT: upstream {@code IMaidTask#createBrainTasks} returns Brain behaviours.
 * 1.7.10 registers {@code EntityAIBase} goals with its task scheduler.
 * </p>
 */
public interface IMaidTask {

    int VERTICAL_SEARCH_RANGE = 4;

    /** Stable id, e.g. {@code touhou_little_maid:idle}. */
    String getId();

    /** Whether this runtime has an implementation of the task, including its required content. */
    default boolean isAvailable() {
        return true;
    }

    /** PORT: upstream isHidden only controls the switcher; it does not invalidate a saved task. */
    default boolean isHidden(EntityMaid maid) {
        return !isAvailable();
    }

    /** PORT: upstream task enablement and the reasons shown on a locked task. */
    default boolean isEnable(EntityMaid maid) {
        return getEnableConditions(maid).stream()
            .allMatch(Condition::met);
    }

    default List<Condition> getEnableConditions(EntityMaid maid) {
        return List.of();
    }

    /** Equipment and supplies shown in the tooltip without preventing task selection. */
    default List<Condition> getConditions(EntityMaid maid) {
        return List.of();
    }

    record Condition(String key, boolean met) {}

    /**
     * PORT: upstream {@code IMaidTask#getIcon()}. The task switcher draws this
     * item next to the task name, so each task mirrors the upstream icon.
     */
    default ItemStack getIcon() {
        return null;
    }

    /**
     * PORT: upstream {@code IMaidTask#getName()} — translation key
     * {@code task.<namespace>.<path>}.
     */
    default String getName() {
        String id = getId();
        int index = id.indexOf(':');
        String key = index < 0 ? "task." + id : "task." + id.substring(0, index) + "." + id.substring(index + 1);
        return StatCollector.translateToLocal(key);
    }

    /**
     * PORT: upstream {@code IMaidTask#getAmbientSound}. 1.7.10 mod sounds are
     * string names, so the task returns a voice event path
     * ({@code "<category>.<event>"}) that {@code EntityMaid} resolves against
     * the maid's selected voice pack. {@code null} keeps the default idle voice.
     */
    default String getAmbientSound(EntityMaid maid) {
        return null;
    }

    /**
     * PORT: upstream {@code IMaidTask#enablePanic}. Returning {@code false}
     * keeps the maid working through damage (used by tasks such as attack
     * upstream); the 1.7.10 brain then stays in the scheduled activity instead
     * of switching to {@code PANIC}.
     */
    default boolean enablePanic(EntityMaid maid) {
        return true;
    }

    /** PORT: upstream enableLookAndRandomWalk — controls supplemental work behaviours. */
    default boolean enableLookAndRandomWalk(EntityMaid maid) {
        return true;
    }

    /** PORT: upstream enableEating — controls scheduled work meals. */
    default boolean enableEating(EntityMaid maid) {
        return true;
    }

    /** PORT: upstream searchRadius — use the active restriction or follow radius. */
    default float searchRadius(EntityMaid maid) {
        return maid.hasHome() ? maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
    }

    /** PORT: upstream searchDimension — bound nearby-entity sensing to this task's search area. */
    default AxisAlignedBB searchDimension(EntityMaid maid) {
        float radius = searchRadius(maid);
        if (maid.hasHome()) {
            ChunkCoordinates home = maid.getHomePosition();
            return AxisAlignedBB
                .getBoundingBox(home.posX, home.posY, home.posZ, home.posX + 1, home.posY + 1, home.posZ + 1)
                .expand(radius, VERTICAL_SEARCH_RANGE, radius);
        }
        return maid.boundingBox.expand(radius, VERTICAL_SEARCH_RANGE, radius);
    }

    /** Whether the task AI can also work while the maid is a passenger. */
    default boolean canWorkWhileRiding() {
        return false;
    }

    /** Whether this work task may keep a maid seated at the given joy block. */
    default boolean canSitInJoy(EntityMaid maid, String joyType) {
        return false;
    }

    /** PORT: upstream workPointTask — release the work mount when the shift ends. */
    default boolean workPointTask(EntityMaid maid) {
        return false;
    }

    /**
     * Task instance for this maid. Called again whenever the task changes or
     * the entity is loaded from NBT, so implementations must create a fresh AI.
     */
    EntityAIBase createTask(EntityMaid maid);

    /** Goals for the work activity, listed in scheduler registration order. */
    default List<WorkGoal> createWorkGoals(EntityMaid maid) {
        EntityAIBase goal = createTask(maid);
        if (goal == null) {
            return List.of();
        }
        int priority = goal instanceof EntityAIMaidAttack ? 3 : goal instanceof EntityAIMaidSnowballFight ? 6 : 5;
        return List.of(new WorkGoal(priority, goal));
    }

    record WorkGoal(int priority, EntityAIBase goal) {}
}
