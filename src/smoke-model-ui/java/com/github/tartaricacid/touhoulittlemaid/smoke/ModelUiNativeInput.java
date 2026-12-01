package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** MIT. Test-only bridge, verified against lwjgl3ify3.0.42; no dependency enters production. */
final class ModelUiNativeInput {

    interface Action {

        void run() throws Exception;
    }

    private ModelUiNativeInput() {}

    static Field field(Class<?> owner, String name) throws Exception {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException absent) { /* Continue into native screen parent. */ }
        }
        throw new NoSuchFieldException(owner.getName() + "." + name);
    }

    static Object get(Object target, String name) throws Exception {
        return field(target.getClass(), name).get(target);
    }

    static Method method(Class<?> owner, String name, Class<?>... types) throws Exception {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(name, types);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException absent) { /* Continue into native screen parent. */ }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }

    static Object call(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        return method(target.getClass(), name, types).invoke(target, args);
    }

    static void clickAt(GuiScreen screen, int x, int y, int button) throws Exception {
        call(screen, "mouseClicked", new Class<?>[] { int.class, int.class, int.class }, x, y, button);
    }

    static void click(Minecraft mc, GuiScreen screen, int id) throws Exception {
        GuiButton button = MaidModelUiChecks.button(screen, id);
        MaidModelUiChecks.require(button.enabled && button.visible, "native model button enabled id=" + id);
        clickAt(screen, button.xPosition + button.width / 2, button.yPosition + button.height / 2, 0);
    }

    static void shift(Action action) throws Exception {
        Class<?> impl = Class.forName("org.lwjglx.input.Keyboard");
        Field state = impl.getField("sdlKeyPressedArray");
        ByteBuffer original = (ByteBuffer) state.get(null);
        if (original == null) throw new AssertionError("SDL keyboard state is unavailable");
        ByteBuffer temporary = ByteBuffer.allocate(original.limit());
        for (int index = 0; index < original.limit(); index++) temporary.put(index, original.get(index));
        Class<?> keys = Class.forName("org.lwjglx.input.KeyCodes");
        Method convert = method(keys, "lwjglToSdlScancode", int.class);
        int scan = (int) convert.invoke(null, Keyboard.KEY_LSHIFT);
        temporary.put(scan, (byte) 1);
        state.set(null, temporary);
        try {
            action.run();
        } finally {
            state.set(null, original);
        }
    }

    static void key(GuiScreen screen, char character, int key) throws Exception {
        if (character >= 32 && character != 127 && character != 167) {
            Class<?> event = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents$TextEvent");
            Object text = event.getConstructor(String.class)
                .newInstance(String.valueOf(character));
            Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents")
                .getMethod("injectTextEvent", event)
                .invoke(null, text);
        }
        call(screen, "keyTyped", new Class<?>[] { char.class, int.class }, character, key);
    }

    static void type(GuiScreen screen, String text) throws Exception {
        for (char character : text.toCharArray()) key(screen, character, 0);
    }

    static void typeTextEvent(GuiScreen screen, String text) throws Exception {
        if (text.isEmpty()) throw new IllegalArgumentException("text event must not be empty");
        Class<?> event = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents$TextEvent");
        Object textEvent = event.getConstructor(String.class)
            .newInstance(text);
        Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents")
            .getMethod("injectTextEvent", event)
            .invoke(null, textEvent);
        call(screen, "keyTyped", new Class<?>[] { char.class, int.class }, text.charAt(0), 0);
    }

    static void wheel(Minecraft mc, GuiScreen screen, int x, int y, int sign) throws Exception {
        MaidModelUiChecks
            .require(!Mouse.isButtonDown(0) && !Mouse.isButtonDown(1), "no physical mouse drag during wheel injection");
        MaidModelUiChecks.require(!Mouse.next(), "native mouse queue is empty before synthetic wheel");
        Class<?> impl = Class.forName("org.lwjglx.input.Mouse");
        Class<?> config = Class.forName("me.eigenraven.lwjgl3ify.core.Config");
        Map<Field, Object> saved = new LinkedHashMap<>();
        for (String name : new String[] { "latestX", "latestY", "lastEventX", "lastEventY", "dwheel",
            "fractionalWheelPosition", "totalScrollAmount" }) {
            Field field = field(impl, name);
            saved.put(field, field.get(null));
        }
        for (String name : new String[] { "INPUT_INVERT_WHEEL", "INPUT_SCROLL_SPEED", "FORCE_DISCRETE_SCROLLING" }) {
            Field field = field(config, name);
            saved.put(field, field.get(null));
        }
        try {
            field(impl, "latestX").setInt(null, x * mc.displayWidth / screen.width);
            field(impl, "latestY").setInt(null, (screen.height - 1 - y) * mc.displayHeight / screen.height);
            field(impl, "fractionalWheelPosition").setDouble(null, 0);
            field(config, "INPUT_INVERT_WHEEL").setBoolean(null, false);
            field(config, "INPUT_SCROLL_SPEED").setDouble(null, 1);
            field(config, "FORCE_DISCRETE_SCROLLING").setBoolean(null, true);
            impl.getMethod("addWheelEvent", double.class)
                .invoke(null, (double) sign);
            MaidModelUiChecks.require(Mouse.next(), "public lwjgl3ify wheel injection enqueues a native event");
            MaidModelUiChecks
                .require(Integer.signum(Mouse.getEventDWheel()) == sign, "real wheel event has requested direction");
            screen.handleMouseInput();
            MaidModelUiChecks.require(!Mouse.next(), "wheel event is consumed exactly once");
        } finally {
            for (Map.Entry<Field, Object> entry : saved.entrySet()) entry.getKey()
                .set(null, entry.getValue());
        }
    }
}
