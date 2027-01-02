package com.github.tartaricacid.touhoulittlemaid.compat.immersivemelodies.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.Loader;

/** Optional client bridge for Immersive Melodies. Reflection keeps the mod optional. */
public final class ImmersiveMelodiesCompat {

    private static final String INSTRUMENT = "net.conczin.immersivemelodies.item.ItemMelodyInstrument";
    private static final String PLAYBACK = "net.conczin.immersivemelodies.client.playback.MelodyPlayback";
    private static Method getProfile;
    private static Method voice;
    private static Method pitch;
    private static Method volume;
    private static Method current;
    private static Method delta;
    private static Method time;
    private static Object playback;
    private static boolean initialized;

    private ImmersiveMelodiesCompat() {}

    private static void initialize() {
        if (initialized) return;
        initialized = true;
        if (!Loader.isModLoaded("immersive_melodies")) return;
        try {
            Class<?> instrument = Class.forName(INSTRUMENT);
            getProfile = instrument.getMethod("getProfile");
            Class<?> playbackClass = Class.forName(PLAYBACK);
            Field instance = playbackClass.getField("INSTANCE");
            playback = instance.get(null);
            voice = playbackClass.getMethod(
                "voice",
                Entity.class,
                Class.forName("net.conczin.immersivemelodies.item.InstrumentProfile"));
            Class<?> voiceClass = voice.getReturnType();
            pitch = voiceClass.getMethod("currentPitch");
            volume = voiceClass.getMethod("volume");
            current = voiceClass.getMethod("current");
            delta = voiceClass.getMethod("delta");
            time = voiceClass.getMethod("time");
        } catch (ReflectiveOperationException | LinkageError ignored) {
            playback = null;
        }
    }

    public static boolean isInstrument(ItemStack stack) {
        return stack != null && stack.getItem() != null
            && INSTRUMENT.equals(
                stack.getItem()
                    .getClass()
                    .getName());
    }

    // InstrumentRenderer.alignHand(false, false) removes RenderBiped's flat-item transform.
    // Supply its inverse here so the JSON display starts at the animated maid hand locator.
    public static void prepareMaidHand(boolean leftHand) {
        // The instrument renderer only draws the right-hand display.
        if (leftHand) GL11.glScalef(-1, 1, 1);
        GL11.glTranslatef(-0.0625F, -0.125F, 0.625F);
        GL11.glRotatef(180, 0, 1, 0);
        GL11.glRotatef(90, 1, 0, 0);
        GL11.glTranslatef(0.1875F, 0.625F, -0.125F);
        GL11.glScalef(0.375F, 0.375F, 0.375F);
        GL11.glRotatef(60, 0, 0, 1);
        GL11.glRotatef(-90, 1, 0, 0);
        GL11.glRotatef(20, 0, 0, 1);
    }

    private static Object findVoice(EntityMaid maid) {
        if (maid.isSleeping()) return null;
        initialize();
        if (playback == null) return null;
        try {
            for (int slot : new int[] { MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND }) {
                ItemStack stack = maid.getMaidInventory()
                    .getStackInSlot(slot);
                if (!isInstrument(stack)) continue;
                Object profile = getProfile.invoke(stack.getItem());
                Object result = voice.invoke(playback, maid, profile);
                if (result != null) return result;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
        return null;
    }

    public static float pitch(EntityMaid maid) {
        Object value = invoke(findVoice(maid), pitch);
        return value instanceof Number ? ((Number) value).floatValue() : 0F;
    }

    public static float volume(EntityMaid maid) {
        Object value = invoke(findVoice(maid), volume);
        return value instanceof Number ? ((Number) value).floatValue() : 0F;
    }

    public static float current(EntityMaid maid) {
        Object value = invoke(findVoice(maid), current);
        return value instanceof Number ? ((Number) value).floatValue() : 0F;
    }

    public static long delta(EntityMaid maid) {
        Object value = invoke(findVoice(maid), delta);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    public static long time(EntityMaid maid) {
        Object value = invoke(findVoice(maid), time);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private static Object invoke(Object target, Method method) {
        if (target == null || method == null) return null;
        try {
            return method.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }
}
