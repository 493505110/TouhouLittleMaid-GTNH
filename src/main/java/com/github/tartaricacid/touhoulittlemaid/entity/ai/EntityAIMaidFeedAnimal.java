package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;

// PORT: upstream MaidFeedAnimalTask / TaskFeedAnimal — verify path reachability before choosing a breeding target.
public class EntityAIMaidFeedAnimal extends EntityAIBase {

    private static final double FEED_REACH_SQ = 4.0D;
    private static final double CULL_DISTANCE_SQ = 8.0D * 8.0D;
    private static final double FEED_DISTANCE_SQ = 24.0D * 24.0D;
    private static final String ANIMAL_LIMIT_BUBBLE = "chat_bubble.touhou_little_maid.inner.feed_animal.max_number";

    private final EntityMaid maid;
    private final boolean culling;
    private EntityAnimal target;
    private PathEntity initialPath;
    private int scanCooldown;
    private int targetTicks;
    private long nextAttackTick;

    public EntityAIMaidFeedAnimal(EntityMaid maid) {
        this(maid, false);
    }

    public static EntityAIMaidFeedAnimal populationControl(EntityMaid maid) {
        return new EntityAIMaidFeedAnimal(maid, true);
    }

    private EntityAIMaidFeedAnimal(EntityMaid maid, boolean culling) {
        this.maid = maid;
        this.culling = culling;
        setMutexBits(3);
    }

    private int foodSlot(EntityAnimal animal) {
        MaidInventory inventory = maid.getMaidInventory();
        Predicate<ItemStack> isFood = animal::isBreedingItem;
        int backpackSlot = inventory.findBackpackItem(isFood);
        return backpackSlot >= 0 ? backpackSlot : inventory.findHand(isFood);
    }

    private boolean visibleAnimal(EntityAnimal animal) {
        return !(animal instanceof EntityMaid) && animal.isEntityAlive()
            && maid.isWithinHome(animal)
            && maid.getEntitySenses()
                .canSee(animal);
    }

    private int requestFoodSlot(EntityAnimal animal) {
        return maid.getMaidInventory()
            .findItemOrRequest(animal::isBreedingItem, false);
    }

    private boolean readyToBreed(EntityAnimal animal) {
        return animal.getGrowingAge() == 0 && !animal.isInLove();
    }

    private boolean eligible(EntityAnimal animal) {
        return readyToBreed(animal) && foodSlot(animal) >= 0;
    }

    @Override
    public boolean shouldExecute() {
        if (!maid.isTamed() || (culling ? !TaskAttack.hasAssaultWeapon(maid) : --scanCooldown > 0)) {
            return false;
        }
        if (!culling) {
            scanCooldown = 12 + maid.getRNG()
                .nextInt(12);
        }
        List<EntityAnimal> animals = maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())
            .stream()
            .filter(EntityAnimal.class::isInstance)
            .map(EntityAnimal.class::cast)
            .filter(this::visibleAnimal)
            .toList();
        int limit = GeneralConfig.feedAnimalMaxNumber;
        if (!culling && animals.size() >= limit) {
            maid.showChatBubble(ANIMAL_LIMIT_BUBBLE, 15 * 20);
            return false;
        }
        if (culling && animals.size() < limit - 2) {
            return false;
        }
        double distance = culling ? CULL_DISTANCE_SQ : FEED_DISTANCE_SQ;
        double reachSq = reachSquared();
        for (EntityAnimal animal : animals) {
            double nextDistance = maid.getDistanceSqToEntity(animal);
            if (nextDistance > distance
                || !(culling ? eligible(animal) : readyToBreed(animal) && requestFoodSlot(animal) >= 0)) {
                continue;
            }
            PathEntity path = nextDistance <= reachSq ? null
                : maid.getNavigator()
                    .getPathToEntityLiving(animal);
            if (nextDistance <= reachSq || pathEndsWithinReach(path, animal, reachSq)) {
                target = animal;
                initialPath = path;
                distance = nextDistance;
            }
        }
        targetTicks = 0;
        return target != null;
    }

    private double reachSquared() {
        return culling ? maid.getMeleeAttackReachSquared() : FEED_REACH_SQ;
    }

    private boolean pathEndsWithinReach(PathEntity path, EntityAnimal animal, double reachSq) {
        if (path == null || path.getCurrentPathLength() == 0 || path.getFinalPathPoint() == null) {
            return false;
        }
        Vec3 endPosition = path.getVectorFromIndex(maid, path.getCurrentPathLength() - 1);
        return animal.getDistanceSq(endPosition.xCoord, endPosition.yCoord, endPosition.zCoord) <= reachSq;
    }

    @Override
    public void startExecuting() {
        if (culling) {
            maid.setAttackTarget(target);
        }
        if (initialPath != null) {
            maid.getNavigator()
                .setPath(initialPath, EntityMaid.TASK_SPEED);
        }
    }

    @Override
    public boolean continueExecuting() {
        if (target == null || !target.isEntityAlive() || ++targetTicks >= 300) {
            return false;
        }
        double distanceSq = maid.getDistanceSqToEntity(target);
        return culling ? distanceSq <= CULL_DISTANCE_SQ && TaskAttack.hasAssaultWeapon(maid)
            : distanceSq <= FEED_DISTANCE_SQ && visibleAnimal(target) && readyToBreed(target);
    }

    @Override
    public void updateTask() {
        // PORT: MaidFeedAnimalTask rechecks the animal before its one arrival action.
        if (!culling && (target == null || !visibleAnimal(target) || !readyToBreed(target))) {
            resetTask();
            return;
        }
        maid.getLookHelper()
            .setLookPositionWithEntity(target, 10.0F, maid.getVerticalFaceSpeed());
        PathNavigate navigator = maid.getNavigator();
        double reachSq = reachSquared();
        if (maid.getDistanceSqToEntity(target) > reachSq) {
            if (navigator.noPath() || !pathEndsWithinReach(navigator.getPath(), target, reachSq)) {
                PathEntity path = navigator.getPathToEntityLiving(target);
                if (!pathEndsWithinReach(path, target, reachSq) || !navigator.setPath(path, EntityMaid.TASK_SPEED)) {
                    resetTask();
                }
            }
            return;
        }
        navigator.clearPathEntity();
        if (!maid.getEntitySenses()
            .canSee(target)) {
            return;
        }
        if (culling) {
            long tick = maid.worldObj.getTotalWorldTime();
            if (tick >= nextAttackTick) {
                nextAttackTick = tick + maid.getMeleeAttackCooldownTicks();
                maid.attackEntityAsMob(target);
            }
        } else {
            int slot = requestFoodSlot(target);
            if (slot < 0) {
                // PORT: MaidFeedAnimalTask releases feedEntity even when arrival supply failed.
                resetTask();
                return;
            }
            maid.getMaidInventory()
                .decrStackSize(slot, 1);
            target.func_146082_f(null);
            if (target.isInLove()) {
                MaidAchievements.MAID_FEED_ANIMAL.award(maid.getOwner());
            }
            maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
        }
    }

    @Override
    public void resetTask() {
        if (culling && target != null && maid.getAttackTarget() == target) {
            maid.setAttackTarget(null);
        }
        target = null;
        initialPath = null;
        targetTicks = 0;
        maid.getNavigator()
            .clearPathEntity();
    }
}
