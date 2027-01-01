// MIT. PORT: Patchouli client/base/ClientAdvancements.java — 1.7.10 statistic synchronization and HUD notices.
package com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookProgress;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Book notices are client UI only; this class never creates, registers, or grants an achievement. */
@SideOnly(Side.CLIENT)
public final class BookToastHandler extends Gui {

    private static final BookToastHandler INSTANCE = new BookToastHandler();
    private static final ResourceLocation BACKGROUND = new ResourceLocation(
        "textures/gui/achievement/achievement_background.png");
    private static final RenderItem ITEM_RENDERER = new RenderItem();
    private static final Map<ResourceLocation, BookContents> BOOKS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Set<String>> UNLOCKED = new HashMap<>();
    private static final Set<ResourceLocation> FAILED = new HashSet<>();
    private static final Deque<Notice> NOTICES = new ArrayDeque<>();
    private static Object connection;
    private static boolean statisticsReady;
    private static boolean registered;
    private static boolean indexed;
    private static long displayedSince;
    private static int ticks;

    private BookToastHandler() {}

    public static void register() {
        if (registered) return;
        registered = true;
        MinecraftForge.EVENT_BUS.register(INSTANCE);
        FMLCommonHandler.instance()
            .bus()
            .register(INSTANCE);
    }

    /** Resource reload establishes a fresh baseline instead of announcing already known chapters. */
    public static void reload() {
        BOOKS.clear();
        UNLOCKED.clear();
        FAILED.clear();
        indexed = false;
        NOTICES.clear();
        displayedSince = 0;
    }

    /** Called after the real S37 packet is applied; each connection's initial packet is silent. */
    public static void statisticsUpdated(boolean initial) {
        if (!scope()) return;
        if (initial) {
            UNLOCKED.clear();
            NOTICES.clear();
        }
        statisticsReady = true;
        inspect(!initial);
    }

    private static boolean scope() {
        Minecraft mc = Minecraft.getMinecraft();
        Object current = mc.getNetHandler();
        if (mc.thePlayer == null || mc.theWorld == null || current == null) {
            if (connection != null) reload();
            connection = null;
            statisticsReady = false;
            return false;
        }
        if (connection != current) {
            reload();
            connection = current;
            statisticsReady = false;
        }
        return true;
    }

    private static void inspect(boolean announce) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!indexed) {
            for (ResourceLocation id : BookRegistry.bookIds(mc.getResourceManager())) {
                if (FAILED.contains(id)) continue;
                BookContents book = BOOKS.get(id);
                if (book == null) {
                    try {
                        book = BookRegistry.load(mc.getResourceManager(), id);
                        BOOKS.put(id, book);
                    } catch (IOException | RuntimeException error) {
                        FAILED.add(id);
                        TouhouLittleMaid.LOGGER.warn("Unable to load guide notification book {}", id, error);
                        continue;
                    }
                }
            }
            indexed = true;
        }
        for (BookContents book : BOOKS.values()) {
            ResourceLocation id = book.id();
            Set<String> current = new HashSet<>();
            if (BookProgress.allowed(book.metadata())) {
                for (BookContents.Entry entry : book.entries()) {
                    if (!BookProgress.visible(book, entry) || !BookProgress.unlocked(book, entry)) continue;
                    current.add(entry.id());
                    for (int page = 0; page < entry.pages()
                        .size(); page++) {
                        var data = entry.pages()
                            .get(page);
                        if (BookProgress.allowed(data)
                            && (!BookProgress.advancementsEnabled(book) || BookProgress.unlocked(data)))
                            current.add(entry.id() + "#" + page);
                    }
                }
            }
            Set<String> previous = UNLOCKED.put(id, current);
            if (!announce || previous == null
                || previous.containsAll(current)
                || !BookProgress.advancementsEnabled(book)
                || (book.metadata()
                    .has("show_toasts") && !BookContents.bool(book.metadata(), "show_toasts")))
                continue;
            boolean pending = NOTICES.stream()
                .anyMatch(
                    notice -> notice.book()
                        .id()
                        .equals(id));
            if (!pending) NOTICES.addLast(new Notice(book));
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !scope() || !statisticsReady) return;
        if (++ticks % 20 == 0) inspect(true);
    }

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || NOTICES.isEmpty()) return;
        long now = Minecraft.getSystemTime();
        if (displayedSince == 0) displayedSince = now;
        if (now - displayedSince >= 5000) {
            NOTICES.removeFirst();
            displayedSince = 0;
            if (NOTICES.isEmpty()) return;
            displayedSince = now;
        }
        Minecraft mc = Minecraft.getMinecraft();
        BookContents book = NOTICES.getFirst()
            .book();
        int x = event.resolution.getScaledWidth() - 164;
        int y = 4;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1, 1, 1, 1);
            mc.getTextureManager()
                .bindTexture(BACKGROUND);
            drawTexturedModalRect(x, y, 96, 202, 160, 32);
            String name = book.metadata()
                .has("i18n") && !BookContents.bool(book.metadata(), "i18n") ? book.name()
                    : StatCollector.translateToLocal(book.name());
            mc.fontRenderer.drawString(mc.fontRenderer.trimStringToWidth(name, 124), x + 30, y + 6, 0xFFFFAA00);
            mc.fontRenderer.drawString(
                mc.fontRenderer
                    .trimStringToWidth(StatCollector.translateToLocal("gui.touhou_little_maid.guide.updated"), 124),
                x + 30,
                y + 18,
                0xFFFFFFFF);
            RenderHelper.enableGUIStandardItemLighting();
            ITEM_RENDERER.renderItemAndEffectIntoGUI(
                mc.fontRenderer,
                mc.getTextureManager(),
                PatchouliAPI.getBookStack(book.id()),
                x + 8,
                y + 8);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private record Notice(BookContents book) {}
}
