package com.mojang.blaze3d.vertex;

import java.util.ArrayDeque;
import java.util.Deque;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Minimal JOML-backed PoseStack for the 1.7.10 Geckolib 4 port. */
public class PoseStack {

    private final Deque<Pose> stack = new ArrayDeque<>();

    public PoseStack() {
        stack.push(new Pose(new Matrix4f(), new Matrix3f()));
    }

    public void pushPose() {
        Pose top = stack.peek();
        stack.push(new Pose(new Matrix4f(top.pose), new Matrix3f(top.normal)));
    }

    public void popPose() {
        if (stack.size() > 1) {
            stack.pop();
        }
    }

    public Pose last() {
        return stack.peek();
    }

    public boolean isEmpty() {
        return stack.size() <= 1;
    }

    public void translate(double x, double y, double z) {
        stack.peek().pose.translate((float) x, (float) y, (float) z);
    }

    public void scale(float x, float y, float z) {
        stack.peek().pose.scale(x, y, z);
    }

    public void mulPose(Quaternionf quaternion) {
        stack.peek().pose.rotate(quaternion);
        stack.peek().normal.set(stack.peek().pose);
    }

    public void mulPose(Matrix4f matrix) {
        stack.peek().pose.mul(matrix);
        stack.peek().normal.set(stack.peek().pose);
    }

    public void rotateAround(Quaternionf quaternion, float x, float y, float z) {
        translate(x, y, z);
        mulPose(quaternion);
        translate(-x, -y, -z);
    }

    public static class Pose {

        public final Matrix4f pose;
        public final Matrix3f normal;

        public Pose(Matrix4f pose, Matrix3f normal) {
            this.pose = pose;
            this.normal = normal;
        }

        public Matrix4f pose() {
            return pose;
        }

        public Matrix3f normal() {
            return normal;
        }
    }
}
