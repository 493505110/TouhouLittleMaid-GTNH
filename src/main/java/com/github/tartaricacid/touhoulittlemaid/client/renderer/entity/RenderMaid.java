package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySkullRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants.NBT;

import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.chatbubble.IMaidChatBubble;
import com.github.tartaricacid.touhoulittlemaid.api.event.client.RenderMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidMeshVertices;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.BoneMatrixStack;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.MaidHurtOverlay;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBanner;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.HeldModelItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.compat.immersivemelodies.client.ImmersiveMelodiesCompat;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.chatbubble.ChatBubbleRegister;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoMesh;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * 1.7.10 renderer for the vendored Geckolib 4 runtime. The 1.20 renderer
 * uses PoseStack/VertexConsumer; here the animated bone tree is drawn with
 * GL11 and the Tessellator.
 */
public class RenderMaid extends RendererLivingEntity {

    private static final MaidLeashRenderer LEASH_RENDERER = new MaidLeashRenderer();

    private final FloatBuffer legacyMatrix = BufferUtils.createFloatBuffer(16);
    private final List<IMaidRenderLayer> extensionLayers = new ArrayList<>();
    private final RenderBlocks headBlocks = new RenderBlocks();

    public RenderMaid() {
        super(new ModelBase() {}, 0.35F);
    }

    public void addLayer(IMaidRenderLayer layer) {
        if (layer == null) {
            throw new IllegalArgumentException("Maid render layer cannot be null");
        }
        this.extensionLayers.add(layer);
    }

    @Override
    protected ResourceLocation getEntityTexture(net.minecraft.entity.Entity entity) {
        MaidModelEntry entry = entity instanceof EntityMaid ? MaidModelPacks.get(((EntityMaid) entity).getSkinId())
            : MaidModelPacks.defaultEntry();
        return entry == null ? null : entry.texture();
    }

    @Override
    public void doRender(EntityLivingBase entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityMaid)) {
            return;
        }
        EntityMaid maid = (EntityMaid) entity;
        if (MinecraftForge.EVENT_BUS.post(new RenderMaidEvent(maid))) {
            return;
        }
        if (renderAppearance(maid, x, y, z, partialTicks, true) && (x != 0.0D || y != 0.0D || z != 0.0D)) {
            if (maid.hasCustomNameTag()) {
                passSpecialRender(maid, x, y, z);
            }
            renderChatBubble(maid, x, y, z);
        }
        LEASH_RENDERER.render(maid, x, y, z, yaw, partialTicks);
    }

    boolean renderAppearance(EntityMaid maid, double x, double y, double z, float partialTicks, boolean maidLayers) {
        MaidAnimatable animatable = maid.getAnimatable();
        if (animatable.getRenderEntry() == null) {
            return false;
        }
        EntityPlayer carrier = maid.ridingEntity instanceof EntityPlayer player ? player : null;

        EntityModelData data = new EntityModelData();
        boolean sleeping = maid.isSleeping();
        data.isSitting = !sleeping
            && (maid.isSitting() || maid.ridingEntity != null && maid.ridingEntity.shouldRiderSit());
        data.isChild = maid.isChild();
        // PORT: 1.7.10's renderYawOffset drifts toward the movement direction
        // and is not synced, which made a standing maid turn its whole body to
        // the player. Upstream keys the body on yBodyRot and the head on
        // yHeadRot, so use rotationYaw as the body and let only the Head bone
        // follow rotationYawHead.
        float bodyYaw = interpolateRotation(maid.prevRotationYaw, maid.rotationYaw, partialTicks);
        if (carrier != null) {
            bodyYaw = interpolateRotation(carrier.prevRenderYawOffset, carrier.renderYawOffset, partialTicks);
        }
        float headYaw = interpolateRotation(maid.prevRotationYawHead, maid.rotationYawHead, partialTicks);
        float netHeadYaw = headYaw - bodyYaw;
        // PORT: upstream GeoReplacedEntityRenderer#render. The model data
        // carries the negated, clamped, wrapped head rotation; the bone
        // transform in this 1.7.10 renderer uses the same handedness as the
        // 1.20 PoseStack path, so updateHead adds it back unchanged.
        data.netHeadYaw = sleeping ? 0.0F : -clamp(wrapDegrees(netHeadYaw), -85.0F, 85.0F);
        data.headPitch = sleeping ? 0.0F
            : -interpolateRotation(maid.prevRotationPitch, maid.rotationPitch, partialTicks);

        AnimationEvent<MaidAnimatable> event = new AnimationEvent<>(
            animatable,
            maid.limbSwing,
            maid.limbSwingAmount,
            partialTicks,
            maid.limbSwingAmount > 0.05F,
            Collections.emptyList());
        boolean updated = animatable.setCustomAnimations(new AnimationContext<>(maid, animatable, event, data), event);

        AnimatedGeoModel model = animatable.getCurrentModel();
        if (model == null) {
            return false;
        }
        animatable.updateHead(data, updated);
        MaidModelEntry entry = animatable.getRenderEntry();
        PoseStack legacyTransform = animatable.updateLegacyAnimations(entry, partialTicks, updated);
        // PORT: upstream GeoReplacedEntityRenderer hides the body from players who cannot see it.
        // Preserve 1.7.10's local-player translucent visibility hook while rendering equipment separately.
        EntityPlayer viewer = Minecraft.getMinecraft().thePlayer;
        float bodyAlpha = !maid.isInvisible() ? 1.0F
            : viewer != null && !maid.isInvisibleToPlayer(viewer) ? 0.15F : 0.0F;

        // GeckoLib 4 in 1.20 shades the model with the packed light map only;
        // its render types never apply directional lighting. 1.7.10 leaves the
        // standard item lighting (enabled for entities by RenderGlobal) on, and
        // since RenderMaid feeds a single +Y normal for every quad, GL treats
        // the quads whose winding faces away from the camera as lit from
        // behind and darkens them (the white fox tail tip came out grey).
        boolean lightingEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            if (sleeping && maid.deathTime == 0) {
                // PORT: GeoReplacedEntityRenderer#render and LivingEntityRenderer#setupRotations.
                // The seat anchors the pillow. Move the model origin toward the foot before laying it flat.
                GL11.glRotatef(-maid.ridingEntity.rotationYaw, 0.0F, 1.0F, 0.0F);
                // Use upstream's standing height (1.5), independent of the port's 1.8-block hitbox.
                float eyeOffset = 1.5F * 0.85F - 0.1F;
                GL11.glTranslatef(0.0F, 0.125F, -eyeOffset);
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
            } else {
                rotateCorpse(maid, maid.ticksExisted + partialTicks, bodyYaw, partialTicks);
            }
            // PORT: upstream EntityMaidRenderer#setupRotations, applied to legacy models including JSON-only packs.
            if (entry.legacyModel() && carrier != null) {
                GL11.glTranslatef(-0.375F, 0.8325F, 0.375F);
                GL11.glRotatef(-65.0F, 0.0F, 0.0F, 1.0F);
                GL11.glRotatef(80.0F, 0.0F, 1.0F, 0.0F);
            }
            // PORT: upstream SwimAnimation, with the pose and pitch supplied by the maid's navigation.
            float swimAmount = maid.getSwimAmount(partialTicks);
            if (!sleeping && swimAmount > 0.0F) {
                float swimPitch = maid.isInWater() ? -data.headPitch : 0.0F;
                GL11.glRotatef(-(90.0F + swimPitch) * swimAmount, 1.0F, 0.0F, 0.0F);
                GL11.glTranslatef(0.0F, -swimAmount, 0.3F * swimAmount);
            }
            float renderScale = entry.entityScale();
            GL11.glScalef(renderScale, renderScale, renderScale);
            if (legacyTransform != null) {
                GL11.glMultMatrix(
                    legacyTransform.last()
                        .pose()
                        .get(this.legacyMatrix));
            }
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (entry.hasCustomTexture()) {
                // Custom pack textures are outside the resource pack system.
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, entry.textureGlId());
            } else {
                bindTexture(entry.texture());
            }
            BoneMatrixStack matrices = new BoneMatrixStack();
            BodyOverlay overlay = new BodyOverlay();
            try {
                for (AnimatedGeoBone bone : model.topLevelBones()) {
                    renderBone(bone, maid, entry, matrices, bodyAlpha, overlay);
                }
            } finally {
                overlay.end();
            }
            if (entry.showBackpack() && model.backpackBones()
                .isEmpty()) {
                renderBackItem(maid, false);
            }
            if (maidLayers) {
                for (IMaidRenderLayer layer : this.extensionLayers) {
                    GL11.glPushMatrix();
                    try {
                        layer.render(maid, partialTicks);
                    } finally {
                        GL11.glPopMatrix();
                    }
                }
            }
        } finally {
            if (lightingEnabled) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            GL11.glPopMatrix();
        }
        return true;
    }

    @Override
    protected boolean func_110813_b(EntityLivingBase entity) {
        return entity instanceof EntityMaid maid && maid.hasCustomNameTag()
            && (maid.getAlwaysRenderNameTagForRender() || maid == this.renderManager.field_147941_i)
            && super.func_110813_b(entity);
    }

    private void renderBone(AnimatedGeoBone bone, EntityMaid maid, MaidModelEntry entry, BoneMatrixStack matrices,
        float bodyAlpha, BodyOverlay overlay) {
        if (bone.isHidden()) {
            return;
        }
        GeoBone geo = bone.geoBone();
        Vector3f pivot = geo.pivot();
        // The 4.x GeoBone pivot and animation position are still in Bedrock
        // pixels; GeoMesh vertices are already in blocks. Match RenderUtils.translateMatrixToBone:
        // Bedrock X offsets point opposite the model X axis, including the lateral shift in sleep clips.
        float px = pivot.x * 0.0625F;
        float py = pivot.y * 0.0625F;
        float pz = pivot.z * 0.0625F;
        matrices.push();
        try {
            GL11.glTranslatef(
                px - bone.getPositionX() * 0.0625F,
                py + bone.getPositionY() * 0.0625F,
                pz + bone.getPositionZ() * 0.0625F);
            GL11.glScalef(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ());
            GL11.glRotatef((float) Math.toDegrees(bone.getRotationZ()), 0.0F, 0.0F, 1.0F);
            GL11.glRotatef((float) Math.toDegrees(bone.getRotationY()), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(bone.getRotationX()), 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(-px, -py, -pz);
            GeoMesh mesh = geo.cubes();
            if (bodyAlpha > 0.0F && mesh != null && mesh.cubeCount() > 0) {
                overlay.beginIfNeeded(maid);
                if (bodyAlpha == 1.0F) {
                    renderMesh(mesh, bodyAlpha);
                } else {
                    renderTranslucentMesh(mesh, bodyAlpha);
                }
            }
            for (AnimatedGeoBone child : bone.children()) {
                renderBone(child, maid, entry, matrices, bodyAlpha, overlay);
            }
            // Layer pass: the bone matrix is still in scope, so held items and
            // armor can be drawn in the model's own space. Drawing after the
            // children keeps the model texture bound for them.
            renderBoneLayers(bone, maid, entry, overlay);
        } finally {
            matrices.pop();
        }
    }

    /**
     * PORT: upstream {@code GeckoLayerMaidHeld} / {@code GeckoLayerMaidBipedHead}.
     * The bone matrix is already active, so the item is drawn in model space.
     *
     * <p>
     * Upstream Gecko layers render ordinary armor only as the head-slot block
     * (skull / block hat); chest, legs and feet armor are not drawn on the
     * Gecko model at all. Model packs express the visible armor through their
     * conditional clips (for example {@code head:default}).
     * </p>
     */
    private void renderBoneLayers(AnimatedGeoBone bone, EntityMaid maid, MaidModelEntry entry, BodyOverlay overlay) {
        if (Math.abs(bone.getScaleX()) < 1.0E-4F || Math.abs(bone.getScaleY()) < 1.0E-4F
            || Math.abs(bone.getScaleZ()) < 1.0E-4F) {
            return;
        }
        String name = bone.geoBone()
            .name();
        // Only these four bones have built-in layers. Avoid an empty matrix pass on every decorative bone.
        if (!"RightHandLocator".equals(name) && !"LeftHandLocator".equals(name)
            && !"Head".equals(name)
            && !"BackpackLocator".equals(name)) {
            return;
        }
        overlay.end();
        // The bone matrix keeps its origin at the parent-space origin; mesh
        // vertices already carry the pivot. An external model (ItemRenderer /
        // ModelBiped) has to be moved onto the pivot first.
        Vector3f pivot = bone.geoBone()
            .pivot();
        GL11.glPushMatrix();
        try {
            // PORT: upstream RenderUtils#prepMatrixForLocator applies animation translation once.
            // renderBone already applied it; only undo the final translation away from the pivot.
            GL11.glTranslatef(pivot.x * 0.0625F, pivot.y * 0.0625F, pivot.z * 0.0625F);
            renderBoneLayersAt(name, maid, entry, bone.geoBone());
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderBoneLayersAt(String name, EntityMaid maid, MaidModelEntry entry, GeoBone bone) {
        switch (name) {
            case "RightHandLocator":
                renderHeldItem(maid, maid.getRenderedHandItem(MaidInventory.MAIN_HAND), false);
                break;
            case "LeftHandLocator":
                renderHeldItem(maid, maid.getRenderedHandItem(MaidInventory.OFF_HAND), true);
                break;
            case "Head":
                if (!entry.showCustomHead()) {
                    return;
                }
                renderHeadItem(maid, HeadwearPlacement.of(bone));
                renderBackpackBlockOnHead(maid, HeadwearPlacement.of(bone));
                break;
            case "BackpackLocator":
                if (!entry.showBackpack()) {
                    return;
                }
                GeckoLayerMaidBackpack.render(maid);
                renderBackItem(maid, true);
                break;
            default:
                return;
        }
        // Item / armor rendering binds its own texture and changes GL state.
        if (entry.hasCustomTexture()) {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, entry.textureGlId());
        } else {
            bindTexture(entry.texture());
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    private void renderHeldItem(EntityMaid maid, ItemStack stack, boolean leftHand) {
        if (stack == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.0F, -0.0625F, -0.1F);
            GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
            IItemRenderer customRenderer = MinecraftForgeClient
                .getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED);
            if (customRenderer instanceof HeldModelItemRenderer heldModel) {
                heldModel.renderInMaidHand(stack, leftHand);
                return;
            }
            if (customRenderer != null && ImmersiveMelodiesCompat.isInstrument(stack)) {
                ImmersiveMelodiesCompat.prepareMaidHand(leftHand);
                renderEquippedItem(maid, stack);
                return;
            }
            // PORT: upstream GeckoLayerMaidHeld uses third-person item display transforms.
            // In 1.7.10 RenderBiped supplies the scale for every held item:
            // 0.625 for bows/tools, 0.375 for blocks/icons. ItemRenderer does not.
            Item item = stack.getItem();
            float scale = item == Items.bow || item.isFull3D() ? 0.625F : 0.375F;
            if (item instanceof ItemBlock) {
                boolean is3D = customRenderer != null && customRenderer.shouldUseRenderHelper(
                    IItemRenderer.ItemRenderType.EQUIPPED,
                    stack,
                    IItemRenderer.ItemRendererHelper.BLOCK_3D);
                if (is3D || RenderBlocks.renderItemIn3d(
                    Block.getBlockFromItem(item)
                        .getRenderType())) {
                    scale = 0.375F;
                }
            }
            GL11.glScalef(scale, scale, scale);
            renderEquippedItem(maid, stack);
        } finally {
            GL11.glPopMatrix();
        }
    }

    // PORT: upstream GeckoLayerMaidBackItem, using the 1.7.10 equipped item renderer.
    private void renderBackItem(EntityMaid maid, boolean hasLocator) {
        ItemStack stack = maid.getBackpackShowItem();
        if (stack == null || !maid.isShowBackItem() || maid.isInvisible() || maid.isSleeping()) {
            return;
        }
        if (GeckoLayerMaidBanner.isBanner(stack)) {
            if (!hasLocator || GeckoLayerMaidBanner.render(stack)) {
                return;
            }
        } else if (stack.getMaxDamage() <= 0 || stack.getItem() instanceof ItemBlock) {
            return;
        }
        boolean wearingBackpack = maid.isShowBackpack() && maid.getMaidBackpackType()
            .getItem() != null;
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.03F, 0.05F, wearingBackpack ? 0.25F : 0.16F);
            if (wearingBackpack) {
                maid.getMaidBackpackType()
                    .offsetBackpackItem(maid);
            }
            GL11.glRotatef(-28.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(0.7F, 0.7F, 0.7F);
            renderEquippedItem(maid, stack);
        } finally {
            GL11.glPopMatrix();
        }
    }

    // PORT: upstream GeckoLayerMaidHeld / GeckoLayerMaidBackItem use the complete native item renderer.
    // 1.7.10 ItemRenderer draws one pass; its caller owns the pass loop and each pass's item tint.
    private static void renderEquippedItem(EntityMaid maid, ItemStack stack) {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_TEXTURE_BIT);
        try {
            var renderer = Minecraft.getMinecraft().entityRenderer.itemRenderer;
            if (MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED) != null) {
                // Forge renderers own their complete model, even when the item advertises multiple icon passes.
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                renderer.renderItem(maid, stack, 0, IItemRenderer.ItemRenderType.EQUIPPED);
                return;
            }
            Item item = stack.getItem();
            int passes = item.requiresMultipleRenderPasses() ? item.getRenderPasses(stack.getItemDamage()) : 1;
            for (int pass = 0; pass < passes; pass++) {
                int color = item.getColorFromItemStack(stack, pass);
                GL11.glColor4f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, 1.0F);
                renderer.renderItem(maid, stack, pass, IItemRenderer.ItemRenderType.EQUIPPED);
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    // PORT: upstream EntityMaidRenderer's chat bubbles, with a depth-tested GL11 billboard.
    private void renderChatBubble(EntityMaid maid, double x, double y, double z) {
        if (!GeneralConfig.globalMaidShowChatBubble || !maid.isChatBubbleShow()
            || maid.isInvisible()
            || this.renderManager.livingPlayer == null
            || maid.getDistanceSqToEntity(this.renderManager.livingPlayer) > 32 * 32) {
            return;
        }
        String text = maid.getChatBubble();
        if (text.isEmpty()) {
            return;
        }
        FontRenderer font = getFontRendererFromRenderManager();
        String typeId = maid.getChatBubbleTypeId();
        IMaidChatBubble bubble = ChatBubbleRegister.INSTANCE.get(typeId);
        String[] lines = bubble == null ? I18n.format(text)
            .split("\\\\n") : null;
        int width = bubble == null ? getTextWidth(lines, font) : Math.max(1, bubble.getWidth(maid, text, font));
        int left = -width / 2;
        int right = left + width;
        int height = bubble == null ? lines.length * font.FONT_HEIGHT : Math.max(1, bubble.getHeight(maid, text, font));
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y + maid.height + 0.25D, z);
            GL11.glRotatef(-this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
            GL11.glScalef(-0.02F, -0.02F, 0.02F);
            GL11.glTranslatef(0.0F, font.FONT_HEIGHT - height, 0.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            Gui.drawRect(-2, height, 2, height + 3, 0xFFE6D5B3);
            Gui.drawRect(left - 4, -3, right + 4, height + 1, 0xFFE6D5B3);
            Gui.drawRect(left - 3, -2, right + 3, height, 0xFFFFF8E8);
            GL11.glTranslatef(0.0F, 0.0F, -0.01F);
            if (bubble == null) {
                for (int i = 0; i < lines.length; i++) {
                    font.drawString(lines[i], -font.getStringWidth(lines[i]) / 2, i * font.FONT_HEIGHT, 0x463728);
                }
            } else {
                bubble.render(maid, text, font, left, 0);
            }
        } finally {
            if (lighting) {
                GL11.glEnable(GL11.GL_LIGHTING);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
        }
    }

    private static int getTextWidth(String[] lines, FontRenderer font) {
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, font.getStringWidth(line));
        }
        return width;
    }

    /**
     * PORT: upstream {@code GeckoLayerMaidBipedHead}, reduced to the 1.7.10
     * head-slot rules: skulls through {@code TileEntitySkullRenderer}, block
     * items through {@code ItemRenderer}. Ordinary helmets are intentionally
     * not drawn (upstream's Gecko layer does not draw them either).
     */
    private void renderHeadItem(EntityMaid maid, HeadwearPlacement placement) {
        ItemStack stack = maid.getMaidInventory()
            .getStackInSlot(MaidInventory.HEAD);
        if (stack == null || stack.getItem() == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            if (stack.getItem() == Items.skull) {
                float scale = placement.size() * 2 * 1.0625F;
                // ModelSkeletonHead is half a block tall. The tile renderer flips
                // its Y axis itself; keep our Y positive and centre it on the head.
                GL11.glTranslatef(placement.x(), placement.y() - scale * 0.25F, placement.z());
                GL11.glScalef(scale, scale, -scale);
                TileEntitySkullRenderer.field_147536_b
                    .func_152674_a(-0.5F, 0.0F, -0.5F, 1, 180.0F, stack.getItemDamage(), skullOwner(stack));
            } else if (stack.getItem() instanceof net.minecraft.item.ItemBlock) {
                float scale = placement.size() * 1.25F;
                GL11.glTranslatef(placement.x(), placement.y(), placement.z());
                GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(scale, -scale, -scale);
                Minecraft.getMinecraft().entityRenderer.itemRenderer.renderItem(maid, stack, 0);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static GameProfile skullOwner(ItemStack skull) {
        NBTTagCompound tag = skull.getTagCompound();
        if (tag == null) {
            return null;
        }
        if (tag.hasKey("SkullOwner", NBT.TAG_COMPOUND)) {
            try {
                return NBTUtil.func_152459_a(tag.getCompoundTag("SkullOwner"));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        // 1.7.10 RenderBiped also accepts the original name-only tag.
        String name = tag.hasKey("SkullOwner", NBT.TAG_STRING) ? tag.getString("SkullOwner") : "";
        return name.isBlank() ? null : new GameProfile(null, name);
    }

    // PORT: upstream GeckoLayerMaidBipedHead draws a block from the backpack display slot above the head.
    private void renderBackpackBlockOnHead(EntityMaid maid, HeadwearPlacement placement) {
        ItemStack stack = maid.getBackpackShowItem();
        if (stack == null || !(stack.getItem() instanceof ItemBlock) || GeckoLayerMaidBanner.isBanner(stack)) {
            return;
        }
        GL11.glPushMatrix();
        try {
            // Upstream translates a corner-based block mesh by 0.625 after scaling.
            // The 1.7.10 equipped item renderer uses a centred mesh for 3D blocks.
            GL11.glTranslatef(placement.x(), placement.top() + 0.4F, placement.z());
            GL11.glScalef(0.8F, 0.8F, 0.8F);
            Block block = Block.getBlockFromItem(stack.getItem());
            if (block.getRenderType() == 1
                && MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED) == null) {
                // PORT: upstream renders the plant block, not its rotated handheld icon.
                // Crossed-square inventory geometry is centred on (-0.5, -0.5, -0.5), like solid blocks.
                bindTexture(TextureMap.locationBlocksTexture);
                this.headBlocks.renderBlockAsItem(block, stack.getItemDamage(), 1);
            } else {
                Minecraft.getMinecraft().entityRenderer.itemRenderer.renderItem(maid, stack, 0);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderTranslucentMesh(GeoMesh mesh, float alpha) {
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
            renderMesh(mesh, alpha);
        } finally {
            GL11.glPopAttrib();
        }
    }

    // Share the texture combiner across adjacent body meshes. Layers must see the original texture state.
    private static final class BodyOverlay {

        private int activeTexture = -1;

        void beginIfNeeded(EntityMaid maid) {
            if (this.activeTexture < 0) {
                this.activeTexture = MaidHurtOverlay.begin(maid);
            }
        }

        void end() {
            if (this.activeTexture >= 0) {
                MaidHurtOverlay.end(this.activeTexture);
                this.activeTexture = -1;
            }
        }
    }

    private void renderMesh(GeoMesh mesh, float alpha) {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        try {
            MaidMeshVertices.get(mesh)
                .appendTo(tessellator, alpha);
        } finally {
            tessellator.draw();
        }
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    private static float wrapDegrees(float value) {
        value %= 360.0F;
        if (value >= 180.0F) {
            value -= 360.0F;
        }
        if (value < -180.0F) {
            value += 360.0F;
        }
        return value;
    }

    private static float interpolateRotation(float previous, float current, float partialTicks) {
        float delta = current - previous;
        while (delta < -180.0F) {
            delta += 360.0F;
        }
        while (delta >= 180.0F) {
            delta -= 360.0F;
        }
        return previous + partialTicks * delta;
    }
}
