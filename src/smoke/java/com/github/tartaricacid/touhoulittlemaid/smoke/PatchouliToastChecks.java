// MIT. Native S37 statistics, lock transition, queue and OpenGL acceptance for book notices.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.util.Deque;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.network.play.server.S37PacketStatistics;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatBase;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookToastHandler;

public final class PatchouliToastChecks {

    private PatchouliToastChecks() {}

    public static int run(Minecraft mc, ResourceLocation id, Achievement achievement) throws Exception {
        int checks = 0;
        int original = mc.thePlayer.getStatFileWriter()
            .writeStat(achievement);
        try {
            mc.thePlayer.getStatFileWriter()
                .func_150873_a(mc.thePlayer, achievement, 0);
            BookToastHandler.reload();
            BookToastHandler.statisticsUpdated(true);
            require(pending() == 0, "initial synchronized statistics do not notify");
            checks++;
            packet(mc, achievement, 1);
            require(pending() == 1, "real native S37 handler and client mixin announce unlocked book once");
            checks++;
            packet(mc, achievement, 1);
            require(pending() == 1, "unchanged native statistics do not duplicate a queued book");
            checks++;
            mc.entityRenderer.setupOverlayRendering();
            BookToastHandler listener = (BookToastHandler) field("INSTANCE");
            RenderGameOverlayEvent parent = new RenderGameOverlayEvent(
                0,
                new ScaledResolution(mc, mc.displayWidth, mc.displayHeight),
                0,
                0);
            listener.render(new RenderGameOverlayEvent.Post(parent, RenderGameOverlayEvent.ElementType.ALL));
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "notice draws through the real HUD OpenGL path");
            checks++;

            BookToastHandler.reload();
            mc.thePlayer.getStatFileWriter()
                .func_150873_a(mc.thePlayer, achievement, 0);
            BookToastHandler.statisticsUpdated(true);
            BookContents book = books().get(id);
            require(book != null, "native cached book metadata is available");
            checks++;
            book.metadata()
                .addProperty("show_toasts", false);
            packet(mc, achievement, 1);
            require(pending() == 0, "show_toasts false suppresses an actual unlock transition");
            checks++;
            book.metadata()
                .addProperty("show_toasts", true);
            BookContents.Category main = book.categories()
                .stream()
                .filter(
                    category -> category.id()
                        .equals("main"))
                .findFirst()
                .orElseThrow();
            main.data()
                .addProperty("flag", "smoke:toast_hidden");
            packet(mc, achievement, 0);
            packet(mc, achievement, 1);
            require(pending() == 0, "locked parent categories prevent notifications of hidden chapter unlocks");
            checks++;
            main.data()
                .remove("flag");
            packet(mc, achievement, 1);
            require(pending() == 1, "a newly visible unlocked chapter can notify");
            checks++;
            BookToastHandler.reload();
            packet(mc, achievement, 1);
            require(pending() == 0, "resource reload takes a silent baseline and clears stale notices");
            checks++;
            System.out.println("PATCHOULI_TOAST_PASS checks=" + checks);
            return checks;
        } finally {
            mc.thePlayer.getStatFileWriter()
                .func_150873_a(mc.thePlayer, achievement, original);
            BookToastHandler.reload();
            BookToastHandler.statisticsUpdated(true);
        }
    }

    private static void packet(Minecraft mc, Achievement achievement, int value) {
        mc.getNetHandler()
            .handleStatistics(new S37PacketStatistics(Map.<StatBase, Integer>of(achievement, value)));
    }

    private static int pending() throws Exception {
        return ((Deque<?>) field("NOTICES")).size();
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, BookContents> books() throws Exception {
        return (Map<ResourceLocation, BookContents>) field("BOOKS");
    }

    private static Object field(String name) throws Exception {
        Field field = BookToastHandler.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new AssertionError("Patchouli notice: " + message);
    }
}
