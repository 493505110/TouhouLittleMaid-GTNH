package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiChair;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidModelDetails;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.ModelBrowserWidgets;

/** MIT. UI-06 checks for a root-owned native-client fixture. Call on the client thread after initGui. */
public final class MaidModelUiChecks {

    static int checks;

    private MaidModelUiChecks() {}

    public static void maidList(Minecraft mc, GuiMaidSkin screen) throws Exception {
        require(mc.currentScreen == screen, "real maid browser is current screen");
        require(button(screen, 104) != null, "native icon-cache checkbox exists");
        boolean original = GeneralConfig.enableModelIconCache;
        click(mc, screen, 104);
        require(GeneralConfig.enableModelIconCache != original, "checkbox changes the shared cache setting");
        click(mc, screen, 104);
        require(GeneralConfig.enableModelIconCache == original, "second click restores setting");
        click(mc, screen, 101);
        require((boolean) value(screen, "searchMode"), "search tab opens through native mouse callback");
        int max = (int) method(screen, "maxRow").invoke(screen);
        int startX = (int) value(screen, "startX"), startY = (int) value(screen, "startY");
        if (max > 0) {
            mouse(
                screen,
                "mouseClicked",
                new Class<?>[] { int.class, int.class, int.class },
                startX + 131,
                startY + 78,
                0);
            mouse(
                screen,
                "mouseClickMove",
                new Class<?>[] { int.class, int.class, int.class, long.class },
                startX + 131,
                startY + 200,
                0,
                50L);
            require((int) value(screen, "row") == max, "drag clamps to final model row");
            mouse(
                screen,
                "mouseClickMove",
                new Class<?>[] { int.class, int.class, int.class, long.class },
                startX + 131,
                startY - 200,
                0,
                100L);
            require((int) value(screen, "row") == 0, "drag clamps to first model row");
            mouse(
                screen,
                "mouseMovedOrUp",
                new Class<?>[] { int.class, int.class, int.class },
                startX + 131,
                startY - 200,
                0);
            require(!(boolean) value(screen, "draggingScroll"), "release ends scrollbar capture");
            System.out.println("MAID_UI06_DRAG_SLIDER_PASS maxRow=" + max);
        } else throw new AssertionError("UI06 requires an actual loaded pack with more than55 models");
        require(ModelBrowserWidgets.rowAt(startY - 100, startY, 12) == 0, "slider top boundary");
        require(ModelBrowserWidgets.rowAt(startY + 200, startY, 12) == 12, "slider bottom boundary");
        require(ModelBrowserWidgets.thumbY(startY, 12, 12) == startY + 66, "thumb uses upstream 127 pixel travel");
        System.out.println("MAID_UI06_LIST_CONTROLS_PASS checks=" + checks);
    }

    public static void maidDetails(Minecraft mc, GuiMaidModelDetails screen) throws Exception {
        require(mc.currentScreen == screen, "real maid detail is current screen");
        require(((Number) value(screen, "yaw")).floatValue() == 145, "upstream detail default yaw");
        require(((Number) value(screen, "pitch")).floatValue() == 0, "upstream detail default pitch");
        require(((Number) value(screen, "scale")).floatValue() == 80, "upstream detail default scale");
        require((int) value(screen, "panY") == 25, "upstream detail initial vertical offset");
        require(button(screen, 13).xPosition == screen.width - 15, "close icon at upper right");
        require(button(screen, 6).xPosition == screen.width - 30, "floor icon at upper right");
        require(button(screen, 0).xPosition == screen.width - 45, "return icon at upper right");
        require(
            button(screen, 4).xPosition == 2 && button(screen, 4).yPosition == 17,
            "beg starts the upstream sidebar");
        require(
            button(screen, 4).width == 128 && button(screen, 4).height == 12,
            "sidebar uses upstream atlas row dimensions");
        click(mc, screen, 2);
        require((boolean) value(screen, "walking"), "walk toggle runs production callback");
        click(mc, screen, 5);
        EntityMaid preview = (EntityMaid) value(screen, "preview");
        EntityChair stool = (EntityChair) value(screen, "stool");
        require(
            preview.ridingEntity == stool && stool.riddenByEntity == preview,
            "ride preview links both detached entities");
        require(
            !mc.theWorld.loadedEntityList.contains(preview) && !mc.theWorld.loadedEntityList.contains(stool),
            "preview never joins world");
        require(!(boolean) value(screen, "walking"), "riding cancels incompatible walking preview");
        boolean floor = (boolean) value(screen, "showFloor");
        click(mc, screen, 6);
        require((boolean) value(screen, "showFloor") != floor, "floor icon toggles preview floor");
        int x = Math.max(150, screen.width / 2), y = Math.max(50, screen.height / 2);
        mouse(screen, "mouseClicked", new Class<?>[] { int.class, int.class, int.class }, x, y, 0);
        mouse(
            screen,
            "mouseClickMove",
            new Class<?>[] { int.class, int.class, int.class, long.class },
            x + 20,
            y + 10,
            0,
            50L);
        require(((Number) value(screen, "yaw")).floatValue() == 165, "camera drag uses upstream one-degree delta");
        require(((Number) value(screen, "pitch")).floatValue() == -10, "camera drag updates pitch");
        mouse(screen, "mouseMovedOrUp", new Class<?>[] { int.class, int.class, int.class }, x + 20, y + 10, 0);
        require(!(boolean) value(screen, "dragging"), "camera stops on release");
        System.out.println("MAID_UI06_DETAIL_CONTROLS_PASS checks=" + checks);
    }

    public static void chairDetails(Minecraft mc, GuiChair screen) throws Exception {
        require(mc.currentScreen == screen, "real chair browser is current screen");
        Object session = mc.thePlayer.openContainer;
        int startX = (int) value(screen, "startX"), startY = (int) value(screen, "startY");
        mouse(screen, "mouseClicked", new Class<?>[] { int.class, int.class, int.class }, startX - 101, startY - 50, 1);
        require(value(screen, "detail") != null, "right-click opens chair detail mode");
        require(mc.thePlayer.openContainer == session, "detail retains server container session");
        require((boolean) value(screen, "showFloor"), "chair detail defaults to visible floor");
        require(((Number) value(screen, "yaw")).floatValue() == 145, "chair detail uses shared camera default");
        click(mc, screen, 106);
        EntityMaid rider = (EntityMaid) value(screen, "rider");
        EntityChair preview = (EntityChair) value(screen, "preview");
        require(
            rider.ridingEntity == preview && preview.riddenByEntity == rider,
            "passenger toggle uses detached preview links");
        click(mc, screen, 105);
        require(
            value(screen, "detail") == null && rider.ridingEntity == null && preview.riddenByEntity == null,
            "return clears passenger preview");
        require(mc.thePlayer.openContainer == session, "return retains original container session");
        System.out.println("MAID_UI06_CHAIR_CONTROLS_PASS checks=" + checks);
    }

    public static void cache(MaidModelEntry maidModel, EntityMaid maidPreview, ChairModelLoader.Info chairModel,
        EntityChair chairPreview) throws Exception {
        boolean enabled = GeneralConfig.enableModelIconCache;
        int matrixDepth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        try {
            GeneralConfig.enableModelIconCache = true;
            MaidThumbnailCache.clear();
            MaidThumbnailCache.prepare(List.of(maidModel), maidPreview);
            MaidThumbnailCache.prepareChairs(List.of(chairModel), chairPreview);
            Map<?, ?> textures = (Map<?, ?>) staticValue(MaidThumbnailCache.class, "TEXTURES");
            require(textures.containsKey("maid:" + maidModel.id()), "maid cache key is typed");
            require(textures.containsKey("chair:" + chairModel.getModelId()), "chair cache key is typed");
            require(textures.size() == 2, "both model types share one cache without collisions");
            require(
                GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == matrixDepth,
                "mixed-size cache preserves modelview stack");
            require(MaidThumbnailCache.draw(maidModel.id(), 0, 0), "maid cached texture draws");
            require(MaidThumbnailCache.drawChair(chairModel.getModelId(), 0, 0), "24 pixel chair cached texture draws");
            MaidThumbnailCache.clear();
            require(textures.isEmpty(), "one resource-clear releases both model types");
        } finally {
            GeneralConfig.enableModelIconCache = enabled;
            MaidThumbnailCache.clear();
        }
        System.out.println("MAID_UI06_SHARED_CACHE_PASS checks=" + checks);
    }

    static GuiButton button(GuiScreen screen, int id) throws Exception {
        for (Object object : (List<?>) value(screen, "buttonList"))
            if (object instanceof GuiButton button && button.id == id) return button;
        throw new AssertionError("UI-06 button missing: " + id);
    }

    static void click(Minecraft mc, GuiScreen screen, int id) throws Exception {
        GuiButton button = button(screen, id);
        require(button.enabled && button.visible, "button enabled: " + id);
        mouse(
            screen,
            "mouseClicked",
            new Class<?>[] { int.class, int.class, int.class },
            button.xPosition + button.width / 2,
            button.yPosition + button.height / 2,
            0);
    }

    static void mouse(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        method(target, name, types).invoke(target, args);
    }

    static Method method(Object target, String name, Class<?>... types) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Method method = type.getDeclaredMethod(name, types);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException absent) { /* Continue to native screen implementation. */ }
        }
        throw new NoSuchMethodException(name);
    }

    static Object value(Object target, String name) throws Exception {
        return field(target.getClass(), name).get(target);
    }

    static Object staticValue(Class<?> type, String name) throws Exception {
        return field(type, name).get(null);
    }

    static Field field(Class<?> owner, String name) throws Exception {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException absent) { /* Continue to native screen implementation. */ }
        }
        throw new NoSuchFieldException(name);
    }

    static void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError("UI-06: " + message);
    }
}
