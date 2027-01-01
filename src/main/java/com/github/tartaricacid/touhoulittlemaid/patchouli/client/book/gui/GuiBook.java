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
import net.minecraft.client.gui.ScaledResolution;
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
// Adapted from Vazkii and contributors' Patchouli; CC BY-NC-SA 3.0, see LICENSE-PATCHOULI.
public final class GuiBook extends GuiScreen {

    public static final int PAGE_WIDTH = 116;
    public static final int TEXT_COLOR = 0x000000;
    public static final int PAGE_HEIGHT = 156;
    public static final int TOP_PADDING = 18;
    private static final int WIDTH = 272;
    private static final int HEIGHT = 180;
    private static final int LINE_HEIGHT = 9;
    private static final int ENTRIES_PER_PAGE = 13;
    private static final int FIRST_PAGE_ENTRIES = 11;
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
    private final Map<String, Float> hoverTimes = new HashMap<>();
    private List<Entry> visibleEntries = List.of();
    private final int[] scroll = new int[2];
    private final int[] scrollLimit = new int[2];
    private BookContents book;
    private BookPages pages = new BookPages(this);
    private View view = new View(null, null, 0, "");
    private GuiTextField search;
    private GuiTextField editor;
    private static String editorText = "";
    private static ResourceLocation projectedBook;
    private static View projectedView;
    private static long lastFlipSound;
    private boolean editing;
    private boolean mockHeader;
    private int pageCount = 1;
    private int left;
    private int top;
    private int mouseX;
    private int mouseY;
    private float scaleFactor = 1;
    private int maxScale;
    private long lastFrameTime;
    private float frameDelta;
    private int bookTicks;
    private float framePartial;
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
        int nativeScale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        maxScale = calculateScale(0);
        int requested = book == null ? 0 : Math.min(BookData.guiScale(book.id()), maxScale);
        int actual = requested == 0 ? nativeScale : calculateScale(requested);
        scaleFactor = (float) actual / nativeScale;
        width = (int) Math.ceil((double) mc.displayWidth / actual);
        height = (int) Math.ceil((double) mc.displayHeight / actual);
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        textLayouts.clear();
        search = new GuiTextField(fontRendererObj, left + 160, top + 170, 90, 12);
        search.setMaxStringLength(32);
        search.setText(view.query());
        search.setEnableBackgroundDrawing(false);
        search.setCanLoseFocus(false);
        search.setFocused(isSearchView());
        editor = new GuiTextField(fontRendererObj, left + 10, top + 140, PAGE_WIDTH, 20);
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
        if (!isShiftKeyDown()) bookTicks++;
    }

    public float ticksInBook() {
        return bookTicks + (isShiftKeyDown() ? 0 : framePartial);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return book != null && BookContents.bool(book.metadata(), "pause_game");
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        framePartial = partialTicks;
        this.mouseX = (int) (mouseX / scaleFactor);
        this.mouseY = (int) (mouseY / scaleFactor);
        long now = Minecraft.getSystemTime();
        frameDelta = lastFrameTime == 0 ? 0 : Math.min(5, (now - lastFrameTime) / 50F);
        lastFrameTime = now;
        tooltip = null;
        hits.clear();
        scrollLimit[0] = 0;
        scrollLimit[1] = 0;
        GL11.glPushMatrix();
        GL11.glScalef(scaleFactor, scaleFactor, 1);
        try {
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
                drawHoveringText(tooltip, this.mouseX, this.mouseY, fontRendererObj);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderLanding() {
        atlas(left - 8, top + 12, 0, 180, 140, 31);
        fontRendererObj.drawString(localize(book.name()), left + 13, top + 16, color("nameplate_color", 0xFFDD00));
        fontRendererObj.drawString(
            BookRegistry.subtitle(book.metadata()),
            left + 24,
            top + 24,
            color("nameplate_color", 0xFFDD00));
        boolean progress = showProgress();
        int toolsY = top + HEIGHT - (progress ? 62 : 25);
        // PORT: legacy font metrics can wrap the unchanged upstream text into the fixed controls.
        body(localize(book.landingText()), left + 15, top + TOP_PADDING + 25, toolsY - 3);
        if (BookContents.bool(book.metadata(), "pamphlet")) {
            visibleEntries = book.entries()
                .stream()
                .filter(entry -> BookProgress.visible(book, entry))
                .sorted(entryComparator())
                .toList();
            for (int i = 0; i < Math.min(FIRST_PAGE_ENTRIES, visibleEntries.size()); i++)
                entryButton(visibleEntries.get(i), left + 141, top + TOP_PADDING + i * 11);
        } else {
            List<Category> categories = book.categories()
                .stream()
                .filter(
                    category -> category.parent()
                        .isEmpty() && BookProgress.visible(book, category))
                .sorted(categoryComparator())
                .toList();
            heading(lexicon("categories"), left + 141, top + TOP_PADDING);
            separator(left + 141, top + TOP_PADDING + 12);
            int i = 0;
            for (Category category : categories) {
                categoryButton(category, left + 151 + i % 4 * 24, top + TOP_PADDING + 25 + i / 4 * 24);
                i++;
            }
            categoryIcon(
                bookIcon(),
                lexicon("index"),
                left + 151 + i % 4 * 24,
                top + TOP_PADDING + 25 + i / 4 * 24,
                false,
                false,
                () -> navigate(new View(ALL, null, 0, "")));
            if (i < 16) separator(left + 141, top + TOP_PADDING + 37 + 24 * (i / 4 + 1));
        }
        int x = left + (progress ? 20 : 25), y = toolsY;
        if (maxScale > 2) {
            control(
                330,
                9,
                x,
                y,
                11,
                11,
                List.of(
                    lexicon("button.resize"),
                    lexicon("button.resize.size" + Math.min(5, BookData.guiScale(book.id())))),
                this::resizeBook);
            x += 15;
        }
        control(330, 31, x, y, 11, 11, lexicon("button.history"), () -> navigate(new View(RECENT, null, 0, "")));
        x += 15;
        if (!BookContents.text(book.metadata(), "advancements_tab")
            .isEmpty()) {
            control(
                330,
                20,
                x,
                y,
                11,
                11,
                lexicon("button.advancements"),
                () -> mc.displayGuiScreen(
                    new net.minecraft.client.gui.achievement.GuiAchievements(this, mc.thePlayer.getStatFileWriter())));
            x += 15;
        }
        if (mc.thePlayer != null && mc.thePlayer.capabilities.isCreativeMode)
            control(308, 9, x, y, 11, 11, List.of(lexicon("button.editor"), lexicon("button.editor.info")), () -> {
                if (isShiftKeyDown()) reload();
                else {
                    history.push(view);
                    editing = true;
                    editor.setFocused(false);
                    resetScroll();
                }
            });
        renderProgress(entry -> true);
        footer(1);
    }

    private void renderIndex() {
        boolean fullIndex = ALL.equals(view.category());
        boolean bookmarked = BOOKMARKS.equals(view.category());
        boolean recent = RECENT.equals(view.category());
        Category category = category(view.category());
        boolean hasDirectEntries = category == null || book.entries()
            .stream()
            .anyMatch(
                entry -> entry.category()
                    .equals(category.id()) && BookProgress.allowed(entry.data()));
        visibleEntries = book.entries()
            .stream()
            .filter(entry -> BookProgress.visible(book, entry))
            .filter(
                entry -> fullIndex || bookmarked && BookData.contains(book.id(), "bookmarks", entry.id())
                    || recent && BookData.contains(book.id(), "history", entry.id())
                        && BookProgress.unlocked(book, entry)
                    || entry.category()
                        .equals(view.category()))
            .filter(
                entry -> pages.isFoundByQuery(
                    entry,
                    view.query()
                        .toLowerCase(Locale.ROOT)))
            .sorted(entryComparator())
            .toList();
        if (recent) {
            List<String> order = new ArrayList<>(BookData.values(book.id(), "history"));
            visibleEntries = visibleEntries.stream()
                .sorted(java.util.Comparator.comparingInt(entry -> order.indexOf(entry.id())))
                .limit(ENTRIES_PER_PAGE)
                .toList();
        }
        int count = 1 + Math.max(0, (visibleEntries.size() - FIRST_PAGE_ENTRIES + 25) / 26);
        if (view.page() >= count) view = new View(view.category(), null, count - 1, view.query());
        if (view.page() == 0) {
            heading(
                category == null ? bookmarked ? ui("bookmarks") : lexicon(recent ? "history" : "index")
                    : localize(category.name()),
                left + 15,
                top + TOP_PADDING);
            List<Category> children = category == null ? List.of()
                : book.categories()
                    .stream()
                    .filter(
                        child -> child.parent()
                            .equals(category.id()) && BookProgress.visible(book, child))
                    .sorted(categoryComparator())
                    .toList();
            heading(
                lexicon(!hasDirectEntries && !children.isEmpty() ? "categories" : "chapters"),
                left + 141,
                top + TOP_PADDING);
            separator(left + 15, top + TOP_PADDING + 12);
            separator(left + 141, top + TOP_PADDING + 12);
            body(
                category == null ? lexicon(recent ? "history.info" : "index.info") : localize(category.description()),
                left + 15,
                top + TOP_PADDING + 22,
                top + (showProgress() && !recent && !bookmarked ? 132 : PAGE_HEIGHT));
            for (int i = 0; i < Math.min(FIRST_PAGE_ENTRIES, visibleEntries.size()); i++)
                entryButton(visibleEntries.get(i), left + 141, top + TOP_PADDING + 20 + i * 11);
            boolean rightFree = !hasDirectEntries;
            for (int i = 0; i < children.size(); i++) {
                int x = left + (rightFree ? 151 : 25) + i % 4 * 24;
                int y = top
                    + (rightFree ? TOP_PADDING + 25
                        : TOP_PADDING + PAGE_HEIGHT
                            - children.size() / 4 * 20
                            - (BookProgress.advancementsEnabled(book) ? 64 : 38))
                    + i / 4 * (rightFree ? 24 : 20);
                categoryButton(children.get(i), x, y);
            }
            if (rightFree && !children.isEmpty())
                separator(left + 141, top + TOP_PADDING + 37 + 24 * ((children.size() - 1) / 4 + 1));
            if (!recent && !bookmarked) renderProgress(
                entry -> category == null || entry.category()
                    .equals(category.id()));
            if (visibleEntries.isEmpty() && (children.isEmpty() || !view.query()
                .isEmpty())) {
                heading(
                    lexicon(
                        view.query()
                            .isEmpty() ? "no_entries" : "no_results"),
                    left + 141,
                    top + 80);
                if (!view.query()
                    .isEmpty()) {
                    GL11.glPushMatrix();
                    try {
                        GL11.glTranslatef(left + 141 + PAGE_WIDTH / 2F, top + 94, 0);
                        GL11.glScalef(2, 2, 1);
                        String sad = lexicon("sad");
                        fontRendererObj.drawString(sad, -fontRendererObj.getStringWidth(sad) / 2, 0, 0x999999);
                    } finally {
                        GL11.glPopMatrix();
                    }
                }
            }
        } else {
            int start = FIRST_PAGE_ENTRIES + (view.page() - 1) * 26;
            for (int i = 0; i < 26 && start + i < visibleEntries.size(); i++)
                entryButton(visibleEntries.get(start + i), left + (i < 13 ? 15 : 141), top + TOP_PADDING + i % 13 * 11);
            if (view.page() % 2 == 1 && view.page() == count - 1 && visibleEntries.size() - start <= 13)
                pages.filler(left + 141, top + TOP_PADDING);
        }
        if (!view.query()
            .isEmpty()) {
            atlas(left + 152, top + 170, 140, 183, 99, 14);
            fontRendererObj.drawString(search.getText(), left + 167, top + 171, color("text_color", TEXT_COLOR));
        }
        footer(count);
    }

    private Category category(String id) {
        return book.categories()
            .stream()
            .filter(
                category -> category.id()
                    .equals(id))
            .findFirst()
            .orElse(null);
    }

    private void renderEntry() {
        Entry entry = view.entry();
        if (!BookProgress.unlocked(book, entry)) {
            heading(lexicon("locked"), left + 15, top + TOP_PADDING);
            footer(1);
            return;
        }
        List<JsonObject> visiblePages = BookProgress.visiblePages(book, entry);
        view = new View(null, entry, Math.min(view.page(), Math.max(0, (visiblePages.size() - 1) / 2)), "");
        int firstPage = view.page() * 2;
        for (int i = 0; i < 2 && firstPage + i < visiblePages.size(); i++)
            pages.draw(visiblePages.get(firstPage + i), left + (i == 0 ? 15 : 141), top + TOP_PADDING);
        if (firstPage + 1 >= visiblePages.size()) pages.filler(left + 141, top + TOP_PADDING);
        footer(Math.max(1, (visiblePages.size() + 1) / 2));
    }

    private void footer(int count) {
        pageCount = count;
        if (view.page() > 0)
            control(272, 10, left - 4, top + 174, 18, 10, lexicon("button.prev_page"), () -> changePage(-1));
        if (view.page() + 1 < count)
            control(272, 0, left + 258, top + 174, 18, 10, lexicon("button.next_page"), () -> changePage(1));
        if (!history.isEmpty() || editing) control(
            308,
            0,
            left + 127,
            top + 175,
            18,
            9,
            List.of(lexicon("button.back"), lexicon("button.back.info")),
            this::back);
        int y = top + TOP_PADDING;
        List<BookData.Bookmark> bookmarks = BookData.bookmarks(book.id());
        for (BookData.Bookmark bookmark : bookmarks) {
            Entry entry = book.entries()
                .stream()
                .filter(
                    candidate -> candidate.id()
                        .equals(bookmark.entry()))
                .findFirst()
                .orElse(null);
            if (entry == null || !BookProgress.unlocked(book, entry)) continue;
            int tabY = y;
            control(
                272,
                160,
                left + WIDTH,
                tabY,
                13,
                10,
                List.of(localize(entry.name()), lexicon("remove_bookmark")),
                () -> {
                    if (isShiftKeyDown()) BookData.removeBookmark(book.id(), bookmark.entry(), bookmark.page());
                    else {
                        editing = false;
                        navigate(new View(null, entry, bookmark.page(), ""));
                    }
                });
            GL11.glPushMatrix();
            try {
                GL11.glTranslatef(left + WIDTH + (hovered(left + WIDTH, tabY, 13, 10) ? 3 : 1), tabY + 1, 0);
                GL11.glScalef(0.5F, 0.5F, 1);
                drawIcon(entry.icon(), 0, 0);
                fontRendererObj.drawStringWithShadow(Integer.toString(bookmark.page() + 1), 12, 10, 0xFFFFFF);
            } finally {
                GL11.glPopMatrix();
            }
            y += 12;
        }
        if (!editing && view.entry() != null
            && bookmarks.size() < 10
            && bookmarks.stream()
                .noneMatch(
                    bookmark -> bookmark.entry()
                        .equals(
                            view.entry()
                                .id())
                        && bookmark.page() == view.page()))
            control(
                272,
                170,
                left + WIDTH,
                y,
                13,
                10,
                lexicon("add_bookmark"),
                () -> BookData.addBookmark(
                    book.id(),
                    view.entry()
                        .id(),
                    view.page()));
        if (projectedBook != null && projectedBook.equals(book.id())
            && projectedView != null
            && com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection.active()) {
            int tabY = top + TOP_PADDING + PAGE_HEIGHT - 20;
            control(272, 160, left + WIDTH, tabY, 13, 10, lexicon("multiblock_bookmark"), () -> {
                editing = false;
                navigate(projectedView);
            });
            Entry projectedEntry = projectedView.entry();
            if (projectedEntry != null) {
                GL11.glPushMatrix();
                try {
                    GL11.glTranslatef(left + WIDTH + (hovered(left + WIDTH, tabY, 13, 10) ? 3 : 1), tabY + 1, 0);
                    GL11.glScalef(0.5F, 0.5F, 1);
                    drawIcon(projectedEntry.icon(), 0, 0);
                    fontRendererObj.drawStringWithShadow(lexicon("visualize_letter"), 12, 10, 0xFFFFFF);
                } finally {
                    GL11.glPopMatrix();
                }
            }
        }
        if ((editing || view.entry() == null) && !ALL.equals(view.category())
            && !BOOKS.equals(view.category())
            && book.entries()
                .stream()
                .anyMatch(entry -> BookProgress.unlocked(book, entry) && unread(entry))) {
            int tabY = top + TOP_PADDING + PAGE_HEIGHT - 10;
            atlas(left + WIDTH, tabY, 285, 160, 13, 10);
            control(
                308,
                31,
                left + WIDTH + 1,
                tabY,
                11,
                11,
                lexicon(history.isEmpty() ? "button.mark_all_read" : "button.mark_category_read"),
                () -> {
                    for (Entry entry : book.entries()) if (BookProgress.unlocked(book, entry)
                        && (view.category() == null || belongsTo(entry.category(), view.category())))
                        BookData.set(book.id(), "read", entry.id(), true);
                });
            fontRendererObj.drawStringWithShadow("+", left + WIDTH + 1, tabY, 0x00FF01);
        }
    }

    private boolean belongsTo(String child, String ancestor) {
        for (int depth = 0; depth <= book.categories()
            .size() && !child.isEmpty(); depth++) {
            if (child.equals(ancestor)) return true;
            Category category = category(child);
            if (category == null) return false;
            child = category.parent();
        }
        return false;
    }

    public void rememberProjection() {
        projectedBook = book.id();
        projectedView = view;
    }

    private void renderEditor() {
        heading(lexicon("editor"), left + 15, top + TOP_PADDING);
        separator(left + 15, top + TOP_PADDING + 12);
        body(lexicon("editor.info"), left + 15, top + TOP_PADDING + 20);
        editor.drawTextBox();
        control(
            330,
            9,
            left + 115,
            top + 120,
            11,
            11,
            lexicon("button.toggle_mock_header"),
            () -> mockHeader = !mockHeader);
        if (mockHeader) {
            heading(lexicon("editor.mock_header"), left + 141, top + TOP_PADDING);
            separator(left + 141, top + TOP_PADDING + 12);
        }
        body(editor.getText(), left + 141, top + TOP_PADDING + (mockHeader ? 22 : -4));
        footer(1);
    }

    private void renderBooks() {
        heading(ui("books"), left + 15, top + TOP_PADDING);
        separator(left + 15, top + TOP_PADDING + 12);
        List<ResourceLocation> ids = new ArrayList<>(BookRegistry.bookIds(mc.getResourceManager()));
        int offset = view.page() * 26;
        for (int i = 0; i < 26 && offset + i < ids.size(); i++) {
            ResourceLocation id = ids.get(offset + i);
            try {
                BookContents other = BookRegistry.load(mc.getResourceManager(), id);
                entryRow(
                    other.name(),
                    "minecraft:book",
                    left + (i < 13 ? 15 : 141),
                    top + TOP_PADDING + 20 + i % 13 * 11,
                    id.toString(),
                    () -> open(id, null, 0));
            } catch (IOException | RuntimeException failure) {
                TouhouLittleMaid.LOGGER.warn("Unable to load book {}", id, failure);
            }
        }
        footer(Math.max(1, (ids.size() + 25) / 26));
    }

    private boolean showProgress() {
        return (!book.metadata()
            .has("show_progress") || BookContents.bool(book.metadata(), "show_progress"))
            && BookProgress.advancementsEnabled(book);
    }

    private void renderProgress(java.util.function.Predicate<Entry> filter) {
        if (!showProgress()) return;
        List<Entry> entries = book.entries()
            .stream()
            .filter(filter)
            .filter(entry -> BookProgress.allowed(entry.data()))
            .filter(entry -> !BookContents.bool(entry.data(), "secret"))
            .filter(entry -> {
                Category category = category(entry.category());
                return category == null || !BookContents.bool(category.data(), "secret")
                    || !BookProgress.unlocked(book, category);
            })
            .toList();
        long secrets = book.entries()
            .stream()
            .filter(filter)
            .filter(entry -> BookContents.bool(entry.data(), "secret") && BookProgress.unlocked(book, entry))
            .count();
        long unlocked = entries.stream()
            .filter(entry -> BookProgress.unlocked(book, entry))
            .count();
        int x = left + 19, y = top + 144, w = 106;
        drawRect(x, y, x + w, y + 12, 0xFF000000 | color("header_color", 0x333333));
        gradient(x + 1, y + 1, x + w - 1, y + 11, color("progress_bar_background", 0xDDDDDD));
        gradient(
            x + 1,
            y + 1,
            x + (int) (105 * unlocked / Math.max(1, entries.size())),
            y + 11,
            color("progress_bar_color", 0xFFFF55));
        fontRendererObj.drawString(lexicon("progress_meter"), x, y - 9, color("header_color", 0x333333));
        if (hovered(x, y, w, 12)) {
            List<String> lines = new ArrayList<>();
            lines.add(lexicon("progress_tooltip", unlocked, entries.size()));
            if (secrets > 0) lines.add(
                "\u00a77" + lexicon(secrets == 1 ? "progress_tooltip.secret1" : "progress_tooltip.secret", secrets));
            if (unlocked != entries.size()) lines.add("\u00a77" + lexicon("progress_tooltip.info"));
            tooltip = lines;
        }
    }

    private void gradient(int x, int y, int right, int bottom, int color) {
        if (right <= x) return;
        int dark = new java.awt.Color(color).darker()
            .getRGB();
        drawGradientRect(x, y, right, bottom, 0xFF000000 | color, dark);
    }

    public void separator(int x, int y) {
        atlasAlpha(x + 3, y, 140, 180, 110, 3, 0.8F);
    }

    private String bookIcon() {
        String icon = BookContents.text(book.metadata(), "index_icon");
        return icon.isEmpty() ? "@book" : icon;
    }

    private void categoryButton(Category category, int x, int y) {
        boolean locked = !BookProgress.unlocked(book, category);
        categoryIcon(
            category.icon(),
            localize(category.name()),
            x,
            y,
            locked,
            false,
            () -> { if (!locked) navigate(new View(category.id(), null, 0, "")); });
        if (!locked) marking(x, y, categoryState(category, 0));
    }

    private java.util.Comparator<Category> categoryComparator() {
        return java.util.Comparator
            .comparing(
                (Category category) -> BookProgress.advancementsEnabled(book) && !BookProgress.unlocked(book, category))
            .thenComparingInt(Category::order)
            .thenComparing(category -> localize(category.name()));
    }

    private int categoryState(Category category, int depth) {
        if (depth > book.categories()
            .size()) return 2;
        int state = 3;
        boolean any = false;
        for (Entry entry : book.entries()) if (entry.category()
            .equals(category.id()) && BookProgress.unlocked(book, entry)) {
                state = Math.min(state, readState(entry));
                any = true;
            }
        for (Category child : book.categories()) if (child.parent()
            .equals(category.id()) && BookProgress.allowed(child)) {
                state = Math.min(state, categoryState(child, depth + 1));
                any = true;
            }
        return any ? state : 2;
    }

    private void categoryIcon(String icon, String title, int x, int y, boolean locked, boolean unread,
        Runnable action) {
        if (locked) atlasAlpha(x + 2, y + 2, 250, 180, 16, 16, 0.7F);
        else drawIcon(icon, x + 2, y + 2);
        float time = hoverTime("category:" + x + ":" + y, hovered(x, y, 20, 20));
        atlasAlpha(x, y, x - left, y - top, 20, 20, 0.5F - time * 0.1F);
        if (!locked && unread) marking(x, y, 0);
        click(x, y, 20, 20, List.of(locked ? lexicon("locked") : title), action);
    }

    private boolean unread(Entry entry) {
        return BookProgress.unlocked(book, entry) && !BookData.contains(book.id(), "read", entry.id())
            && !BookContents.bool(entry.data(), "read_by_default");
    }

    private int readState(Entry entry) {
        if (unread(entry)) return 0;
        String turnin = BookContents.text(entry.data(), "turnin");
        if (!turnin.isEmpty() && !BookProgress.hasAchievement(turnin)) return 1;
        for (JsonObject page : entry.pages()) {
            String type = BookContents.text(page, "type");
            if (!type.equals("quest") && !type.equals("patchouli:quest")) continue;
            String trigger = BookContents.text(page, "trigger");
            if (trigger.isEmpty() ? BookData.contains(book.id(), "quests", entry.id())
                : BookProgress.hasAchievement(trigger)) return 3;
        }
        return 2;
    }

    public java.util.Comparator<Entry> entryComparator() {
        return java.util.Comparator.comparing((Entry entry) -> !BookProgress.unlocked(book, entry))
            .thenComparingInt(this::readState)
            .thenComparing(entry -> !BookContents.bool(entry.data(), "priority"))
            .thenComparingInt(Entry::order)
            .thenComparing(entry -> localize(entry.name()));
    }

    private void marking(int x, int y, int state) {
        if (state == 2) return;
        int u = state == 0 ? 140 : state == 1 ? 148 : 156;
        float alpha = state == 3 ? 1 : 0.7F + 0.3F * (float) Math.sin(Minecraft.getSystemTime() / 250.0);
        atlasAlpha(x, y, u, 197, 8, 8, alpha);
    }

    public void entryButton(Entry entry, int x, int y) {
        boolean locked = !BookProgress.unlocked(book, entry);
        String name = locked ? lexicon("locked") : localize(entry.name());
        if (!locked && BookContents.bool(entry.data(), "priority")) name = "\u00a7o" + name;
        int ink = color("text_color", TEXT_COLOR);
        if (!locked) {
            String configured = BookContents.text(entry.data(), "entry_color");
            if (!configured.isEmpty()) try {
                ink = Integer.parseUnsignedInt(configured.replace("#", ""), 16);
            } catch (NumberFormatException ignored) { /* Fall back to the book's text color. */ }
        }
        if (locked) ink = 0x77000000 | (color("text_color", TEXT_COLOR) & 0xFFFFFF);
        else if (BookContents.bool(entry.data(), "secret"))
            ink = 0xAA000000 | (color("text_color", TEXT_COLOR) & 0xFFFFFF);
        entryRow(name, locked ? "@locked" : entry.icon(), x, y, "", ink, () -> {
            if (locked) return;
            if (isShiftKeyDown()) {
                if (BookData.bookmarks(book.id())
                    .stream()
                    .anyMatch(
                        mark -> mark.entry()
                            .equals(entry.id()) && mark.page() == 0)) {
                    BookData.removeBookmark(book.id(), entry.id(), 0);
                    return;
                }
                if (BookData.bookmarks(book.id())
                    .size() < 10) {
                    BookData.addBookmark(book.id(), entry.id(), 0);
                    return;
                }
            }
            navigate(
                new View(
                    null,
                    entry,
                    BOOKMARKS.equals(view.category()) ? BookData.bookmarkPage(book.id(), entry.id()) : 0,
                    ""));
        });
        if (!locked) marking(x + PAGE_WIDTH - 5, y + 1, readState(entry));
    }

    private float hoverTime(String key, boolean hovered) {
        float value = Math.clamp(hoverTimes.getOrDefault(key, 0F) + (hovered ? frameDelta : -frameDelta), 0F, 5F);
        hoverTimes.put(key, value);
        return value;
    }

    private void drawIcon(String icon, int x, int y) {
        if (icon.equals("@book")) {
            drawItem(com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI.getBookStack(book.id()), x, y);
            return;
        }
        List<ItemStack> stacks = pages.items(icon);
        if (!stacks.isEmpty()) drawItem(stacks.get(0), x, y);
        else if (icon.endsWith(".png")) {
            mc.getTextureManager()
                .bindTexture(new ResourceLocation(icon));
            GL11.glColor4f(1, 1, 1, 1);
            func_152125_a(x, y, 0, 0, 16, 16, 16, 16, 16, 16);
        }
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
        control(u, v, x, y, w, h, List.of(label), action);
    }

    private void control(int u, int v, int x, int y, int w, int h, List<String> help, Runnable action) {
        boolean hovered = hovered(x, y, w, h);
        atlas(x, y, hovered ? u + w : u, v, w, h);
        click(x, y, w, h, help, () -> {
            playSound("flip_sound", "touhou_little_maid:patchouli.book_flip");
            action.run();
        });
    }

    private void entryRow(String title, String icon, int x, int y, String description, Runnable action) {
        entryRow(title, icon, x, y, description, color("text_color", TEXT_COLOR), action);
    }

    private void entryRow(String title, String icon, int x, int y, String description, int ink, Runnable action) {
        String name = localize(title);
        float fraction = hoverTime("entry:" + x + ":" + y, hovered(x, y, PAGE_WIDTH, 10)) / 5;
        drawRect(x, y, x + (int) (PAGE_WIDTH * fraction), y + 10, 0x22000000);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x + 1, y + 1, 0);
            GL11.glScalef(0.5F, 0.5F, 1);
            if (icon.equals("@locked")) atlasAlpha(0, 0, 250, 180, 16, 16, 0.7F);
            else drawIcon(icon, 0, 0);
        } finally {
            GL11.glPopMatrix();
        }
        fontRendererObj.drawString(name, x + 12, y, ink);
        List<String> details = new ArrayList<>();
        if (!description.isEmpty()) {
            details.add(name);
            details.addAll(fontRendererObj.listFormattedStringToWidth(description, 155));
        }
        click(x, y, PAGE_WIDTH, 10, details, action);
    }

    public void heading(String title, int x, int y) {
        fontRendererObj.drawString(
            title,
            x + (PAGE_WIDTH - fontRendererObj.getStringWidth(title)) / 2,
            y,
            color("header_color", 0x333333));
    }

    public void body(String text, int x, int y) {
        // Entry pages are translated by TOP_PADDING upstream; landing/list/writer text is book-relative.
        int pageOrigin = view.entry() != null && !editing ? TOP_PADDING : 0;
        body(text, x, y, top + pageOrigin + PAGE_HEIGHT);
    }

    private void body(String text, int x, int y, int bottom) {
        if (text.isEmpty()) return;
        String mode = book == null ? "RESIZE"
            : BookContents.text(book.metadata(), "text_overflow_mode")
                .toUpperCase(Locale.ROOT);
        if (mode.isEmpty()) mode = "RESIZE";
        int available = Math.max(0, bottom - y);
        if (available == 0 && !mode.equals("OVERFLOW")) return;
        int side = x < left + WIDTH / 2 ? 0 : 1;
        int layoutWidth = PAGE_WIDTH;
        List<Line> lines = layout(text, layoutWidth);
        float scale = 1;
        if (mode.equals("RESIZE")) {
            while (lines.size() * LINE_HEIGHT * scale > available && layoutWidth < 4096) {
                layoutWidth++;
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
                    if (span.link() != null) ink = color(
                        hovered(hitX, hitY, hitWidth, hitHeight) ? "link_hover_color" : "link_color",
                        hovered(hitX, hitY, hitWidth, hitHeight) ? 0x8800EE : 0x0000EE);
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
        if (stack != null) {
            drawItem(stack, x, y);
            if (hovered(x, y, 16, 16)) {
                tooltip = stack.getTooltip(mc.thePlayer, false);
            }
            if (book != null) {
                var mapping = book.recipeMapping(stack);
                if (mapping != null) click(x, y, 16, 16, List.of(lexicon("shift_for_recipe")), () -> {
                    if (!isShiftKeyDown()) return;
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
        atlasAlpha(x, y, u, v, w, h, 1);
    }

    private void atlasAlpha(int x, int y, int u, int v, int w, int h, float alpha) {
        mc.getTextureManager()
            .bindTexture(bookTexture());
        GL11.glColor4f(1, 1, 1, alpha);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        func_146110_a(x, y, u, v, w, h, 512, 256);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1, 1, 1, 1);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        x = (int) (x / scaleFactor);
        y = (int) (y / scaleFactor);
        if (button == 1) {
            back();
            return;
        }
        if (button == 3 || button == 4) {
            changePage(button == 3 ? -1 : 1);
            return;
        }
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
        ScaledResolution nativeResolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int rawX = Mouse.getEventX() * nativeResolution.getScaledWidth() / mc.displayWidth;
        int rawY = nativeResolution.getScaledHeight()
            - Mouse.getEventY() * nativeResolution.getScaledHeight() / mc.displayHeight
            - 1;
        int button = Mouse.getEventButton();
        if (button >= 0 && Mouse.getEventButtonState()) mouseClicked(rawX, rawY, button);
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int x = (int) (rawX / scaleFactor);
        int y = (int) (rawY / scaleFactor);
        if (book != null && BookContents.text(book.metadata(), "text_overflow_mode")
            .equalsIgnoreCase("SCROLL")
            && x >= left + 15
            && x < left + WIDTH - 15
            && y >= top + TOP_PADDING
            && y < top + TOP_PADDING + PAGE_HEIGHT) {
            int side = x < left + WIDTH / 2 ? 0 : 1;
            scroll[side] = Math.clamp(scroll[side] - Integer.signum(wheel) * 3, 0, scrollLimit[side]);
        } else {
            changePage(wheel > 0 ? -1 : 1);
        }
    }

    @Override
    protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
            return;
        }
        if (!editing && history.isEmpty() && key == mc.gameSettings.keyBindInventory.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        if (editing && editor.textboxKeyTyped(c, key)) {
            editorText = editor.getText();
            textLayouts.clear();
            resetScroll();
            return;
        }
        if (isSearchView() && key == Keyboard.KEY_RETURN && visibleEntries.size() == 1) {
            navigate(new View(null, visibleEntries.get(0), 0, ""));
            return;
        }
        if (isSearchView() && search.textboxKeyTyped(c, key)) {
            String query = search.getText();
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
            editing = false;
            history.clear();
            show(new View(null, null, 0, ""));
            return;
        }
        if (!isSearchView() && !editing && key == Keyboard.KEY_B) {
            navigate(new View(BOOKS, null, 0, ""));
            return;
        }
        if (!isSearchView() && !editing && key == Keyboard.KEY_R) {
            reload();
            return;
        }
        super.keyTyped(c, key);
    }

    private boolean isSearchView() {
        if (editing || view.entry() != null || view.category() == null || BOOKS.equals(view.category())) return false;
        Category category = category(view.category());
        return category == null || book.entries()
            .stream()
            .anyMatch(
                entry -> entry.category()
                    .equals(category.id()) && BookProgress.allowed(entry.data()));
    }

    private void navigate(View target) {
        playSound("flip_sound", "touhou_little_maid:patchouli.book_flip");
        history.push(view);
        show(target);
    }

    private void back() {
        editing = false;
        if (isShiftKeyDown()) {
            history.clear();
            show(new View(null, null, 0, ""));
        } else if (!history.isEmpty()) show(history.pop());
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
            search.setFocused(isSearchView());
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
                if (!BookProgress.unlocked(book, category)) return;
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

    public static String lexicon(String key, Object... arguments) {
        return StatCollector.translateToLocalFormatted("patchouli.gui.lexicon." + key, arguments);
    }

    private int calculateScale(int requested) {
        int limit = requested == 0 ? Integer.MAX_VALUE : requested;
        int scale = 1;
        while (scale < limit && mc.displayWidth / (scale + 1) >= 320 && mc.displayHeight / (scale + 1) >= 240) scale++;
        if (fontRendererObj.getUnicodeFlag() && scale > 1 && scale % 2 != 0) scale--;
        return scale;
    }

    private void resizeBook() {
        int scale = BookData.guiScale(book.id());
        BookData.setGuiScale(book.id(), scale >= maxScale ? 0 : Math.max(2, scale + 1));
        initGui();
        resetScroll();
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
        if (key.equals("flip_sound")) {
            long time = Minecraft.getSystemTime();
            if (time - lastFlipSound < 100) return;
            lastFlipSound = time;
        }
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
