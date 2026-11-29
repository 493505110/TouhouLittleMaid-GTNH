package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ScreenShotHelper;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.HeadwearPlacement;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;

/** MIT. Native, labelled front/back contact sheets for every registered model, including hidden attachments. */
final class MaidAttachmentGallery {

    static void run(EntityMaid source) throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        if (!OpenGlHelper.isFramebufferEnabled()) throw new AssertionError("Gallery requires framebuffer support");
        EntityMaid maid = new EntityMaid(source.worldObj);
        maid.setMaidBackpackId("small_backpack");
        maid.setShowBackpack(true);
        maid.setShowBackItem(true);
        Method sync = EntityMaid.class.getDeclaredMethod("syncBackpackShowItem");
        sync.setAccessible(true);
        RenderMaid renderer = new RenderMaid();
        renderer.setRenderManager(RenderManager.instance);
        List<String> ids = new ArrayList<>(MaidModelPacks.ids());
        int width = 1536;
        int height = 1280;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(width, height, true);
        try {
            for (int page = 0; page * 16 < ids.size(); page++) {
                frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
                frame.framebufferClear();
                frame.bindFramebuffer(true);
                GL11.glMatrixMode(GL11.GL_PROJECTION);
                GL11.glLoadIdentity();
                GL11.glOrtho(0, width, height, 0, -1000, 1000);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glLoadIdentity();
                for (int cell = 0; cell < 16 && page * 16 + cell < ids.size(); cell++) {
                    String id = ids.get(page * 16 + cell);
                    maid.setSkinId(id);
                    maid.ticksExisted = 50;
                    com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry entry = MaidModelPacks
                        .get(id);
                    AnimatedGeoModel model = new AnimatedGeoModel(
                        GeckoLibCache.getInstance()
                            .getGeoModels()
                            .get(entry.model()));
                    AnimatedGeoBone head = model.bones()
                        .get("Head");
                    float modelHeight = head == null ? 2
                        : (head.geoBone()
                            .pivot().y / 16 + HeadwearPlacement.of(head.geoBone())
                                .top())
                            * entry.entityScale();
                    float previewScale = Math.min(95, 245 / Math.max(1, modelHeight));
                    int x = (cell % 4) * 384;
                    int y = (cell / 4) * 320;
                    mc.fontRenderer.drawString(id, x + 4, y + 6, 0xFFFFFF);
                    mc.fontRenderer.drawString("skull / backpack + sword", x + 4, y + 18, 0xC0C0C0);
                    for (boolean back : new boolean[] { false, true }) {
                        maid.getMaidInventory()
                            .setInventorySlotContents(MaidInventory.HEAD, back ? null : new ItemStack(Items.skull));
                        maid.getMaidInventory()
                            .setInventorySlotContents(
                                MaidInventory.BACK_ITEM_SLOT,
                                back ? new ItemStack(Items.iron_sword) : new ItemStack(Blocks.red_flower));
                        sync.invoke(maid);
                        maid.rotationYaw = maid.prevRotationYaw = back ? 155 : -20;
                        maid.rotationYawHead = maid.prevRotationYawHead = maid.rotationYaw;
                        GL11.glPushMatrix();
                        try {
                            GL11.glTranslatef(x + (back ? 280 : 105), y + 298, 0);
                            GL11.glScalef(previewScale, -previewScale, previewScale);
                            GL11.glEnable(GL11.GL_DEPTH_TEST);
                            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                            renderer.doRender(maid, 0, 0, 0, 0, 0);
                        } finally {
                            GL11.glPopMatrix();
                        }
                    }
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "gallery GL " + id);
                }
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, "attachments-" + page + ".png", width, height, frame);
            }
            System.out
                .println("MAID_ATTACHMENT_GALLERY_PASS models=" + ids.size() + " pages=" + ((ids.size() + 15) / 16));
        } finally {
            frame.deleteFramebuffer();
            mc.getFramebuffer()
                .bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopAttrib();
        }
    }

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
