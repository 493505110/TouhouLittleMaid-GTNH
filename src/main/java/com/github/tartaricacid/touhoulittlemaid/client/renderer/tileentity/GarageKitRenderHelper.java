package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;

/**
 * PORT: shared drawing code for {@link TileEntityGarageKitRenderer} and
 * {@code GarageKitItemRenderer}. Both draw at the block origin using block
 * units, so the item renderer only has to supply the surrounding transform.
 */
public final class GarageKitRenderHelper {

    private static final String BASE_MODEL = "statue_base";
    private static final float MAID_SCALE = 0.65F;
    /**
     * PORT: upstream renders the base and the maid at {@code scale(0.5)}.
     * Applied here to the whole figurine so it reads as one block: the base
     * ends up ~0.49 blocks wide and the maid ~0.9 blocks tall.
     */
    private static final float MODEL_SCALE = 0.5F;
    /** Base model bounds: y -0.0455..0.213, so lift it onto the block floor. */
    private static final float BASE_LIFT = 0.0455F;
    /** Base top after {@link #BASE_LIFT}: 0.213 + 0.0455. */
    private static final float BASE_TOP = 0.2585F;
    /** Maid bounds start at y -0.058, so lift her feet onto {@link #BASE_TOP}. */
    private static final float MAID_LIFT = BASE_TOP + 0.058F * MAID_SCALE;
    /** Maid model is centred a little behind the origin; re-centre her. */
    private static final float MAID_Z = 0.046F * MAID_SCALE;
    /**
     * PORT: upstream hides the mask and the four-legged fox form through
     * {@code MaidRenderState.GARAGE_KIT}; the static renderer needs an
     * explicit skip set.
     */
    private static final Set<String> HIDDEN_BONES = Collections
        .unmodifiableSet(new HashSet<>(Arrays.asList("Mask", "FOX")));

    private static boolean savedLighting;
    private static boolean savedCull;

    private GarageKitRenderHelper() {}

    /** Draws the statue base standing on the block floor. */
    public static void renderBase() {
        GeoModel base = StaticGeoModelLoader.get(BASE_MODEL);
        if (base == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.5F, 0.0F, 0.5F);
            GL11.glScalef(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
            GL11.glTranslatef(0.0F, BASE_LIFT, 0.0F);
            StaticGeoModelRenderer.render(base, StaticGeoModelLoader.texture(BASE_MODEL), HIDDEN_BONES);
        } finally {
            GL11.glPopMatrix();
        }
    }

    /** Draws the maid stored in the garage kit data on top of the base. */
    public static void renderMaid(NBTTagCompound data, int facing) {
        if (data == null || data.hasNoTags()) {
            return;
        }
        GeoModel model = StaticGeoModelLoader.get(MaidGeoModel.MODEL);
        if (model == null) {
            return;
        }
        ResourceLocation texture = MaidSkins.get(data.getString("MaidSkin"));
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.5F, 0.0F, 0.5F);
            GL11.glScalef(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
            GL11.glTranslatef(0.0F, MAID_LIFT, MAID_Z);
            GL11.glRotatef(180.0F + facing * 90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(MAID_SCALE, MAID_SCALE, MAID_SCALE);
            StaticGeoModelRenderer.render(model, texture, HIDDEN_BONES);
        } finally {
            GL11.glPopMatrix();
        }
    }

    /**
     * Flat-lit, double-sided state. Saves the lighting/cull flags so the GUI
     * item pass and the world TESR pass do not leak state into each other.
     */
    public static void begin() {
        savedLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        savedCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void end() {
        if (savedCull) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        } else {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }
        if (savedLighting) {
            GL11.glEnable(GL11.GL_LIGHTING);
        } else {
            GL11.glDisable(GL11.GL_LIGHTING);
        }
    }
}
