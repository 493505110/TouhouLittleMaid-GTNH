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
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;

/** MIT. Capture the real Forge item renderer matrix under animated locator bones. */
final class MaidLocatorSmoke {

    private final RenderMaid renderer = new RenderMaid();
    private final List<float[]> captures = new ArrayList<>();
    private final EntityMaid maid;
    private final Item held = new Item();
    private final Item head = new ItemBlock(Blocks.stone);
    private final Method renderBone;
    private int checks;

    private MaidLocatorSmoke(EntityMaid source) throws Exception {
        maid = new EntityMaid(source.worldObj);
        renderer.setRenderManager(RenderManager.instance);
        renderBone = RenderMaid.class
            .getDeclaredMethod("renderBone", AnimatedGeoBone.class, EntityMaid.class, MaidModelEntry.class);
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
        } finally {
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GL11.glPopAttrib();
            MinecraftForgeClient.registerItemRenderer(held, null);
            MinecraftForgeClient.registerItemRenderer(head, null);
        }
    }

    private float[] draw(AnimatedGeoBone bone, int count) throws Exception {
        captures.clear();
        GL11.glLoadIdentity();
        GL11.glTranslatef(3, -2, 5);
        float[] before = matrix();
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        renderBone.invoke(renderer, bone, maid, MaidModelPacks.defaultEntry());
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
