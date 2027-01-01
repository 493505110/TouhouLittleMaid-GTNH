package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.BoneMatrixStack;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.HeadwearPlacement;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBanner;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;

import cpw.mods.fml.common.Loader;

/** MIT. Capture the real Forge item renderer matrix under animated locator bones. */
final class MaidLocatorSmoke {

    private final RenderMaid renderer = new RenderMaid();
    private final List<float[]> captures = new ArrayList<>();
    private final EntityMaid maid;
    private final Item held = new Item().setMaxDamage(100);
    private final Item head = new ItemBlock(Blocks.stone);
    private final Method renderBone;
    private int checks;

    private MaidLocatorSmoke(EntityMaid source) throws Exception {
        maid = new EntityMaid(source.worldObj);
        renderer.setRenderManager(RenderManager.instance);
        renderBone = RenderMaid.class.getDeclaredMethod(
            "renderBone",
            AnimatedGeoBone.class,
            EntityMaid.class,
            MaidModelEntry.class,
            BoneMatrixStack.class,
            float.class);
        renderBone.setAccessible(true);
    }

    static void run(EntityMaid source) {
        try {
            new MaidLocatorSmoke(source).run();
        } catch (Exception exception) {
            throw new AssertionError("native locator matrix regression", exception);
        }
    }

    private void run() throws Exception {
        IItemRenderer probe = new IItemRenderer() {

            @Override
            public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
                return type == ItemRenderType.EQUIPPED;
            }

            @Override
            public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
                return false;
            }

            @Override
            public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
                captures.add(matrix());
            }
        };
        MinecraftForgeClient.registerItemRenderer(held, probe);
        MinecraftForgeClient.registerItemRenderer(head, probe);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(held));
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(held));
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(head));
            for (String name : new String[] { "RightHandLocator", "LeftHandLocator", "Head" }) {
                Map<String, AnimatedGeoBone> bones = new HashMap<>();
                GeoBone locator = bone(name, Collections.<GeoBone>emptyList(), new Vector3f(3, 8, -2));
                GeoBone parent = bone("SmokeParent", Collections.singletonList(locator), new Vector3f(1, 2, 3));
                locator.setParent(parent);
                AnimatedGeoBone root = new AnimatedGeoBone(parent, bones);
                AnimatedGeoBone child = bones.get(name);
                // The attachment must follow one translation, irrespective of its own rotation or scale.
                child.setRotationY(0.6F);
                child.setRotationZ(-0.3F);
                child.setScaleX(1.5F);
                child.setScaleY(0.75F);
                for (boolean transformedParent : new boolean[] { false, true }) {
                    root.setRotationZ(transformedParent ? (float) (Math.PI / 2) : 0);
                    root.setScaleX(transformedParent ? 2 : 1);
                    root.setScaleY(transformedParent ? 2 : 1);
                    root.setPositionY(5);
                    child.setPositionX(0);
                    child.setPositionY(0);
                    child.setPositionZ(0);
                    float[] baseline = draw(root, 1);
                    child.setPositionX(8);
                    child.setPositionY(-4);
                    child.setPositionZ(2);
                    float[] moved = draw(root, 1);
                    float[] expected = transformedParent ? new float[] { 0.5F, 1, 0.125F }
                        : new float[] { 0.5F, -0.25F, 0.125F };
                    for (int axis = 0; axis < 3; axis++) {
                        require(
                            Math.abs(moved[12 + axis] - baseline[12 + axis] - expected[axis]) < 0.0001F,
                            name + " single translation axis="
                                + axis
                                + " parent="
                                + transformedParent
                                + " actual="
                                + (moved[12 + axis] - baseline[12 + axis]));
                    }
                    checks++;
                }
                child.setHidden(true);
                draw(root, 0);
                child.setHidden(false);
                child.setScaleX(0);
                draw(root, 0);
                child.setScaleX(1);
                root.setHidden(true);
                draw(root, 0);
                checks += 3;
            }
            System.out.println("MAID_LOCATOR_MATRIX_PASS cases=" + checks + " hands=2 head=true");
            checkBackItem();
            checkModels();
            checkBanners();
            MaidAttachmentGallery.run(maid);
        } finally {
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GL11.glPopAttrib();
            MinecraftForgeClient.registerItemRenderer(held, null);
            MinecraftForgeClient.registerItemRenderer(head, null);
        }
    }

    private void checkBanners() throws Exception {
        if (!Loader.isModLoaded("etfuturum")) return;
        Class<?> blocks = Class.forName("ganymedes01.etfuturum.ModBlocks");
        Object banner = blocks.getField("BANNER")
            .get(null);
        int lastTexture = -1;
        for (int colour : new int[] { 0, 15 }) {
            ItemStack stack = (ItemStack) blocks.getMethod("newItemStack", int.class, int.class)
                .invoke(banner, 1, colour);
            NBTTagCompound tile = new NBTTagCompound();
            tile.setInteger("Base", colour);
            NBTTagList patterns = new NBTTagList();
            NBTTagCompound pattern = new NBTTagCompound();
            pattern.setString("Pattern", "bs");
            pattern.setInteger("Color", 14);
            patterns.appendTag(pattern);
            tile.setTag("Patterns", patterns);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("BlockEntityTag", tile);
            stack.setTagCompound(tag);
            require(GeckoLayerMaidBanner.isBanner(stack), "actual Et Futurum banner");
            float[] before = matrix();
            int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
            require(GeckoLayerMaidBanner.render(stack), "actual composed banner renders");
            int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            require(texture != 0 && texture != lastTexture, "banner dye selects composed texture");
            lastTexture = texture;
            require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "banner matrix stack");
            float[] after = matrix();
            for (int i = 0; i < 16; i++) require(Math.abs(before[i] - after[i]) < 0.0001F, "banner matrix restored");
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "banner GL");
        }
        System.out.println("MAID_REAL_BANNER_PASS colours=2 pattern=true matrixRestored=true");
    }

    private void checkBackItem() throws Exception {
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, null);
        maid.setShowBackItem(true);
        // Client display snapshots normally arrive through DataWatcher. Use the actual sync method
        // on this isolated entity to exercise the same production display selection.
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.BACK_ITEM_SLOT, new ItemStack(held));
        Method sync = EntityMaid.class.getDeclaredMethod("syncBackpackShowItem");
        sync.setAccessible(true);
        sync.invoke(maid);
        Map<String, AnimatedGeoBone> bones = new HashMap<>();
        AnimatedGeoBone back = new AnimatedGeoBone(
            bone("BackpackLocator", Collections.<GeoBone>emptyList(), new Vector3f(0, 20, 2)),
            bones);
        float[] initial = draw(back, 1);
        back.setPositionX(8);
        back.setPositionY(-4);
        back.setPositionZ(2);
        float[] moved = draw(back, 1);
        require(Math.abs(moved[12] - initial[12] - 0.5F) < 0.0001F, "back item translates once X");
        require(Math.abs(moved[13] - initial[13] + 0.25F) < 0.0001F, "back item translates once Y");
        require(Math.abs(moved[14] - initial[14] - 0.125F) < 0.0001F, "back item translates once Z");
        maid.setShowBackItem(false);
        draw(back, 0);
        maid.setShowBackItem(true);
        maid.setInvisible(true);
        draw(back, 0);
        maid.setInvisible(false);
        for (String id : new String[] { "small_backpack", "middle_backpack", "big_backpack", "crafting_table_backpack",
            "ender_chest_backpack", "furnace_backpack", "tank_backpack" }) {
            maid.setMaidBackpackId(id);
            float[] before = matrix();
            int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
            GeckoLayerMaidBackpack.render(maid);
            require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "backpack stack " + id);
            float[] after = matrix();
            for (int i = 0; i < 16; i++) require(Math.abs(before[i] - after[i]) < 0.0001F, "backpack matrix " + id);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "backpack GL " + id);
        }
        System.out.println("MAID_BACK_ATTACHMENT_PASS backpacks=7 itemTranslation=true hidden=true");
    }

    private void checkModels() throws Exception {
        int models = 0;
        int heads = 0;
        maid.setShowBackItem(false);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.BACK_ITEM_SLOT, null);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, null);
        Method headRenderer = RenderMaid.class
            .getDeclaredMethod("renderHeadItem", EntityMaid.class, HeadwearPlacement.class);
        headRenderer.setAccessible(true);
        for (String id : MaidModelPacks.ids()) {
            MaidModelEntry entry = MaidModelPacks.get(id);
            GeoModel geo = GeckoLibCache.getInstance()
                .getGeoModels()
                .get(entry.model());
            require(geo != null, "registered model " + id);
            AnimatedGeoModel pose = new AnimatedGeoModel(geo);
            AnimatedGeoBone headBone = pose.bones()
                .get("Head");
            if (entry.legacyModel() && headBone != null
                && pose.bones()
                    .containsKey("Body")) {
                require(
                    !pose.backpackBones()
                        .isEmpty(),
                    "legacy backpack locator " + id);
            }
            models++;
            if (headBone == null || !entry.showCustomHead()) continue;
            HeadwearPlacement placement = HeadwearPlacement.of(headBone.geoBone());
            require(Float.isFinite(placement.size()) && placement.size() > 0, "head dimensions " + id);
            require(Float.isFinite(placement.y()) && Float.isFinite(placement.top()), "head height " + id);
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.skull));
            GL11.glLoadIdentity();
            headRenderer.invoke(renderer, maid, placement);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "skull GL " + id);
            heads++;
            System.out.println(
                "MAID_HEAD_FIT id=" + id
                    + " size="
                    + placement.size()
                    + " centreY="
                    + placement.y()
                    + " top="
                    + placement.top());
        }
        require(models >= 234, "all bundled models checked");
        System.out.println("MAID_MODEL_HEAD_FIT_PASS models=" + models + " heads=" + heads);
    }

    private float[] draw(AnimatedGeoBone bone, int count) throws Exception {
        captures.clear();
        GL11.glLoadIdentity();
        GL11.glTranslatef(3, -2, 5);
        float[] before = matrix();
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        renderBone.invoke(renderer, bone, maid, MaidModelPacks.defaultEntry(), new BoneMatrixStack(), 1.0F);
        require(captures.size() == count, "attachment render count " + captures.size() + " expected " + count);
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "balanced matrix stack");
        float[] after = matrix();
        for (int i = 0; i < 16; i++) require(Math.abs(before[i] - after[i]) < 0.0001F, "matrix restored");
        return count == 0 ? null : captures.get(0);
    }

    private static GeoBone bone(String name, List<GeoBone> children, Vector3f pivot) {
        return new GeoBone(children, name, pivot, new Vector3f(), null, false, null, false, false);
    }

    private static float[] matrix() {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, buffer);
        float[] result = new float[16];
        buffer.get(result);
        return result;
    }

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
