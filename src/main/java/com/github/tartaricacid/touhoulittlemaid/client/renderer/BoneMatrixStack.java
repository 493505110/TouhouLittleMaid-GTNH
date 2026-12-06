package com.github.tartaricacid.touhoulittlemaid.client.renderer;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

// MIT. PORT: upstream PoseStack supports bone hierarchies deeper than the native GL modelview stack.
public final class BoneMatrixStack {

    // Held items, headwear and backpack renderers also need native matrix frames.
    private static final int LAYER_HEADROOM = 8;

    private final int nativeCapacity;
    private final List<FloatBuffer> overflowMatrices = new ArrayList<>();
    private int depth;

    public BoneMatrixStack() {
        int available = GL11.glGetInteger(GL11.GL_MAX_MODELVIEW_STACK_DEPTH)
            - GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        this.nativeCapacity = Math.max(0, available - LAYER_HEADROOM);
    }

    public void push() {
        if (this.depth < this.nativeCapacity) {
            GL11.glPushMatrix();
        } else {
            int index = this.depth - this.nativeCapacity;
            if (index == this.overflowMatrices.size()) {
                this.overflowMatrices.add(BufferUtils.createFloatBuffer(16));
            }
            FloatBuffer matrix = this.overflowMatrices.get(index);
            matrix.clear();
            GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
        }
        ++this.depth;
    }

    public void pop() {
        if (this.depth == 0) {
            throw new IllegalStateException("Unbalanced bone matrix stack");
        }
        --this.depth;
        if (this.depth < this.nativeCapacity) {
            GL11.glPopMatrix();
        } else {
            FloatBuffer matrix = this.overflowMatrices.get(this.depth - this.nativeCapacity);
            matrix.rewind();
            GL11.glLoadMatrix(matrix);
        }
    }
}
