package com.github.tartaricacid.touhoulittlemaid.client.animation;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.joml.Vector2f;

import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.AnimationManager;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.AnimationRegister;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.PlayerMaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * PORT: upstream {@code GeckoMaidEntity} / {@code AnimationManager}.
 *
 * <p>
 * The 1.20 wrapper owns a separate animatable for each maid; on 1.7.10 the
 * same split is kept here so {@link EntityMaid} does not depend on client
 * animation classes at runtime.
 * </p>
 */
public class MaidAnimatable extends AnimatableEntity<EntityMaid> {

    /** Last item seen in each hand, used by the hold-animation reset. */
    private final ItemStack[] handItems = new ItemStack[2];
    /** Animation rotation of the head bone, before the look rotation. */
    private final Vector2f headRot = new Vector2f();
    private ResourceLocation lastAnimation;
    private boolean appearanceChanged;
    private PoseStack legacyTransform;
    private long resourceRevision = -1L;

    public MaidAnimatable(EntityMaid maid) {
        super(maid, 20);
        AnimationRegister.registerAnimationState();
        AnimationManager manager = AnimationManager.getInstance();

        // PORT: upstream GeckoMaidEntity#registerControllers.
        for (int i = 0; i < 8; i++) {
            final String animationName = "pre_parallel" + i;
            addAnimationController(
                new AnimationController<>(
                    this,
                    "pre_parallel_" + i + "_controller",
                    0,
                    e -> manager.predicateParallel(e, animationName)));
        }
        addAnimationController(new AnimationController<>(this, "main", 2, manager::predicateMain));
        addAnimationController(new AnimationController<>(this, "hold_offhand", 0, manager::predicateOffhandHold));
        addAnimationController(new AnimationController<>(this, "hold_mainhand", 0, manager::predicateMainhandHold));
        addAnimationController(new AnimationController<>(this, "swing", 2, manager::predicateSwing));
        addAnimationController(new AnimationController<>(this, "use", 2, manager::predicateUse));
        addAnimationController(new AnimationController<>(this, "misc", 2, manager::predicateMisc));
        addAnimationController(new AnimationController<>(this, "passenger", 2, manager::predicatePassenger));
        for (int i = 0; i < 8; i++) {
            final String animationName = "parallel" + i;
            if (i == 3) {
                // PORT: winefox uses parallel3 to show the mask; hide it while
                // a head-slot item is equipped.
                addAnimationController(
                    new AnimationController<>(
                        this,
                        "parallel_" + i + "_controller",
                        0,
                        e -> predicateParallelWithHeadCheck(e, animationName)));
            } else {
                addAnimationController(
                    new AnimationController<>(
                        this,
                        "parallel_" + i + "_controller",
                        0,
                        e -> manager.predicateParallel(e, animationName)));
            }
        }
        addAnimationController(
            new AnimationController<>(
                this,
                "head_controller",
                0,
                e -> manager.predicateArmor(e, MaidInventory.HEAD, "head")));
        addAnimationController(
            new AnimationController<>(
                this,
                "chest_controller",
                0,
                e -> manager.predicateArmor(e, MaidInventory.CHEST, "chest")));
        addAnimationController(
            new AnimationController<>(
                this,
                "legs_controller",
                0,
                e -> manager.predicateArmor(e, MaidInventory.LEGS, "legs")));
        addAnimationController(
            new AnimationController<>(
                this,
                "feet_controller",
                0,
                e -> manager.predicateArmor(e, MaidInventory.FEET, "feet")));
    }

    private PlayState predicateParallelWithHeadCheck(AnimationEvent<MaidAnimatable> event, String animationName) {
        if (entity.getMaidInventory()
            .getStackInSlot(MaidInventory.HEAD) != null) {
            return PlayState.STOP;
        }
        return AnimationManager.getInstance()
            .predicateParallel(event, animationName);
    }

    @Override
    public boolean updateModel() {
        AnimatedGeoModel previous = getCurrentModel();
        if (!super.updateModel()) {
            return false;
        }
        ResourceLocation animation = getAnimationFileLocation();
        long revision = MaidModelPacks.revision();
        boolean animationChanged = revision != this.resourceRevision || !animation.equals(this.lastAnimation);
        this.appearanceChanged = previous != getCurrentModel() || animationChanged;
        if (animationChanged) {
            // Blue shares the base geometry, so Gecko does not rebuild its
            // bone queues automatically when only the animation file changes.
            if (previous == getCurrentModel()) {
                getAnimationProcessor().registerModelRenderer(getCurrentModel().bones());
                getPhysicsManager().reset();
            }
            this.headRot.zero();
            this.lastAnimation = animation;
            this.resourceRevision = revision;
            this.legacyTransform = null;
            getAnimationProcessor().reloadAnimations = true;
        }
        return true;
    }

    @Override
    protected boolean forceUpdate(AnimationEvent<?> animationEvent) {
        return this.appearanceChanged;
    }

    @Override
    public ResourceLocation getModelLocation() {
        MaidModelEntry entry = getRenderEntry();
        return entry == null ? null : entry.model();
    }

    @Override
    public ResourceLocation getTextureLocation() {
        MaidModelEntry entry = getRenderEntry();
        return entry == null ? null : entry.texture();
    }

    @Override
    public ResourceLocation getAnimationFileLocation() {
        MaidModelEntry entry = getRenderEntry();
        return entry == null ? null : entry.animation();
    }

    public MaidModelEntry getRenderEntry() {
        MaidModelEntry player = PlayerMaidModels.get(this.entity);
        if (player != null) {
            return player;
        }
        MaidModelEntry egg = MaidModelPacks.findEasterEgg(this.entity.getCustomNameTag());
        return egg == null ? MaidModelPacks.get(this.entity.getSkinId()) : egg;
    }

    public ItemStack[] getHandItemsForAnimation() {
        return this.handItems;
    }

    /**
     * PORT: upstream {@code GeckoMaidEntity#updateHead}. The animation owns the
     * head bone; the look rotation is added on top. Only remember the
     * animation rotation when the processor actually ticked, otherwise the
     * look offset would accumulate into the next frame.
     */
    public void updateHead(EntityModelData data, boolean updated) {
        AnimatedGeoModel model = getCurrentModel();
        if (model == null) {
            return;
        }
        AnimatedGeoBone head = model.head();
        if (head == null) {
            return;
        }
        if (updated) {
            this.headRot.set(head.getRotationX(), head.getRotationY());
        }
        // PORT: upstream GeckoMaidEntity#updateHead. The model data already
        // carries the negated head rotation, so both terms are added as-is;
        // the GL bone transform and the 1.20 PoseStack share a handedness.
        head.setRotationX(this.headRot.x + (float) Math.toRadians(data.headPitch));
        head.setRotationY(this.headRot.y + (float) Math.toRadians(data.netHeadYaw));
    }

    public PoseStack updateLegacyAnimations(MaidModelEntry entry, float partialTicks, boolean updated) {
        if (entry.legacyAnimations()
            .isEmpty()) {
            this.legacyTransform = null;
        } else if (updated) {
            this.legacyTransform = new PoseStack();
            for (LegacyAnimation animation : entry.legacyAnimations()) {
                animation.apply(
                    this.entity,
                    getCurrentModel(),
                    this.entity.ticksExisted + partialTicks,
                    partialTicks,
                    this.legacyTransform);
            }
        }
        return this.legacyTransform;
    }
}
