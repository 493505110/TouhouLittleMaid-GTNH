package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiConfirmOpenLink;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Category;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Entry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookData;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookProgress;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.Line;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.Span;
import com.google.gson.JsonObject;

// PORT: Patchouli GuiBook, GuiBookLanding, GuiBookEntryList and GuiBookEntry.
// Keep the book atlas and two-page layout, drawing and dispatching through 1.7.10 GuiScreen.
public final class GuiBook extends GuiScreen {

    public static final int PAGE_WIDTH = 116;
    public static final int TEXT_COLOR = 0x392C25;
    private static final int WIDTH = 272;
    private static final int HEIGHT = 180;
    private static final int LINE_HEIGHT = 10;
    private static final int ENTRIES_PER_PAGE = 5;
    private static final String TASK_ENTRY = "maid/maid_task";
    private static final String UI = "gui.touhou_little_maid.guide.";
    private static final String ALL = "";
    private static final String BOOKMARKS = "@bookmarks";
    private static final String RECENT = "@recent";
    private static final String BOOKS = "@books";
    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/patchouli/book_brown.png");

    private final Deque<View> history = new ArrayDeque<>();
    private final Map<String, List<Line>> textLayouts = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final int[] scroll = new int[2];
    private final int[] scrollLimit = new int[2];
    private BookContents book;
    private BookPages pages = new BookPages(this);
    private View view = new View(null, null, 0, "");
    private GuiTextField search;
    private GuiTextField editor;
    private static String editorText = "";
    private boolean editing;
    private boolean mockHeader;
    private int pageCount = 1;
    private int left;
    private int top;
    private int mouseX;
    private int mouseY;
    private List<String> tooltip;

    private GuiBook(BookContents book, boolean taskGuide) {
        this.book = book;
        if (book != null && taskGuide) {
            openLink(TASK_ENTRY);
        }
    }

    public static void open(boolean taskGuide) {
        open(new ResourceLocation(TouhouLittleMaid.MOD_ID, "memorizable_gensokyo"), taskGuide ? TASK_ENTRY : null, 0);
    }

    public static void open(ResourceLocation id, String entry, int page) {
        Minecraft minecraft = Minecraft.getMinecraft();
        BookContents contents = null;
        try {
            contents = BookRegistry.load(minecraft.getResourceManager(), id);
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to load book {}", id, e);
        }
        // A regular Screen cannot safely resume a live GuiContainer after the server closes its window.
        if (minecraft.currentScreen instanceof net.minecraft.client.gui.inventory.GuiContainer
            && minecraft.thePlayer != null) {
            minecraft.thePlayer.closeScreen();
        }
        GuiBook screen = new GuiBook(contents, false);
        if (contents != null) {
            String target = entry == null ? BookData.lastEntry(id) : entry;
            int savedPage = entry == null ? BookData.lastPage(id) : Math.max(0, page / 2);
            if (!target.isEmpty()) {
                screen.openLink(target);
                if (screen.view.entry() != null) screen.view = new View(null, screen.view.entry(), savedPage, "");
            }
        }
        minecraft.displayGuiScreen(screen);
        screen.remember();
        screen.playSound("open_sound", "touhou_little_maid:patchouli.book_open");
        if (minecraft.getNetHandler() != null) {
            minecraft.getNetHandler()
                .addToSendQueue(
                    new net.minecraft.network.play.client.C16PacketClientStatus(
                        net.minecraft.network.play.client.C16PacketClientStatus.EnumState.REQUEST_STATS));
        }
    }

    public static ResourceLocation getOpenBook() {
        return Minecraft.getMinecraft().currentScreen instanceof GuiBook gui && gui.book != null ? gui.book.id() : null;
    }

    public BookContents contents() {
        return book;
    }

    @Override
    public void initGui() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        textLayouts.clear();
        search = new GuiTextField(fontRendererObj, left + 15, top + 33, PAGE_WIDTH, 14);
        search.setMaxStringLength(48);
        search.setText(view.query());
        editor = new GuiTextField(fontRendererObj, left + 15, top + 125, PAGE_WIDTH, 22);
        editor.setMaxStringLength(32767);
        editor.setText(editorText);
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        if (search != null) {
            search.setFocused(false);
        }
        Keyboard.enableRepeatEvents(false);
        remember();
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
        editor.updateCursorCounter();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return book != null && BookContents.bool(book.metadata(), "pause_game");
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        tooltip = null;
        hits.clear();
        scrollLimit[0] = 0;
        scrollLimit[1] = 0;
        drawDefaultBackground();
        atlas(left, top, 0, 0, WIDTH, HEIGHT);
        if (book == null) {
            heading(ui("missing"), left + 15, top + 19);
            control(308, 0, left + 127, top + 168, 18, 9, ui("close"), () -> mc.displayGuiScreen(null));
        } else if (editing) {
            renderEditor();
        } else if (BOOKS.equals(view.category())) {
            renderBooks();
        } else if (view.entry() != null) {
            renderEntry();
        } else if (view.category() != null) {
            renderIndex();
        } else {
            renderLanding();
        }
        if (tooltip != null) {
            drawHoveringText(tooltip, mouseX, mouseY, fontRendererObj);
        }
    }

    private void renderLanding() {
        int x = left + 15;
        heading(localize(book.name()), x, top + 17);
        String subtitle = BookRegistry.subtitle(book.metadata());
        fontRendererObj.drawString(
            fontRendererObj.trimStringToWidth(subtitle, PAGE_WIDTH),
            x,
            top + 28,
            color("nameplate_color", TEXT_COLOR));
        drawItem(
            com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI.getBookStack(book.id()),
            x + 50,
            top + 41);
        body(localize(book.landingText()), x, top + 63);
        int right = left + 141;
        heading(ui("contents"), right, top + 17);
        if (BookContents.bool(book.metadata(), "pamphlet")) {
            List<Entry> entries = book.entries()
                .stream()
                .filter(entry -> BookProgress.visible(book, entry))
                .toList();
            int start = view.page() * ENTRIES_PER_PAGE;
            for (int i = 0; i < ENTRIES_PER_PAGE && start + i < entries.size(); i++) {
                Entry entry = entries.get(start + i);
                entryRow(
                    entry.name(),
                    entry.icon(),
                    right,
                    top + 36 + i * 24,
                    BookProgress.unlocked(book, entry) ? "" : ui("locked"),
                    () -> openLink(entry.id()));
            }
            footer(Math.max(1, (entries.size() + ENTRIES_PER_PAGE - 1) / ENTRIES_PER_PAGE));
            return;
        }
        List<Category> categories = book.categories()
            .stream()
            .filter(
                category -> category.parent()
                    .isEmpty() && BookProgress.visible(book, category))
            .toList();
        int start = view.page() * 4;
        int y = top + 36;
        for (Category category : categories
            .subList(Math.min(start, categories.size()), Math.min(start + 4, categories.size()))) {
            entryRow(
                category.name(),
                category.icon(),
                right,
                y,
                localize(category.description()),
                () -> { if (BookProgress.unlocked(book, category)) navigate(new View(category.id(), null, 0, "")); });
            y += 24;
        }
        entryRow(
            UI + "index",
            (BookContents.text(book.metadata(), "index_icon")
                .isEmpty() ? "minecraft:writable_book" : BookContents.text(book.metadata(), "index_icon")),
            right,
            y,
            "",
            () -> navigate(new View(ALL, null, 0, "")));
        if (!book.metadata()
            .has("show_progress") || BookContents.bool(book.metadata(), "show_progress")) {
            long total = book.entries()
                .stream()
                .filter(entry -> BookProgress.visible(book, entry))
                .count();
            long read = book.entries()
                .stream()
                .filter(entry -> BookProgress.visible(book, entry))
                .filter(
                    entry -> BookData.contains(book.id(), "read", entry.id())
                        || BookContents.bool(entry.data(), "read_by_default"))
                .count();
            drawRect(
                left + 15,
                top + 156,
                left + 131,
                top + 159,
                0xFF000000 | color("progress_bar_background", 0xD4C5AC));
            if (total > 0) drawRect(
                left + 15,
                top + 156,
                left + 15 + (int) (116 * read / total),
                top + 159,
                0xFF000000 | color("progress_bar_color", 0x7D9B52));
        }
        footer(Math.max(1, (categories.size() + 3) / 4));
    }

    private void renderIndex() {
        boolean fullIndex = ALL.equals(view.category());
        boolean bookmarked = BOOKMARKS.equals(view.category());
        boolean recent = RECENT.equals(view.category());
        List<Entry> entries = book.entries()
            .stream()
            .filter(entry -> BookProgress.visible(book, entry))
            .filter(
                entry -> fullIndex || bookmarked && BookData.contains(book.id(), "bookmarks", entry.id())
                    || recent && BookData.contains(book.id(), "read", entry.id())
                    || entry.category()
                        .equals(view.category()))
            .filter(
                entry -> localize(entry.name()).toLowerCase(Locale.ROOT)
                    .contains(view.query()))
            .toList();
        if (recent) {
            List<String> order = new ArrayList<>(BookData.values(book.id(), "read"));
            entries = entries.stream()
                .sorted(java.util.Comparator.comparingInt(entry -> -order.indexOf(entry.id())))
                .toList();
        }
        Category category = book.categories()
            .stream()
            .filter(
                c -> c.id()
                    .equals(view.category()))
            .findFirst()
            .orElse(null);
        heading(
            category == null ? ui(bookmarked ? "bookmarks" : recent ? "history" : "index") : localize(category.name()),
            left + 15,
            top + 17);
        if (fullIndex) {
            search.drawTextBox();
            if (search.getText()
                .isEmpty() && !search.isFocused()) {
                fontRendererObj.drawString(ui("search"), left + 19, top + 36, 0xB0A69B);
            }
        } else if (category != null) {
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(localize(category.description()), PAGE_WIDTH),
                left + 15,
                top + 36,
                TEXT_COLOR);
        }
        if (entries.isEmpty()) {
            heading(ui("empty"), left + 141, top + 17);
        }
        int start = view.page() * ENTRIES_PER_PAGE * 2;
        for (int i = 0; i < 2 * ENTRIES_PER_PAGE && start + i < entries.size(); i++) {
            Entry entry = entries.get(start + i);
            int x = left + (i < ENTRIES_PER_PAGE ? 15 : 141);
            int y = top + (i < ENTRIES_PER_PAGE ? 53 : 26) + i % ENTRIES_PER_PAGE * 21;
            boolean unlocked = BookProgress.unlocked(book, entry);
            String name = unlocked
                ? (BookData.contains(book.id(), "read", entry.id())
                    || BookContents.bool(entry.data(), "read_by_default") ? "" : "* ") + localize(entry.name())
                : ui("locked");
            entryRow(
                name,
                entry.icon(),
                x,
                y,
                unlocked ? "" : ui("locked_help"),
                () -> {
                    if (unlocked) navigate(
                        new View(null, entry, bookmarked ? BookData.bookmarkPage(book.id(), entry.id()) : 0, ""));
                });
        }
        if (category != null && view.page() == 0) {
            // Nested categories are navigable from the category heading; they have their own paginated index.
            List<Category> children = book.categories()
                .stream()
                .filter(
                    child -> child.parent()
                        .equals(category.id()) && BookProgress.visible(book, child))
                .toList();
            if (!children.isEmpty()) button(
                ui("subcategories"),
                left + 15,
                top + 34,
                PAGE_WIDTH,
                () -> navigate(new View("@children:" + category.id(), null, 0, "")));
        }
        if (view.category()
            .startsWith("@children:")) {
            List<Category> children = book.categories()
                .stream()
                .filter(
                    child -> child.parent()
                        .equals(
                            view.category()
                                .substring(10))
                        && BookProgress.visible(book, child))
                .toList();
            int offset = view.page() * 10;
            for (int i = 0; i < 10 && offset + i < children.size(); i++) {
                Category child = children.get(offset + i);
                int x = left + (i < 5 ? 15 : 141);
                entryRow(
                    child.name(),
                    child.icon(),
                    x,
                    top + 53 + i % 5 * 21,
                    localize(child.description()),
                    () -> { if (BookProgress.unlocked(book, child)) navigate(new View(child.id(), null, 0, "")); });
            }
            footer(Math.max(1, (children.size() + 9) / 10));
            return;
        }
        footer(Math.max(1, (entries.size() + 2 * ENTRIES_PER_PAGE - 1) / (2 * ENTRIES_PER_PAGE)));
    }

    private void renderEntry() {
        Entry entry = view.entry();
        if (!BookProgress.unlocked(book, entry)) {
            heading(ui("locked"), left + 15, top + 17);
            footer(1);
            return;
        }
        List<JsonObject> visiblePages = BookProgress.visiblePages(book, entry);
        view = new View(null, entry, Math.min(view.page(), Math.max(0, (visiblePages.size() - 1) / 2)), "");
        int firstPage = view.page() * 2;
        heading(localize(entry.name()), left + 15, top + 17);
        for (int i = 0; i < 2 && firstPage + i < visiblePages.size(); i++) {
            pages.draw(visiblePages.get(firstPage + i), left + (i == 0 ? 15 : 141), top + 34);
        }
        if (firstPage + 1 >= visiblePages.size()) pages.filler(left + 141, top + 34);
        footer(Math.max(1, (visiblePages.size() + 1) / 2));
    }

    private void footer(int count) {
        pageCount = count;
        int y = top + 167;
        if (view.page() > 0) {
            control(272, 10, left + 12, y, 18, 10, ui("prev"), () -> changePage(-1));
        }
        if (view.page() + 1 < count) {
            control(272, 0, left + 242, y, 18, 10, ui("next"), () -> changePage(1));
        }
        if (count > 1) {
            fontRendererObj.drawString((view.page() + 1) + " / " + count, left + 193, y - 6, TEXT_COLOR);
        }
        if (!history.isEmpty()) {
            control(308, 0, left + 127, y, 18, 9, ui("back"), this::back);
        }
        toolbar("H", "home", left + 38, y - 2, 14, () -> {
            editing = false;
            navigate(new View(null, null, 0, ""));
        });
        toolbar("B", "books", left + 55, y - 2, 14, () -> {
            editing = false;
            navigate(new View(BOOKS, null, 0, ""));
        });
        toolbar("*", "bookmarks", left + 72, y - 2, 14, () -> {
            editing = false;
            navigate(new View(BOOKMARKS, null, 0, ""));
        });
        if (mc.thePlayer != null && mc.thePlayer.capabilities.isCreativeMode)
            toolbar("E", "editor", left + 89, y - 2, 14, () -> {
                editing = !editing;
                resetScroll();
            });
        toolbar("R", "reload", left + 153, y - 2, 14, this::reload);
        toolbar("T", "history", left + 170, y - 2, 14, () -> {
            editing = false;
            navigate(new View(RECENT, null, 0, ""));
        });
        if (view.entry() != null && !editing) button(
            BookData.contains(
                book.id(),
                "bookmarks",
                view.entry()
                    .id()) ? "-" : "+",
            left + 106,
            y - 2,
            14,
            () -> BookData.bookmark(
                book.id(),
                view.entry()
                    .id(),
                view.page()));
    }

    private void renderEditor() {
        heading(ui("editor"), left + 15, top + 17);
        body(ui("editor_help"), left + 15, top + 37);
        editor.drawTextBox();
        button(ui("editor_header"), left + 15, top + 150, PAGE_WIDTH, () -> mockHeader = !mockHeader);
        if (mockHeader) heading(ui("editor_header"), left + 141, top + 17);
        body(editor.getText(), left + 141, top + (mockHeader ? 35 : 17));
        footer(1);
    }

    private void renderBooks() {
        heading(ui("books"), left + 15, top + 17);
        List<ResourceLocation> ids = new ArrayList<>(BookRegistry.bookIds(mc.getResourceManager()));
        int offset = view.page() * 10;
        for (int i = 0; i < 10 && offset + i < ids.size(); i++) {
            ResourceLocation id = ids.get(offset + i);
            try {
                BookContents other = BookRegistry.load(mc.getResourceManager(), id);
                entryRow(
                    other.name(),
                    "minecraft:book",
                    left + (i < 5 ? 15 : 141),
                    top + 35 + i % 5 * 24,
                    id.toString(),
                    () -> open(id, null, 0));
            } catch (IOException | RuntimeException failure) {
                TouhouLittleMaid.LOGGER.warn("Unable to load book {}", id, failure);
            }
        }
        footer(Math.max(1, (ids.size() + 9) / 10));
    }

    private void reload() {
        if (book == null) return;
        String entry = view.entry() == null ? ""
            : view.entry()
                .id();
        int page = view.page();
        try {
            BookRegistry.reload();
            com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookLookupHandler.reload();
            com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookToastHandler.reload();
            book = BookRegistry.load(mc.getResourceManager(), book.id());
            pages = new BookPages(this);
            textLayouts.clear();
            view = new View(null, null, 0, "");
            if (!entry.isEmpty()) {
                openLink(entry);
                if (view.entry() != null) view = new View(null, view.entry(), page, "");
            }
            resetScroll();
        } catch (IOException | RuntimeException failure) {
            TouhouLittleMaid.LOGGER.warn("Unable to reload book", failure);
        }
    }

    private void control(int u, int v, int x, int y, int w, int h, String label, Runnable action) {
        boolean hovered = hovered(x, y, w, h);
        atlas(x, y, hovered ? u + w : u, v, w, h);
        click(x, y, w, h, List.of(label), action);
    }

    private void entryRow(String title, String icon, int x, int y, String description, Runnable action) {
        String name = localize(title);
        if (hovered(x, y, PAGE_WIDTH, 19)) {
            drawRect(x, y, x + PAGE_WIDTH, y + 19, 0x247E553A);
        }
        List<ItemStack> stacks = pages.items(icon);
        if (!stacks.isEmpty()) {
            drawItem(stacks.get(0), x + 1, y + 1);
        } else if (icon.endsWith(".png")) {
            mc.getTextureManager()
                .bindTexture(new ResourceLocation(icon));
            GL11.glColor4f(1, 1, 1, 1);
            func_152125_a(x + 1, y + 1, 0, 0, 16, 16, 16, 16, 16, 16);
        }
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(name, PAGE_WIDTH - 22), x + 22, y + 6, TEXT_COLOR);
        List<String> details = new ArrayList<>();
        details.add(name);
        details.addAll(fontRendererObj.listFormattedStringToWidth(description, 155));
        click(x, y, PAGE_WIDTH, 19, details, action);
    }

    public void heading(String title, int x, int y) {
        String shown = fontRendererObj.trimStringToWidth(title, PAGE_WIDTH);
        fontRendererObj.drawString(
            shown,
            x + (PAGE_WIDTH - fontRendererObj.getStringWidth(shown)) / 2,
            y,
            color("header_color", TEXT_COLOR));
    }

    public void body(String text, int x, int y) {
        if (text.isEmpty()) return;
        String mode = book == null ? "SCROLL"
            : BookContents.text(book.metadata(), "text_overflow_mode")
                .toUpperCase(Locale.ROOT);
        int available = Math.max(0, top + 160 - y);
        if (available == 0 && !mode.equals("OVERFLOW")) return;
        int side = x < left + WIDTH / 2 ? 0 : 1;
        int layoutWidth = PAGE_WIDTH;
        List<Line> lines = layout(text, layoutWidth);
        float scale = 1;
        if (mode.equals("RESIZE")) {
            while (lines.size() * LINE_HEIGHT * scale > available && layoutWidth < 4096) {
                layoutWidth += 16;
                scale = (float) PAGE_WIDTH / layoutWidth;
                lines = layout(text, layoutWidth);
            }
        }
        int visible = mode.equals("OVERFLOW") ? lines.size() : Math.max(1, (int) (available / (LINE_HEIGHT * scale)));
        boolean scrolling = !mode.equals("TRUNCATE") && !mode.equals("RESIZE") && !mode.equals("OVERFLOW");
        scrollLimit[side] = scrolling ? Math.max(0, lines.size() - visible) : 0;
        int start = scrolling ? Math.min(scroll[side], scrollLimit[side]) : 0;
        if (scrollLimit[side] > 0) {
            int height = visible * LINE_HEIGHT;
            int thumb = Math.max(4, height * visible / lines.size());
            int offset = (height - thumb) * start / scrollLimit[side];
            int bar = x + PAGE_WIDTH + 2;
            drawRect(bar, y, bar + 2, y + height, 0x207E553A);
            drawRect(bar, y + offset, bar + 2, y + offset + thumb, 0x807E553A);
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, 0);
            GL11.glScalef(scale, scale, 1);
            for (int line = 0; line < visible && start + line < lines.size(); line++) {
                int rowY = line * LINE_HEIGHT;
                for (Span span : lines.get(start + line)
                    .spans()) {
                    int hitX = x + Math.round(span.x() * scale);
                    int hitY = y + Math.round(rowY * scale);
                    int hitWidth = Math.max(1, Math.round(span.width() * scale));
                    int hitHeight = Math.max(1, Math.round(LINE_HEIGHT * scale));
                    int ink = span.color() == TEXT_COLOR ? color("text_color", TEXT_COLOR) : span.color();
                    if (span.link() != null)
                        ink = color(hovered(hitX, hitY, hitWidth, hitHeight) ? "link_hover_color" : "link_color", ink);
                    fontRendererObj.drawString(span.text(), span.x(), rowY, ink);
                    if (span.link() != null) {
                        String link = span.link();
                        Runnable action = isWebLink(link) ? () -> confirmLink(link) : () -> openLink(link);
                        click(hitX, hitY, hitWidth, hitHeight, List.of(), action);
                        drawHorizontalLine(span.x(), span.x() + span.width() - 1, rowY + 8, 0xFF000000 | ink);
                    }
                    if (!span.tooltip()
                        .isEmpty() && hovered(hitX, hitY, hitWidth, hitHeight)) tooltip = span.tooltip();
                    if (span.command() != null) click(
                        hitX,
                        hitY,
                        hitWidth,
                        hitHeight,
                        List.of(span.command()),
                        () -> mc.thePlayer.sendChatMessage(span.command()));
                }
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private List<Line> layout(String text, int width) {
        return textLayouts.computeIfAbsent(width + ":" + text, key -> {
            try {
                return BookTextParser.layout(text, fontRendererObj, width, macros());
            } catch (RuntimeException failure) {
                TouhouLittleMaid.LOGGER.warn("Unable to render book text", failure);
                return BookTextParser.layout("[ERROR]", fontRendererObj, width);
            }
        });
    }

    public void drawItem(ItemStack stack, int x, int y) {
        RenderHelper.enableGUIStandardItemLighting();
        try {
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        } finally {
            RenderHelper.disableStandardItemLighting();
        }
    }

    public void slot(ItemStack stack, int x, int y) {
        drawRect(x, y, x + 18, y + 18, 0x356C4E2D);
        if (stack != null) {
            drawItem(stack, x + 1, y + 1);
            if (hovered(x, y, 18, 18)) {
                tooltip = stack.getTooltip(mc.thePlayer, false);
            }
            if (book != null) {
                var mapping = book.recipeMapping(stack);
                if (mapping != null) click(x, y, 18, 18, List.of(ui("recipe_link")), () -> {
                    openLink(
                        mapping.entry()
                            .toString());
                    if (view.entry() != null) {
                        view = new View(null, view.entry(), Math.max(0, mapping.page() / 2), "");
                        resetScroll();
                        remember();
                    }
                });
            }
        }
    }

    public void click(int x, int y, int w, int h, List<String> help, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
        if (!help.isEmpty() && hovered(x, y, w, h)) {
            tooltip = help;
        }
    }

    public boolean hovered(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void atlas(int x, int y, int u, int v, int w, int h) {
        mc.getTextureManager()
            .bindTexture(bookTexture());
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        func_146110_a(x, y, u, v, w, h, 512, 256);
        GL11.glDisable(GL11.GL_BLEND);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (editing) editor.mouseClicked(x, y, button);
        if (isSearchView()) {
            search.mouseClicked(x, y, button);
        }
        if (button == 0) {
            for (Hit hit : hits) {
                if (x >= hit.x() && x < hit.x() + hit.width() && y >= hit.y() && y < hit.y() + hit.height()) {
                    hit.action()
                        .run();
                    return;
                }
            }
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (x >= left + 15 && x < left + WIDTH - 15 && y >= top + 25 && y < top + 160) {
            int side = x < left + WIDTH / 2 ? 0 : 1;
            scroll[side] = Math.clamp(scroll[side] - Integer.signum(wheel) * 3, 0, scrollLimit[side]);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            if (editing) {
                editing = false;
                return;
            }
            back();
            return;
        }
        if (editing && editor.textboxKeyTyped(c, key)) {
            editorText = editor.getText();
            textLayouts.clear();
            resetScroll();
            return;
        }
        if (isSearchView() && search.textboxKeyTyped(c, key)) {
            String query = search.getText()
                .toLowerCase(Locale.ROOT);
            if (!query.equals(view.query())) {
                view = new View(view.category(), null, 0, query);
                hits.clear();
            }
            return;
        }
        if (key == Keyboard.KEY_BACK) {
            back();
            return;
        }
        if (key == Keyboard.KEY_NEXT || key == Keyboard.KEY_RIGHT) {
            changePage(1);
            return;
        }
        if (key == Keyboard.KEY_PRIOR || key == Keyboard.KEY_LEFT) {
            changePage(-1);
            return;
        }
        if (key == Keyboard.KEY_HOME) {
            navigate(new View(null, null, 0, ""));
            return;
        }
        super.keyTyped(c, key);
    }

    private boolean isSearchView() {
        return ALL.equals(view.category());
    }

    private void navigate(View target) {
        playSound("flip_sound", "touhou_little_maid:patchouli.book_flip");
        history.push(view);
        show(target);
    }

    private void back() {
        if (history.isEmpty()) {
            mc.displayGuiScreen(null);
        } else {
            show(history.pop());
        }
    }

    private void changePage(int delta) {
        playSound("flip_sound", "touhou_little_maid:patchouli.book_flip");
        view = new View(
            view.category(),
            view.entry(),
            Math.clamp(view.page() + delta, 0, Math.max(0, pageCount - 1)),
            view.query());
        resetScroll();
        remember();
    }

    private void show(View target) {
        view = target;
        resetScroll();
        if (search != null) {
            search.setText(view.query());
            search.setFocused(false);
        }
        if (book != null && view.entry() != null) BookData.visit(
            book.id(),
            view.entry()
                .id());
        remember();
    }

    private void resetScroll() {
        scroll[0] = 0;
        scroll[1] = 0;
        hits.clear();
    }

    public void openLink(String address) {
        if (book == null) return;
        String[] link = address.split("#", 2);
        String id = link[0].substring(link[0].indexOf(':') + 1);
        for (Entry entry : book.entries()) {
            if (entry.id()
                .equals(id)) {
                if (!BookProgress.unlocked(book, entry)) return;
                List<JsonObject> visible = BookProgress.visiblePages(book, entry);
                int page = 0;
                if (link.length == 2) for (int i = 0; i < visible.size(); i++) {
                    if (link[1].equals(BookContents.text(visible.get(i), "anchor"))) {
                        page = i / 2;
                        break;
                    }
                }
                navigate(new View(null, entry, page, ""));
                return;
            }
        }
        for (Category category : book.categories()) {
            if (category.id()
                .equals(id)) {
                navigate(new View(id, null, 0, ""));
                return;
            }
        }
    }

    private static boolean isWebLink(String address) {
        return address.startsWith("https://") || address.startsWith("http://");
    }

    public void confirmLink(String address) {
        if (!isWebLink(address) || !mc.gameSettings.chatLinks) {
            return;
        }
        mc.displayGuiScreen(new GuiConfirmOpenLink((accepted, id) -> {
            if (accepted) {
                try {
                    Desktop.getDesktop()
                        .browse(URI.create(address));
                } catch (IOException | RuntimeException e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to open guide link {}", address, e);
                }
            }
            mc.displayGuiScreen(this);
        }, address, 0, false));
    }

    public static String translate(String key) {
        return key.isEmpty() ? key : StatCollector.translateToLocal(key);
    }

    public static String ui(String key) {
        return translate(UI + key);
    }

    private void toolbar(String icon, String help, int x, int y, int width, Runnable action) {
        drawRect(x, y, x + width, y + 12, hovered(x, y, width, 12) ? 0x607E553A : 0x247E553A);
        fontRendererObj.drawString(icon, x + 3, y + 2, TEXT_COLOR);
        click(x, y, width, 12, List.of(ui(help)), action);
    }

    public void button(String label, int x, int y, int width, Runnable action) {
        drawRect(x, y, x + width, y + 12, hovered(x, y, width, 12) ? 0x607E553A : 0x247E553A);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(label, width - 2), x + 1, y + 2, TEXT_COLOR);
        click(x, y, width, 12, List.of(label), action);
    }

    public String entryId() {
        return view.entry() == null ? ""
            : view.entry()
                .id();
    }

    private void remember() {
        if (book != null && view.entry() != null && !editing) BookData.remember(
            book.id(),
            view.entry()
                .id(),
            view.page());
    }

    public String localize(String text) {
        boolean translate = book == null || !book.metadata()
            .has("i18n") || BookContents.bool(book.metadata(), "i18n");
        return translate ? translate(text) : text;
    }

    private Map<String, String> macros() {
        Map<String, String> result = new java.util.LinkedHashMap<>();
        result.put("$(list", "$(li");
        result.put("/$", "$()");
        result.put("<br>", "$(br)");
        result.put("$(item)", "$(#b0b)");
        result.put("$(thing)", "$(#490)");
        if (book != null && book.metadata()
            .has("macros")
            && book.metadata()
                .get("macros")
                .isJsonObject()) {
            for (var entry : book.metadata()
                .getAsJsonObject("macros")
                .entrySet()) {
                if (entry.getValue()
                    .isJsonPrimitive())
                    result.put(
                        entry.getKey(),
                        entry.getValue()
                            .getAsString());
            }
        }
        return result;
    }

    public int color(String key, int fallback) {
        if (book == null || !book.metadata()
            .has(key)) return fallback;
        try {
            String value = book.metadata()
                .get(key)
                .getAsString()
                .replace("#", "")
                .replace("0x", "");
            return Integer.parseUnsignedInt(value, 16);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private ResourceLocation bookTexture() {
        if (book == null) return TEXTURE;
        String path = BookContents.text(book.metadata(), "book_texture");
        if (path.isEmpty()) return TEXTURE;
        if (path.matches("patchouli:textures/gui/book_(brown|blue|cyan|gray|green|purple|red)\\.png")) {
            return new ResourceLocation(
                TouhouLittleMaid.MOD_ID,
                "textures/gui/patchouli/" + path.substring(path.lastIndexOf('/') + 1));
        }
        return new ResourceLocation(path);
    }

    private void playSound(String key, String fallback) {
        if (book == null) return;
        String id = BookContents.text(book.metadata(), key);
        if (id.isEmpty()) id = fallback;
        if (id.startsWith("patchouli:book_")) id = "touhou_little_maid:patchouli." + id.substring(10);
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(net.minecraft.client.audio.PositionedSoundRecord.func_147674_a(new ResourceLocation(id), 1));
    }

    public void resourceReload() {
        reload();
    }

    private record View(String category, Entry entry, int page, String query) {}

    private record Hit(int x, int y, int width, int height, Runnable action) {}
}
