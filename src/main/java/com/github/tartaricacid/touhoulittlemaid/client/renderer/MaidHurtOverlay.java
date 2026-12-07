package com.github.tartaricacid.touhoulittlemaid.client.renderer;

import java.nio.FloatBuffer;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.EntityLivingBase;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

// PORT: upstream GeoReplacedEntityRenderer#getPackedOverlay — emulate the red overlay without modern shaders.
public final class MaidHurtOverlay {

    private static final FloatBuffer COLOR = BufferUtils.createFloatBuffer(4);

    static {
        // The 1.20 OverlayTexture red texel is ABGR 0xB20000FF: retain 178/255 of the texture.
        COLOR.put(new float[] { 1.0F, 0.0F, 0.0F, 77.0F / 255.0F })
            .flip();
    }

    private MaidHurtOverlay() {}

    /** Begin a body/backpack draw; pass a nonnegative token to {@link #end(int)} in a finally block. */
    public static int begin(EntityLivingBase entity) {
        if (entity.hurtTime <= 0 && entity.deathTime <= 0) {
            return -1;
        }
        int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        // Mix red into the sampled texture before the lightmap, preserving cutout holes and vertex alpha.
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL13.GL_COMBINE);
        GL11.glTexEnv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_COLOR, COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_RGB, GL13.GL_INTERPOLATE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_RGB, GL13.GL_CONSTANT);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE1_RGB, GL11.GL_TEXTURE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE2_RGB, GL13.GL_CONSTANT);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND0_RGB, GL11.GL_SRC_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND1_RGB, GL11.GL_SRC_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND2_RGB, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_RGB_SCALE, 1);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_ALPHA, GL11.GL_MODULATE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_ALPHA, GL11.GL_TEXTURE);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE1_ALPHA, GL13.GL_PRIMARY_COLOR);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND0_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_OPERAND1_ALPHA, GL11.GL_SRC_ALPHA);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_ALPHA_SCALE, 1);
        return activeTexture;
    }

    public static void end(int activeTexture) {
        GL11.glPopAttrib();
        // Also restore through Minecraft's hook so renderer-side texture-unit caches stay in sync.
        OpenGlHelper.setActiveTexture(activeTexture);
    }
}
