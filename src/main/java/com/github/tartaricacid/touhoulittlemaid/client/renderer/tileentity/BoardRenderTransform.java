package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import org.lwjgl.opengl.GL11;

final class BoardRenderTransform {

    private BoardRenderTransform() {}

    static void apply(double x, double y, double z, int facing) {
        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        GL11.glRotatef(-facing * 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
    }
}
