package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ScreenShotHelper;

import org.lwjgl.BufferUtils;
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

    // These decorations overlap neighbours or reach the edge in the original 16 contact sheets.
    // Keep those sheets for comparison, and inspect each of these models independently as well.
    private static final Set<String> DETAIL_IDS = Set.of(
        "authors_and_credits:pajinyi",
        "authors_and_credits:clocklalier",
        "authors_and_credits:flower_candy",
        "touhou_little_maid:daiyousei",
        "touhou_little_maid:koakuma",
        "touhou_little_maid:remilia_scarlet",
        "touhou_little_maid:remilia_scarlet_2",
        "touhou_little_maid:flandre_scarlet",
        "touhou_little_maid:lily_white",
        "touhou_little_maid:lily_black",
        "touhou_little_maid:saigyouji_yuyuko",
        "touhou_little_maid:yakumo_ran",
        "touhou_little_maid:yukari_yakumo",
        "touhou_little_maid:mystia_lorelei",
        "touhou_little_maid:kurodani_yamame",
        "touhou_little_maid:reiuji_utsuho",
        "touhou_little_maid:houjuu_nue",
        "touhou_little_maid:kisin_sagume",
        "touhou_little_maid:junko",
        "touhou_little_maid:yorigami_jyoon",
        "touhou_little_maid:eternity_larva",
        "touhou_little_maid:matara_okina",
        "touhou_little_maid:haniyasushin_keiki",
        "touhou_little_maid:kurokoma_saki",
        "touhou_little_maid:ariya_iwanaga",
        "touhou_little_maid:sunny_milk",
        "touhou_little_maid:luna_child",
        "touhou_little_maid:star_sapphire",
        "touhou_little_maid_old:kikuri",
        "touhou_little_maid_old:yuugen_magan",
        "touhou_little_maid_old:sariel",
        "touhou_little_maid_old:genjii",
        "touhou_little_maid_old:kurumi",
        "touhou_little_maid_old:gengetsu",
        "touhou_little_maid_old:mai");
    private static final int DETAIL_MARGIN = 48;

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
            runDetails(mc, frame, maid, renderer, sync, ids, width, height);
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

    private static void runDetails(Minecraft mc, Framebuffer frame, EntityMaid maid, RenderMaid renderer, Method sync,
        List<String> ids, int width, int height) throws Exception {
        require(ids.containsAll(DETAIL_IDS), "all explicitly selected detail models are registered");
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        int models = 0;
        int views = 0;
        for (String id : ids) {
            if (!DETAIL_IDS.contains(id) && !id.startsWith("touhou_little_maid:cirno")) continue;
            models++;
            maid.setSkinId(id);
            maid.ticksExisted = 50;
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
                float scale = 260;
                int[] bounds = null;
                for (int attempt = 0; attempt < 6; attempt++) {
                    frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
                    frame.framebufferClear();
                    frame.bindFramebuffer(true);
                    GL11.glMatrixMode(GL11.GL_PROJECTION);
                    GL11.glLoadIdentity();
                    GL11.glOrtho(0, width, height, 0, -1000, 1000);
                    GL11.glMatrixMode(GL11.GL_MODELVIEW);
                    GL11.glLoadIdentity();
                    GL11.glPushMatrix();
                    try {
                        GL11.glTranslatef(width / 2F, height * 0.78F, 0);
                        GL11.glScalef(scale, -scale, scale);
                        GL11.glEnable(GL11.GL_DEPTH_TEST);
                        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                        renderer.doRender(maid, 0, 0, 0, 0, 0);
                    } finally {
                        GL11.glPopMatrix();
                    }
                    bounds = bounds(pixels, width, height);
                    if (bounds[0] >= DETAIL_MARGIN && bounds[1] >= DETAIL_MARGIN
                        && bounds[2] < width - DETAIL_MARGIN
                        && bounds[3] < height - DETAIL_MARGIN) break;
                    scale *= 0.75F;
                }
                require(bounds != null && bounds[4] > 150, "detail model has visible pixels " + id);
                require(
                    bounds[0] >= DETAIL_MARGIN && bounds[1] >= DETAIL_MARGIN
                        && bounds[2] < width - DETAIL_MARGIN
                        && bounds[3] < height - DETAIL_MARGIN,
                    "detail rendered pixels leave a margin " + id);
                mc.fontRenderer.drawString(id + (back ? " / back" : " / front"), 24, 20, 0xFFFFFF);
                mc.fontRenderer.drawString("Independent view; skull / backpack + sword", 24, 34, 0xC0C0C0);
                String name = "attachment-detail-" + id.replaceAll("[^a-zA-Z0-9._-]", "_")
                    + (back ? "-back.png" : "-front.png");
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, width, height, frame);
                require(GL11.glGetError() == GL11.GL_NO_ERROR, "detail gallery GL " + id);
                views++;
                System.out.println(
                    "MAID_ATTACHMENT_DETAIL_VIEW model=" + id
                        + " back="
                        + back
                        + " scale="
                        + scale
                        + " pixels="
                        + bounds[4]
                        + " bounds="
                        + bounds[0]
                        + ","
                        + bounds[1]
                        + ","
                        + bounds[2]
                        + ","
                        + bounds[3]);
            }
        }
        require(models > 0 && views == models * 2, "all detail models have front and back views");
        System.out.println(
            "MAID_ATTACHMENT_DETAIL_PASS models=" + models + " views=" + views + " edgeMargin=" + DETAIL_MARGIN);
    }

    private static int[] bounds(ByteBuffer pixels, int width, int height) {
        pixels.clear();
        GL11.glFinish();
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        int minX = width;
        int minY = height;
        int maxX = -1;
        int maxY = -1;
        int count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int offset = (y * width + x) * 4;
                // The known clear colour rounds to (46, 51, 59) in the RGBA8 framebuffer.
                if (Math.abs((pixels.get(offset) & 255) - 46) <= 1 && Math.abs((pixels.get(offset + 1) & 255) - 51) <= 1
                    && Math.abs((pixels.get(offset + 2) & 255) - 59) <= 1) continue;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
                count++;
            }
        }
        return new int[] { minX, minY, maxX, maxY, count };
    }

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
