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
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Category;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Entry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.Line;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.Span;

// PORT: Patchouli GuiBook, GuiBookLanding, GuiBookEntryList and GuiBookEntry.
// Keep the book atlas and two-page layout, drawing and dispatching through 1.7.10 GuiScreen.
public final class GuiBook extends GuiScreen {

    static final int PAGE_WIDTH = 116;
    static final int TEXT_COLOR = 0x392C25;
    private static final int WIDTH = 272;
    private static final int HEIGHT = 180;
    private static final int LINE_HEIGHT = 10;
    private static final int ENTRIES_PER_PAGE = 5;
    private static final String TASK_ENTRY = "maid/maid_task";
    private static final String UI = "gui.touhou_little_maid.guide.";
    private static final String ALL = "";
    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/patchouli/book_brown.png");

    private final Deque<View> history = new ArrayDeque<>();
    private final Map<String, List<Line>> textLayouts = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final int[] scroll = new int[2];
    private final int[] scrollLimit = new int[2];
    private final BookContents book;
    private final BookPages pages = new BookPages(this);
    private View view = new View(null, null, 0, "");
    private GuiTextField search;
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
        Minecraft minecraft = Minecraft.getMinecraft();
        BookContents contents = null;
        try {
            contents = BookContents.load(minecraft.getResourceManager());
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to load Memorizable Gensokyo", e);
        }
        // A regular Screen cannot safely resume a live GuiContainer after the server closes its window.
        if (minecraft.currentScreen instanceof net.minecraft.client.gui.inventory.GuiContainer
            && minecraft.thePlayer != null) {
            minecraft.thePlayer.closeScreen();
        }
        minecraft.displayGuiScreen(new GuiBook(contents, taskGuide));
    }

    @Override
    public void initGui() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        textLayouts.clear();
        search = new GuiTextField(fontRendererObj, left + 15, top + 33, PAGE_WIDTH, 14);
        search.setMaxStringLength(48);
        search.setText(view.query());
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        if (search != null) {
            search.setFocused(false);
        }
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        search.updateCursorCounter();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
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
        heading(translate(book.name()), x, top + 17);
        drawItem(new ItemStack(ModItems.MEMORIZABLE_GENSOKYO), x + 50, top + 36);
        body(translate(book.landingText()), x, top + 63);
        int right = left + 141;
        heading(ui("contents"), right, top + 17);
        int y = top + 36;
        for (Category category : book.categories()) {
            entryRow(
                category.name(),
                category.icon(),
                right,
                y,
                translate(category.description()),
                () -> navigate(new View(category.id(), null, 0, "")));
            y += 24;
        }
        entryRow(UI + "index", "minecraft:writable_book", right, y, "", () -> navigate(new View(ALL, null, 0, "")));
        footer(1);
    }

    private void renderIndex() {
        boolean fullIndex = ALL.equals(view.category());
        List<Entry> entries = book.entries()
            .stream()
            .filter(
                entry -> fullIndex || entry.category()
                    .equals(view.category()))
            .filter(
                entry -> translate(entry.name()).toLowerCase(Locale.ROOT)
                    .contains(view.query()))
            .toList();
        Category category = book.categories()
            .stream()
            .filter(
                c -> c.id()
                    .equals(view.category()))
            .findFirst()
            .orElse(null);
        heading(category == null ? ui("index") : translate(category.name()), left + 15, top + 17);
        if (fullIndex) {
            search.drawTextBox();
            if (search.getText()
                .isEmpty() && !search.isFocused()) {
                fontRendererObj.drawString(ui("search"), left + 19, top + 36, 0xB0A69B);
            }
        } else if (category != null) {
            fontRendererObj.drawString(
                fontRendererObj.trimStringToWidth(translate(category.description()), PAGE_WIDTH),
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
            entryRow(entry.name(), entry.icon(), x, y, "", () -> navigate(new View(null, entry, 0, "")));
        }
        footer(Math.max(1, (entries.size() + 2 * ENTRIES_PER_PAGE - 1) / (2 * ENTRIES_PER_PAGE)));
    }

    private void renderEntry() {
        Entry entry = view.entry();
        int firstPage = view.page() * 2;
        heading(translate(entry.name()), left + 15, top + 17);
        for (int i = 0; i < 2 && firstPage + i < entry.pages()
            .size(); i++) {
            pages.draw(
                entry.pages()
                    .get(firstPage + i),
                left + (i == 0 ? 15 : 141),
                top + 34);
        }
        footer(
            (entry.pages()
                .size() + 1) / 2);
    }

    private void footer(int count) {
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
    }

    private void control(int u, int v, int x, int y, int w, int h, String label, Runnable action) {
        boolean hovered = hovered(x, y, w, h);
        atlas(x, y, hovered ? u + w : u, v, w, h);
        click(x, y, w, h, List.of(label), action);
    }

    private void entryRow(String title, String icon, int x, int y, String description, Runnable action) {
        String name = translate(title);
        if (hovered(x, y, PAGE_WIDTH, 19)) {
            drawRect(x, y, x + PAGE_WIDTH, y + 19, 0x247E553A);
        }
        List<ItemStack> stacks = pages.items(icon);
        if (!stacks.isEmpty()) {
            drawItem(stacks.get(0), x + 1, y + 1);
        }
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(name, PAGE_WIDTH - 22), x + 22, y + 6, TEXT_COLOR);
        List<String> details = new ArrayList<>();
        details.add(name);
        details.addAll(fontRendererObj.listFormattedStringToWidth(description, 155));
        click(x, y, PAGE_WIDTH, 19, details, action);
    }

    void heading(String title, int x, int y) {
        String shown = fontRendererObj.trimStringToWidth(title, PAGE_WIDTH);
        fontRendererObj.drawString(shown, x + (PAGE_WIDTH - fontRendererObj.getStringWidth(shown)) / 2, y, TEXT_COLOR);
    }

    void body(String text, int x, int y) {
        if (text.isEmpty()) {
            return;
        }
        int side = x < left + WIDTH / 2 ? 0 : 1;
        List<Line> lines = textLayouts
            .computeIfAbsent(text, key -> BookTextParser.layout(key, fontRendererObj, PAGE_WIDTH));
        int visible = Math.max(1, (top + 160 - y) / LINE_HEIGHT);
        scrollLimit[side] = Math.max(0, lines.size() - visible);
        int start = Math.min(scroll[side], scrollLimit[side]);
        if (scrollLimit[side] > 0) {
            int height = visible * LINE_HEIGHT;
            int thumb = Math.max(4, height * visible / lines.size());
            int offset = (height - thumb) * start / scrollLimit[side];
            int bar = x + PAGE_WIDTH + 2;
            drawRect(bar, y, bar + 2, y + height, 0x207E553A);
            drawRect(bar, y + offset, bar + 2, y + offset + thumb, 0x807E553A);
        }
        for (int line = 0; line < visible && start + line < lines.size(); line++) {
            int rowY = y + line * LINE_HEIGHT;
            for (Span span : lines.get(start + line)
                .spans()) {
                int spanX = x + span.x();
                fontRendererObj.drawString(span.text(), spanX, rowY, span.color());
                if (span.link() != null) {
                    String link = span.link();
                    Runnable action = isWebLink(link) ? () -> confirmLink(link) : () -> openLink(link);
                    click(spanX, rowY, span.width(), LINE_HEIGHT, List.of(), action);
                    drawHorizontalLine(spanX, spanX + span.width() - 1, rowY + 8, 0xFF000000 | span.color());
                }
            }
        }
    }

    void drawItem(ItemStack stack, int x, int y) {
        RenderHelper.enableGUIStandardItemLighting();
        try {
            itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
            itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        } finally {
            RenderHelper.disableStandardItemLighting();
        }
    }

    void slot(ItemStack stack, int x, int y) {
        drawRect(x, y, x + 18, y + 18, 0x356C4E2D);
        if (stack != null) {
            drawItem(stack, x + 1, y + 1);
            if (hovered(x, y, 18, 18)) {
                tooltip = stack.getTooltip(mc.thePlayer, false);
            }
        }
    }

    void click(int x, int y, int w, int h, List<String> help, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
        if (!help.isEmpty() && hovered(x, y, w, h)) {
            tooltip = help;
        }
    }

    boolean hovered(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void atlas(int x, int y, int u, int v, int w, int h) {
        mc.getTextureManager()
            .bindTexture(TEXTURE);
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        func_146110_a(x, y, u, v, w, h, 512, 256);
        GL11.glDisable(GL11.GL_BLEND);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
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
            back();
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
        super.keyTyped(c, key);
    }

    private boolean isSearchView() {
        return ALL.equals(view.category());
    }

    private void navigate(View target) {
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
        view = new View(view.category(), view.entry(), view.page() + delta, view.query());
        resetScroll();
    }

    private void show(View target) {
        view = target;
        resetScroll();
        if (search != null) {
            search.setText(view.query());
            search.setFocused(false);
        }
    }

    private void resetScroll() {
        scroll[0] = 0;
        scroll[1] = 0;
        hits.clear();
    }

    private void openLink(String address) {
        String[] link = address.split("#", 2);
        String id = link[0].substring(link[0].indexOf(':') + 1);
        for (Entry entry : book.entries()) {
            if (entry.id()
                .equals(id)) {
                int page = link.length == 2 ? entry.pageForAnchor(link[1]) / 2 : 0;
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

    void confirmLink(String address) {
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

    static String translate(String key) {
        return key.isEmpty() ? key : StatCollector.translateToLocal(key);
    }

    static String ui(String key) {
        return translate(UI + key);
    }

    private record View(String category, Entry entry, int page, String query) {}

    private record Hit(int x, int y, int width, int height, Runnable action) {}
}
