// MIT. Real client acceptance; coordinates and atlas regions come from pinned Patchouli 1.20 sources.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.Language;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookData;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_patchouli_ui_alignment_smoke",
    name = "Patchouli upstream UI acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class PatchouliUiAlignmentSmoke {

    // GuiBook.java, GuiBookLanding.java, GuiBookEntryList.java and GuiBookWriter.java in the pinned upstream.
    private static final int BOOK_WIDTH = 272;
    private static final int BOOK_HEIGHT = 180;
    private static final int PAGE_WIDTH = 116;
    private static final int PAGE_HEIGHT = 156;
    private static final int PAGE_TOP = 18;
    private static final int LEFT_PAGE = 15;
    private static final int RIGHT_PAGE = 141;
    private static final ResourceLocation FIXTURE = new ResourceLocation("uiaudit", "manual");
    private static final ResourceLocation ATLAS = new ResourceLocation(
        "touhou_little_maid",
        "textures/gui/patchouli/book_brown.png");
    private int ticks;
    private int frames;
    private int checks;
    private boolean done;
    private BufferedImage atlas;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (ticks == 35) {
                fixtures(mc);
                mc.launchIntegratedServer(
                    "Patchouli-ui-" + System.currentTimeMillis(),
                    "Patchouli UI alignment",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            if (ticks > 12000) throw new AssertionError("client/world bootstrap timeout");
        } catch (Throwable failure) {
            failure.printStackTrace();
            finish(mc, false);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null || ++frames < 30 || mc.thePlayer.ticksExisted < 20) return;
        try {
            atlas = texture(mc, ATLAS);
            require(atlas.getWidth() == 512 && atlas.getHeight() == 256, "upstream atlas size");
            language(mc, "en_US");
            viewport(mc, 1100, 700, 1);
            verifyLanding(mc);
            verifyIndexAndInput(mc);
            verifyBookmarksAndEditor(mc);
            verifyBuiltInPages(mc, "en");
            verifyLongText(mc);
            language(mc, "zh_CN");
            verifyBuiltInPages(mc, "zh");
            language(mc, "en_US");
            verifyViewports(mc);
            verifyHistoryAndMarkRead(mc);
            mc.displayGuiScreen(null);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "native GUI rendering leaves no OpenGL error");
            System.out.println("PATCHOULI_UI_ALIGNMENT_PASS checks=" + checks);
            finish(mc, true);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("PATCHOULI_UI_ALIGNMENT_FAIL " + failure);
            finish(mc, false);
        }
    }

    private static void fixtures(Minecraft mc) throws Exception {
        Path root = mc.mcDataDir.toPath()
            .resolve("patchouli_books/uiaudit/manual");
        JsonObject metadata = metadata("UI acceptance", "Independent upstream layout fixture");
        metadata.addProperty("show_progress", true);
        JsonArray categories = new JsonArray();
        for (int i = 0; i < 7; i++) {
            String id = "c" + i;
            categories.add(new JsonPrimitive(id));
            JsonObject category = new JsonObject();
            category.addProperty("name", "Category " + i);
            category.addProperty("description", "Category description, with a second line of useful text.");
            category.addProperty(
                "icon",
                "minecraft:" + List.of("book", "apple", "diamond", "iron_ingot", "gold_ingot", "stick", "bread")
                    .get(i));
            category.addProperty("sortnum", i);
            write(root, "en_us/categories/" + id + ".json", category);
        }
        metadata.add("categories", categories);
        JsonArray entries = new JsonArray();
        for (int i = 0; i < 45; i++) {
            String id = String.format(java.util.Locale.ROOT, "e%02d", i);
            entries.add(new JsonPrimitive(id));
            JsonObject entry = entry("Chapter " + String.format(java.util.Locale.ROOT, "%02d", i), "c0", i);
            JsonArray pages = new JsonArray();
            pages.add(text("LEFT ZERO$(br)LEFT ONE$(br)LEFT TWO"));
            pages.add(text("RIGHT ZERO$(br)RIGHT ONE$(br)RIGHT TWO"));
            pages.add(text("Third page of " + id));
            pages.add(text("Fourth page of " + id));
            entry.add("pages", pages);
            write(root, "en_us/entries/" + id + ".json", entry);
        }
        metadata.add("entries", entries);
        write(root, "book.json", metadata);
        for (String mode : List.of("default", "SCROLL", "RESIZE", "TRUNCATE", "OVERFLOW")) {
            Path modeRoot = mc.mcDataDir.toPath()
                .resolve("patchouli_books/uiaudit/" + mode.toLowerCase(java.util.Locale.ROOT));
            JsonObject book = metadata("Long text " + mode, "Long text modes");
            book.addProperty("show_progress", false);
            if (!mode.equals("default")) book.addProperty("text_overflow_mode", mode);
            JsonArray names = new JsonArray();
            names.add(new JsonPrimitive("long"));
            names.add(new JsonPrimitive("target"));
            book.add("entries", names);
            write(modeRoot, "book.json", book);
            JsonObject longEntry = entry("Long text", "", 0);
            JsonArray longPages = new JsonArray();
            longPages
                .add(text("$(l:target)OPEN TARGET$(/l) " + "Readable long text wraps inside the page. ".repeat(70)));
            longEntry.add("pages", longPages);
            write(modeRoot, "en_us/entries/long.json", longEntry);
            JsonObject target = entry("Target", "", 1);
            JsonArray targetPages = new JsonArray();
            targetPages.add(text("Link target opened by a real click."));
            target.add("pages", targetPages);
            write(modeRoot, "en_us/entries/target.json", target);
        }
        BookRegistry.reload();
    }

    private void verifyLanding(Minecraft mc) throws Exception {
        BookData.remember(FIXTURE, "", 0);
        GuiBook gui = open(mc, FIXTURE, null, 0);
        Frame frame = capture(mc, gui, "en-landing-grid");
        require(gui.width == 1100 && gui.height == 700, "default book scale follows native scale one");
        require(left(gui) == (1100 - BOOK_WIDTH) / 2 && top(gui) == (700 - BOOK_HEIGHT) / 2, "272x180 centered book");
        atlasPatch(frame, 264, 5, 264, 5, 6, 160, "right edge comes from unscaled upstream atlas");
        for (int i = 0; i < 8; i++) {
            int x = RIGHT_PAGE + 10 + i % 4 * 24;
            int y = PAGE_TOP + 25 + i / 4 * 24;
            require(hit(gui, x, y, 20, 20), "four-column category hit " + i);
            require(changedPixels(frame, x + 2, y + 2, 16, 16) > 20, "category icon rendered on GPU " + i);
        }
        for (int i = 0; i < 7; i++) {
            click(gui, RIGHT_PAGE + 20 + i % 4 * 24, PAGE_TOP + 35 + i / 4 * 24);
            require(category(gui).equals("c" + i), "category grid click routes column/row " + i);
            capture(mc, gui, "en-category-" + i);
            click(gui, 136, 179);
            require(
                category(gui) == null && gui.entryId()
                    .isEmpty(),
                "back arrow restores landing " + i);
        }
    }

    private void verifyIndexAndInput(Minecraft mc) throws Exception {
        GuiBook gui = (GuiBook) mc.currentScreen;
        click(gui, RIGHT_PAGE + 20 + 3 * 24, PAGE_TOP + 35 + 24);
        require(category(gui).isEmpty(), "last category-grid icon opens complete index");
        Frame frame = capture(mc, gui, "en-index-first-11");
        require(
            page(gui) == 0 && number(field(gui, "pageCount")) == 3,
            "45 entries occupy first 11 then 26 per spread");
        directoryRows(gui, frame, RIGHT_PAGE, PAGE_TOP + 20, 11);
        require(
            directoryCount(gui, LEFT_PAGE) == 0 && directoryCount(gui, RIGHT_PAGE) == 11,
            "first spread has exactly eleven right-page rows");
        atlasPatch(frame, 258, 174, 272, 0, 18, 10, "next arrow at upstream outer position");
        click(gui, 266, 178);
        frame = capture(mc, gui, "en-index-26-rows");
        require(page(gui) == 1, "real next-arrow click changes index spread");
        directoryRows(gui, frame, LEFT_PAGE, PAGE_TOP, 13);
        directoryRows(gui, frame, RIGHT_PAGE, PAGE_TOP, 13);
        require(
            directoryCount(gui, LEFT_PAGE) == 13 && directoryCount(gui, RIGHT_PAGE) == 13,
            "later spread has thirteen rows per page");
        click(gui, RIGHT_PAGE + 40, PAGE_TOP + 12 * 11 + 4);
        require(
            gui.entryId()
                .equals("e36"),
            "thirteenth right row opens actual entry 36");
        frame = capture(mc, gui, "en-text-origin-line-height");
        // PageText places the first page's body after its header; untitled continuation starts four pixels above its
        // origin.
        for (int line = 0; line < 3; line++) {
            int leftY = PAGE_TOP + 22 + line * 9, rightY = PAGE_TOP - 4 + line * 9;
            require(
                changedPixels(frame, LEFT_PAGE, leftY, 70, 8) > 10,
                "left text baseline at nine-pixel spacing " + leftY);
            require(
                changedPixels(frame, RIGHT_PAGE, rightY, 70, 8) > 10,
                "right text baseline at nine-pixel spacing " + rightY);
        }
        click(gui, 266, 178);
        require(page(gui) == 1, "entry next arrow opens third/fourth page");
        capture(mc, gui, "en-entry-next");
        click(gui, 3, 178);
        require(page(gui) == 0, "outer left arrow returns entry spread");
        click(gui, 136, 179);
        require(category(gui).isEmpty() && page(gui) == 1, "back retains index spread");
        capture(mc, gui, "en-index-back");
        click(gui, 170, 175);
        GuiTextField search = (GuiTextField) field(gui, "search");
        require(search.isFocused(), "bottom search field accepts real mouse focus");
        type(gui, "Chapter 03");
        frame = capture(mc, gui, "en-index-search");
        require(
            search.getText()
                .equals("Chapter 03") && page(gui) == 0,
            "typing filters search and resets spread: text=" + search.getText()
                + " page="
                + page(gui)
                + " focused="
                + search.isFocused()
                + " view="
                + field(gui, "view")
                + " searchView="
                + method(gui, "isSearchView"));
        require(directoryCount(gui, RIGHT_PAGE) == 1, "search keeps one actual directory row");
        click(gui, RIGHT_PAGE + 40, PAGE_TOP + 24);
        require(
            gui.entryId()
                .equals("e03"),
            "filtered row click opens matched chapter");
        click(gui, 136, 179);
        capture(mc, gui, "en-index-search-back");
        require(
            ((GuiTextField) field(gui, "search")).getText()
                .equalsIgnoreCase("chapter 03"),
            "search query survives history navigation");
    }

    private void verifyBookmarksAndEditor(Minecraft mc) throws Exception {
        GuiBook gui = open(mc, FIXTURE, "e00", 2);
        Frame frame = capture(mc, gui, "en-bookmark-add");
        require(hit(gui, BOOK_WIDTH, PAGE_TOP, 13, 10), "add bookmark outside right cover");
        atlasPatch(frame, BOOK_WIDTH, PAGE_TOP, 272, 170, 13, 10, "add-bookmark tab atlas pixels");
        click(gui, BOOK_WIDTH + 6, PAGE_TOP + 4);
        require(
            BookData.contains(FIXTURE, "bookmarks", "e00") && BookData.bookmarkPage(FIXTURE, "e00") == 1,
            "external tab saves actual spread");
        gui.openLink("e01");
        capture(mc, gui, "en-bookmark-two-tabs");
        require(hit(gui, BOOK_WIDTH, PAGE_TOP + 12, 13, 10), "second tab follows twelve-pixel bookmark pitch");
        click(gui, BOOK_WIDTH + 6, PAGE_TOP + 4);
        require(
            gui.entryId()
                .equals("e00") && page(gui) == 1,
            "saved external tab restores chapter and spread");
        key(gui, '\0', Keyboard.KEY_HOME);
        frame = capture(mc, gui, "en-landing-editor-entry");
        int maxScale = number(field(gui, "maxScale"));
        int editorX = 20 + (maxScale > 2 ? 2 : 1) * 15;
        require(hit(gui, editorX, 118, 11, 11), "creative editor icon uses upstream landing toolbar");
        atlasPatch(frame, editorX, 118, 308, 9, 11, 11, "creative editor atlas icon");
        click(gui, editorX + 5, 123);
        require((Boolean) field(gui, "editing"), "creative icon opens writer");
        frame = capture(mc, gui, "en-editor-empty");
        GuiTextField editor = (GuiTextField) field(gui, "editor");
        require(
            editor.xPosition == left(gui) + 10 && editor.yPosition == top(gui) + 140,
            "writer field upstream position");
        require(editor.width == PAGE_WIDTH && editor.height == 20, "writer field upstream dimensions");
        click(gui, 20, 150);
        type(gui, "$(l)Live preview$()$(br2)Second line");
        frame = capture(mc, gui, "en-editor-live-preview");
        require(
            editor.getText()
                .equals("$(l)Live preview$()$(br2)Second line"),
            "writer receives typed formatting commands");
        require(
            changedPixels(frame, RIGHT_PAGE, PAGE_TOP - 4, PAGE_WIDTH, 45) > 70,
            "writer preview draws formatted glyphs on right page");
        require(hit(gui, 115, 120, 11, 11), "mock header icon upstream position");
        click(gui, 120, 125);
        require((Boolean) field(gui, "mockHeader"), "mock header mouse control toggles preview");
        capture(mc, gui, "en-editor-header");
        click(gui, 136, 179);
        require(
            !(Boolean) field(gui, "editing") && mc.currentScreen == gui,
            "writer back icon returns to reader history");
        key(gui, '\0', Keyboard.KEY_ESCAPE);
        require(mc.currentScreen == null, "Escape closes native reader");
    }

    private void verifyBuiltInPages(Minecraft mc, String language) throws Exception {
        BookData.remember(BookRegistry.DEFAULT_BOOK, "", 0);
        GuiBook gui = open(mc, BookRegistry.DEFAULT_BOOK, null, 0);
        capture(mc, gui, language + "-builtin-landing");
        click(gui, RIGHT_PAGE + 20 + 3 * 24, PAGE_TOP + 35);
        Frame frame = capture(mc, gui, language + "-builtin-index");
        require(category(gui).isEmpty(), "built-in index grid route " + language);
        directoryRows(gui, frame, RIGHT_PAGE, PAGE_TOP + 20, 11);
        click(gui, 170, 175);
        type(gui, gui.localize("patchouli.touhou_little_maid.book.entries.maid.maid_base.name"));
        capture(mc, gui, language + "-builtin-search");
        require(directoryCount(gui, RIGHT_PAGE) == 1, "localized built-in title search " + language);
        click(gui, RIGHT_PAGE + 40, PAGE_TOP + 24);
        require(
            gui.entryId()
                .equals("maid/maid_base"),
            "localized search row opens actual maid chapter " + language);
        gui = open(mc, BookRegistry.DEFAULT_BOOK, "maid/last_slot", 0);
        frame = capture(mc, gui, language + "-last-slot");
        restoredImage(mc, gui, frame, "touhou_little_maid:textures/book/last_slot.png", true);
        require(
            gui.localize("patchouli.touhou_little_maid.book.entries.maid.last_slot.pages.0.text")
                .contains(language.equals("zh") ? "旗帜" : "Banner"),
            "actual last-slot translation " + language);
        gui = open(mc, BookRegistry.DEFAULT_BOOK, "overview/vanilla_change", 0);
        frame = capture(mc, gui, language + "-yukkuri");
        restoredImage(mc, gui, frame, "touhou_little_maid:textures/book/slime.png", false);
        require(
            gui.localize("patchouli.touhou_little_maid.book.entries.overview.vanilla_change.pages.0.text")
                .contains(language.equals("zh") ? "油库里" : "Yukkuri"),
            "actual yukkuri translation " + language);
        gui = open(mc, BookRegistry.DEFAULT_BOOK, "overview/download_custom_pack", 0);
        frame = capture(mc, gui, language + "-local-model-packs");
        require(
            gui.entryId()
                .equals("overview/download_custom_pack")
                && changedPixels(frame, LEFT_PAGE, PAGE_TOP, PAGE_WIDTH, 140) > 250,
            "local pack instructions visible " + language);
        gui = open(mc, BookRegistry.DEFAULT_BOOK, "overview/world_spawn", 0);
        frame = capture(mc, gui, language + "-fairy-entity");
        Map<?, ?> entities = (Map<?, ?>) field(field(gui, "pages"), "entities");
        require(
            entities.values()
                .stream()
                .anyMatch(EntityFairy.class::isInstance),
            "native fairy entity instantiated " + language);
        require(
            entities.values()
                .stream()
                .filter(EntityFairy.class::isInstance)
                .map(EntityFairy.class::cast)
                .allMatch(
                    entity -> entity.getCommandSenderName()
                        .equals(language.equals("zh") ? "女仆妖精" : "Maid Fairy")),
            "native entity title uses translated legacy name key " + language);
        require(
            changedPixels(frame, RIGHT_PAGE + 10, PAGE_TOP + 12, 96, 80) > 100,
            "fairy entity visible in framebuffer " + language);
        gui = open(mc, BookRegistry.DEFAULT_BOOK, "overview/multiblocks_altar", 0);
        frame = capture(mc, gui, language + "-altar-structure");
        require(
            changedPixels(frame, RIGHT_PAGE, PAGE_TOP + 6, PAGE_WIDTH, 90) > 100,
            "three-dimensional altar preview visible " + language);
        Object renderer = field(gui, "pages");
        require(
            hit(gui, RIGHT_PAGE + 5, PAGE_TOP + 7, 106, 106),
            "structure preview has upstream frame interaction bounds " + language);
        click(gui, RIGHT_PAGE + 58, PAGE_TOP + 60);
        require(
            ((Map<?, ?>) field(renderer, "rotations")).values()
                .contains(1),
            "real structure preview click rotates one quarter turn " + language);
        capture(mc, gui, language + "-altar-rotated");
        require(
            hit(gui, RIGHT_PAGE + 12, PAGE_TOP + 97, 11, 11),
            "projection eye uses upstream frame position " + language);
        click(gui, RIGHT_PAGE + 17, PAGE_TOP + 102);
        require(
            MultiblockProjection.active() && mc.currentScreen == gui,
            "projection eye starts projection while preserving reader " + language);
        capture(mc, gui, language + "-altar-projection");
        click(gui, RIGHT_PAGE + 17, PAGE_TOP + 102);
        require(!MultiblockProjection.active(), "projection eye toggles projection off " + language);
        click(gui, 266, 178);
        capture(mc, gui, language + "-altar-explanation");
        click(gui, 266, 178);
        frame = capture(mc, gui, language + "-altar-recipes");
        require(page(gui) == 2, "altar recipe spread reached with real arrows " + language);
        Map<?, ?> outputs = (Map<?, ?>) field(renderer, "entities");
        require(
            outputs.get("altar:spawn_box") instanceof EntityMaid
                && outputs.get("altar:reborn_maid") instanceof EntityMaid,
            "altar entity recipes render actual maid outputs " + language);
        require(
            !((Map<?, ?>) field(renderer, "altarStacks")).isEmpty(),
            "altar uses live recipe ingredient stacks " + language);
        require(
            changedPixels(frame, LEFT_PAGE, PAGE_TOP, PAGE_WIDTH, 140) > 250,
            "altar recipe ingredients and output visible " + language);
        click(gui, 266, 178);
        frame = capture(mc, gui, language + "-lightning-recipe");
        require(
            page(gui) == 3 && ((Map<?, ?>) field(renderer, "altarRecipes")).containsKey("spawn_lightning_bolt")
                && changedPixels(frame, LEFT_PAGE, PAGE_TOP, PAGE_WIDTH, 140) > 250,
            "lightning recipe visible " + language);
        require(
            ((java.util.Set<?>) field(renderer, "errors")).isEmpty(),
            "built-in page renderer reported no fallback errors " + language);
        if (language.equals("zh")) {
            viewport(mc, 1100, 700, 2);
            BookData.remember(BookRegistry.DEFAULT_BOOK, "", 0);
            gui = open(mc, BookRegistry.DEFAULT_BOOK, null, 0);
            frame = capture(mc, gui, "zh-builtin-landing-scale2");
            require(frame.scale == 2, "Chinese handbook renders at actual two-pixel UI scale");
            gui = open(mc, BookRegistry.DEFAULT_BOOK, "overview/world_spawn", 0);
            capture(mc, gui, "zh-fairy-entity-scale2");
            gui = open(mc, BookRegistry.DEFAULT_BOOK, "maid/last_slot", 0);
            capture(mc, gui, "zh-last-slot-scale2");
            viewport(mc, 1100, 700, 1);
        }
    }

    private void restoredImage(Minecraft mc, GuiBook gui, Frame frame, String resource, boolean right)
        throws Exception {
        Map<?, ?> images = (Map<?, ?>) field(field(gui, "pages"), "images");
        require(images.containsKey(resource), "real image page loaded restored resource " + resource);
        BufferedImage image = texture(mc, new ResourceLocation(resource));
        require(
            image.getWidth() == 256 && image.getHeight() == 256,
            "restored image uses upstream 256-square texture " + resource);
        int pageX = right ? RIGHT_PAGE : LEFT_PAGE;
        int compared = 0, matching = 0;
        // PageImage displays the first 200x200 texture pixels at half scale, at page+(8,10).
        for (int y = 0; y < 100; y += 2) for (int x = 0; x < 100; x += 2) {
            int source = image.getRGB(x * 2 + 1, y * 2 + 1);
            if ((source >>> 24) < 250) continue;
            compared++;
            if (closeColor(source, frame.pixel(pageX + 8 + x, PAGE_TOP + 10 + y), 3)) matching++;
        }
        require(
            compared > 100 && matching >= compared * 0.9,
            "restored image GPU crop/size/position " + resource + " matched=" + matching + "/" + compared);
    }

    private void verifyLongText(Minecraft mc) throws Exception {
        BufferedImage explicitResize = null;
        for (String mode : List.of("RESIZE", "default", "SCROLL", "TRUNCATE", "OVERFLOW")) {
            GuiBook gui = open(mc, new ResourceLocation("uiaudit", mode.toLowerCase(java.util.Locale.ROOT)), "long", 0);
            Frame frame = capture(mc, gui, "en-long-" + mode.toLowerCase(java.util.Locale.ROOT));
            int limit = ((int[]) field(gui, "scrollLimit"))[0];
            require(mode.equals("SCROLL") ? limit > 0 : limit == 0, "long-text overflow behavior " + mode);
            require(
                changedPixels(frame, LEFT_PAGE, PAGE_TOP, PAGE_WIDTH, PAGE_HEIGHT - 8) > 50,
                "long text visible on GPU " + mode);
            List<?> links = new ArrayList<>(
                hits(gui).stream()
                    .filter(action -> {
                        try {
                            int x = number(method(action, "x")) - left(gui), y = number(method(action, "y")) - top(gui);
                            return x >= LEFT_PAGE && x < LEFT_PAGE + PAGE_WIDTH
                                && y >= PAGE_TOP
                                && y < PAGE_TOP + PAGE_HEIGHT;
                        } catch (Exception failure) {
                            throw new RuntimeException(failure);
                        }
                    })
                    .toList());
            require(!links.isEmpty(), "real text links remain clickable " + mode);
            if (!mode.equals("OVERFLOW")) for (Object action : links) {
                require(
                    number(method(action, "y")) + number(method(action, "height")) <= top(gui) + PAGE_TOP + PAGE_HEIGHT,
                    "visible link stays inside page bottom " + mode);
            }
            if (mode.equals("RESIZE")) explicitResize = frame.image;
            if (mode.equals("default")) require(
                sameRegion(frame, explicitResize, LEFT_PAGE, PAGE_TOP, PAGE_WIDTH, PAGE_HEIGHT),
                "default text overflow matches upstream RESIZE");
            Object firstLink = links.get(0);
            clickAbsolute(gui, number(method(firstLink, "x")), number(method(firstLink, "y")), 0);
            require(
                gui.entryId()
                    .equals("target"),
                "real visible text-link click opens target " + mode);
        }
    }

    private void verifyViewports(Minecraft mc) throws Exception {
        for (int[] viewport : List
            .of(new int[] { 320, 240, 1 }, new int[] { 640, 480, 2 }, new int[] { 256, 240, 1 })) {
            viewport(mc, viewport[0], viewport[1], viewport[2]);
            BookData.remember(FIXTURE, "", 0);
            GuiBook gui = open(mc, FIXTURE, null, 0);
            String label = viewport[0] + "x" + viewport[1] + "-scale" + viewport[2];
            Frame frame = capture(mc, gui, "en-landing-" + label);
            ScaledResolution actual = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            require(
                gui.width == actual.getScaledWidth() && gui.height == actual.getScaledHeight(),
                "book respects actual native GUI scale " + label);
            require(
                left(gui) == (gui.width - BOOK_WIDTH) / 2 && top(gui) == (gui.height - BOOK_HEIGHT) / 2,
                "book stays centered at narrow/scaled viewport " + label);
            require(
                changedPixels(frame, RIGHT_PAGE + 12, PAGE_TOP + 27, 16, 16) > 10,
                "first category remains visible " + label);
            click(gui, RIGHT_PAGE + 20, PAGE_TOP + 35);
            require(category(gui).equals("c0"), "category mouse route survives scaling/cropping " + label);
            capture(mc, gui, "en-index-" + label);
            String firstEntry = visibleEntryIds(gui).get(0);
            click(gui, RIGHT_PAGE + 30, PAGE_TOP + 24);
            require(
                gui.entryId()
                    .equals(firstEntry),
                "directory row click survives scaling/cropping " + label);
        }
        viewport(mc, 1280, 960, 1);
        BookData.remember(FIXTURE, "", 0);
        GuiBook gui = open(mc, FIXTURE, null, 0);
        capture(mc, gui, "en-independent-scale-before");
        require(number(field(gui, "maxScale")) > 2, "large viewport offers independent book scale control");
        int previousWidth = gui.width;
        click(gui, 25, 123);
        require(gui.width < previousWidth, "actual resize icon changes book's logical viewport");
        Frame frame = capture(mc, gui, "en-independent-scale-after");
        atlasPatch(frame, 264, 5, 264, 5, 6, 160, "independent book scale preserves atlas pixels");
        click(gui, RIGHT_PAGE + 20, PAGE_TOP + 35);
        require(category(gui).equals("c0"), "independent book scale transforms real click coordinates");
    }

    private void verifyHistoryAndMarkRead(Minecraft mc) throws Exception {
        viewport(mc, 1100, 700, 1);
        BookData.setGuiScale(FIXTURE, 0);
        BookData.remember(FIXTURE, "", 0);
        GuiBook gui = open(mc, FIXTURE, null, 0);
        capture(mc, gui, "en-history-landing");
        List<String> before = new ArrayList<>(BookData.values(FIXTURE, "history"));
        require(before.size() > 1, "real chapter visits populated reading history");
        int historyX = 20 + (number(field(gui, "maxScale")) > 2 ? 15 : 0);
        require(hit(gui, historyX, 118, 11, 11), "landing history icon has native click target");
        click(gui, historyX + 5, 123);
        require("@recent".equals(category(gui)), "landing history icon opens reading history");
        capture(mc, gui, "en-reading-history");
        require(visibleEntryIds(gui).equals(before), "history directory preserves actual recent-visit order");
        int markY = PAGE_TOP + PAGE_HEIGHT - 10;
        require(hit(gui, BOOK_WIDTH + 1, markY, 11, 11), "history shows upstream mark-read tab");
        String revisited = before.get(1);
        click(gui, RIGHT_PAGE + 40, PAGE_TOP + 20 + 11 + 4);
        require(
            gui.entryId()
                .equals(revisited),
            "history row click opens the actual second recent entry");
        List<String> afterVisit = new ArrayList<>(before);
        afterVisit.remove(revisited);
        afterVisit.add(0, revisited);
        require(
            new ArrayList<>(BookData.values(FIXTURE, "history")).equals(afterVisit),
            "real history row visit moves the chapter to the front without duplicates");
        click(gui, 136, 179);
        capture(mc, gui, "en-history-back");
        require(
            "@recent".equals(category(gui)) && visibleEntryIds(gui).equals(afterVisit),
            "back button restores history with the new visit order");
        click(gui, 136, 179);
        require(category(gui) == null, "history back button restores landing");
        capture(mc, gui, "en-mark-all-read-before");
        require(hit(gui, BOOK_WIDTH + 1, markY, 11, 11), "landing exposes mark-all-read while chapters remain unread");
        List<String> beforeMark = new ArrayList<>(BookData.values(FIXTURE, "history"));
        click(gui, BOOK_WIDTH + 6, markY + 4);
        require(
            gui.contents()
                .entries()
                .stream()
                .allMatch(entry -> BookData.contains(FIXTURE, "read", entry.id())),
            "real mark-all-read tab marks every unlocked fixture chapter");
        require(
            new ArrayList<>(BookData.values(FIXTURE, "history")).equals(beforeMark),
            "real mark-all-read click preserves the exact reading history");
        capture(mc, gui, "en-mark-all-read-after");
        require(
            !hit(gui, BOOK_WIDTH + 1, markY, 11, 11),
            "mark-all-read tab disappears when no unread chapters remain");
    }

    private static List<String> visibleEntryIds(GuiBook gui) throws Exception {
        List<String> ids = new ArrayList<>();
        for (Object entry : (List<?>) field(gui, "visibleEntries")) ids.add((String) method(entry, "id"));
        return ids;
    }

    private void directoryRows(GuiBook gui, Frame frame, int x, int y, int count) throws Exception {
        for (int i = 0; i < count; i++) {
            require(
                hit(gui, x, y + i * 11, PAGE_WIDTH, 10),
                "directory row matches upstream eleven-pixel pitch " + x + ":" + i);
            require(
                changedPixels(frame, x + 12, y + i * 11, 90, 9) > 8,
                "directory label glyphs visible " + x + ":" + i);
        }
    }

    private static int directoryCount(GuiBook gui, int x) throws Exception {
        int count = 0;
        for (Object hit : hits(gui))
            if (number(method(hit, "x")) == left(gui) + x && number(method(hit, "width")) == PAGE_WIDTH
                && number(method(hit, "height")) == 10) count++;
        return count;
    }

    private static GuiBook open(Minecraft mc, ResourceLocation book, String entry, int page) {
        GuiBook.open(book, entry, page);
        if (!(mc.currentScreen instanceof GuiBook gui))
            throw new AssertionError("native book GUI failed to open " + book);
        return gui;
    }

    private static void language(Minecraft mc, String code) {
        Language language = mc.getLanguageManager()
            .getLanguages()
            .stream()
            .filter(
                value -> value.getLanguageCode()
                    .equalsIgnoreCase(code))
            .findFirst()
            .orElseThrow();
        mc.getLanguageManager()
            .setCurrentLanguage(language);
        mc.gameSettings.language = language.getLanguageCode();
        mc.refreshResources();
        mc.fontRenderer.setUnicodeFlag(
            mc.getLanguageManager()
                .isCurrentLocaleUnicode() || mc.gameSettings.forceUnicodeFont);
        mc.fontRenderer.setBidiFlag(
            mc.getLanguageManager()
                .isCurrentLanguageBidirectional());
        BookRegistry.reload();
        if (StatCollector.translateToLocal("patchouli.touhou_little_maid.book.name")
            .startsWith("patchouli.")) throw new AssertionError("book language did not reload " + code);
    }

    private static void viewport(Minecraft mc, int width, int height, int scale) {
        mc.displayGuiScreen(null);
        mc.gameSettings.guiScale = scale;
        mc.resize(width, height);
    }

    private Frame capture(Minecraft mc, GuiBook gui, String filename) throws Exception {
        mc.getFramebuffer()
            .bindFramebuffer(true);
        GL11.glClearColor(0.12F, 0.14F, 0.18F, 1);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        mc.entityRenderer.setupOverlayRendering();
        GL11.glColor4f(1, 1, 1, 1);
        gui.drawScreen(-1000, -1000, 0);
        ByteBuffer pixels = BufferUtils.createByteBuffer(mc.displayWidth * mc.displayHeight * 4);
        GL11.glReadPixels(0, 0, mc.displayWidth, mc.displayHeight, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        BufferedImage image = new BufferedImage(mc.displayWidth, mc.displayHeight, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < mc.displayHeight; y++) for (int x = 0; x < mc.displayWidth; x++) {
            int i = (y * mc.displayWidth + x) * 4;
            image.setRGB(
                x,
                mc.displayHeight - 1 - y,
                0xFF000000 | (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | pixels.get(i + 2) & 255);
        }
        Path path = mc.mcDataDir.toPath()
            .resolve("patchouli-ui-screenshots/" + filename + ".png");
        Files.createDirectories(path.getParent());
        ImageIO.write(image, "png", path.toFile());
        require(Files.size(path) > 1000, "nonempty native framebuffer screenshot " + filename);
        System.out.println("PATCHOULI_UI_SCREENSHOT " + path.toAbsolutePath());
        double pixelScale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor() * scale(gui);
        return new Frame(image, left(gui), top(gui), pixelScale);
    }

    private void atlasPatch(Frame frame, int x, int y, int u, int v, int width, int height, String label) {
        int compared = 0, matching = 0;
        for (int dy = 0; dy < height; dy++) for (int dx = 0; dx < width; dx++) {
            int source = atlas.getRGB(u + dx, v + dy);
            if ((source >>> 24) < 250 || !frame.visible(x + dx, y + dy)) continue;
            compared++;
            if (closeColor(source, frame.pixel(x + dx, y + dy), 3)) matching++;
        }
        require(compared > 8 && matching >= compared * 0.9, label + " matched=" + matching + "/" + compared);
    }

    private int changedPixels(Frame frame, int x, int y, int width, int height) {
        int changed = 0;
        for (int dy = 0; dy < height; dy++) for (int dx = 0; dx < width; dx++) {
            int tx = x + dx, ty = y + dy;
            if (tx < 0 || tx >= BOOK_WIDTH || ty < 0 || ty >= BOOK_HEIGHT || !frame.visible(tx, ty)) continue;
            int original = atlas.getRGB(tx, ty);
            if ((original >>> 24) >= 250 && !closeColor(original, frame.pixel(tx, ty), 8)) changed++;
        }
        return changed;
    }

    private static boolean sameRegion(Frame frame, BufferedImage other, int x, int y, int width, int height) {
        if (other == null) return false;
        for (int dy = 0; dy < height; dy++) for (int dx = 0; dx < width; dx++) {
            int px = frame.pixelX(x + dx), py = frame.pixelY(y + dy);
            if (frame.image.getRGB(px, py) != other.getRGB(px, py)) return false;
        }
        return true;
    }

    private static boolean closeColor(int first, int second, int tolerance) {
        return Math.abs((first >> 16 & 255) - (second >> 16 & 255)) <= tolerance
            && Math.abs((first >> 8 & 255) - (second >> 8 & 255)) <= tolerance
            && Math.abs((first & 255) - (second & 255)) <= tolerance;
    }

    private static BufferedImage texture(Minecraft mc, ResourceLocation location) throws Exception {
        try (InputStream stream = mc.getResourceManager()
            .getResource(location)
            .getInputStream()) {
            return ImageIO.read(stream);
        }
    }

    private static void click(GuiBook gui, int relativeX, int relativeY) throws Exception {
        clickAbsolute(gui, left(gui) + relativeX, top(gui) + relativeY, 0);
    }

    private static void clickAbsolute(GuiBook gui, int x, int y, int button) throws Exception {
        gui.drawScreen(-1000, -1000, 0);
        Method method = GuiBook.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        method.setAccessible(true);
        method.invoke(gui, Math.round(x * scale(gui)), Math.round(y * scale(gui)), button);
    }

    private void type(GuiBook gui, String text) throws Exception {
        Class<?> handler;
        try {
            handler = Class.forName("me.eigenraven.lwjgl3ify.client.TextFieldHandler");
        } catch (ClassNotFoundException unavailable) {
            for (char character : text.toCharArray()) key(gui, character, 0);
            return;
        }
        Class<?> event = Class.forName("me.eigenraven.lwjgl3ify.api.InputEvents$TextEvent");
        Method callback = handler.getMethod("onTextInput", event);
        StringBuilder buffer = (StringBuilder) handler.getField("textBuffer")
            .get(null);
        // lwjgl3ify redirects GuiTextField's character write to its text-event buffer. A bare
        // reflective keyTyped call therefore simulates no text event and inserts an empty string.
        // Feed its real callback first, then keep the production key path and verify consumption.
        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            String character = new String(Character.toChars(codePoint));
            require(buffer.length() == 0, "native text-event buffer starts empty");
            callback.invoke(
                null,
                event.getConstructor(String.class)
                    .newInstance(character));
            require(
                buffer.toString()
                    .equals(character),
                "lwjgl3ify callback buffers the actual Unicode input");
            key(gui, character.charAt(0), 0);
            require(buffer.length() == 0, "real keyTyped consumes lwjgl3ify text-event buffer");
            offset += Character.charCount(codePoint);
        }
    }

    private static void key(GuiBook gui, char character, int code) throws Exception {
        Method method = GuiBook.class.getDeclaredMethod("keyTyped", char.class, int.class);
        method.setAccessible(true);
        method.invoke(gui, character, code);
    }

    private static boolean hit(GuiBook gui, int x, int y, int width, int height) throws Exception {
        for (Object hit : hits(gui))
            if (number(method(hit, "x")) == left(gui) + x && number(method(hit, "y")) == top(gui) + y
                && number(method(hit, "width")) == width
                && number(method(hit, "height")) == height) return true;
        return false;
    }

    private static List<?> hits(GuiBook gui) throws Exception {
        return (List<?>) field(gui, "hits");
    }

    private static int left(GuiBook gui) throws Exception {
        return number(field(gui, "left"));
    }

    private static int top(GuiBook gui) throws Exception {
        return number(field(gui, "top"));
    }

    private static int page(GuiBook gui) throws Exception {
        return number(method(field(gui, "view"), "page"));
    }

    private static String category(GuiBook gui) throws Exception {
        return (String) method(field(gui, "view"), "category");
    }

    private static float scale(GuiBook gui) throws Exception {
        return ((Number) field(gui, "scaleFactor")).floatValue();
    }

    private static int number(Object value) {
        return ((Number) value).intValue();
    }

    private static Object field(Object instance, String name) throws Exception {
        Field field = instance.getClass()
            .getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }

    private static Object method(Object instance, String name) throws Exception {
        Method method = instance.getClass()
            .getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(instance);
    }

    private static JsonObject metadata(String name, String landing) {
        JsonObject metadata = new JsonObject();
        metadata.addProperty("name", name);
        metadata.addProperty("landing_text", landing);
        metadata.addProperty("version", 1);
        metadata.addProperty("i18n", false);
        return metadata;
    }

    private static JsonObject entry(String name, String category, int order) {
        JsonObject entry = new JsonObject();
        entry.addProperty("name", name);
        entry.addProperty("category", category);
        entry.addProperty("icon", "minecraft:book");
        entry.addProperty("sortnum", order);
        return entry;
    }

    private static JsonObject text(String value) {
        JsonObject page = new JsonObject();
        page.addProperty("type", "text");
        page.addProperty("text", value);
        return page;
    }

    private static void write(Path root, String name, JsonObject json) throws Exception {
        Path path = root.resolve(name);
        Files.createDirectories(path.getParent());
        Files.writeString(path, json.toString(), StandardCharsets.UTF_8);
    }

    private void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }

    private void finish(Minecraft mc, boolean pass) {
        done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                pass ? "PASS\n" : "FAIL\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            mc.shutdown();
        }
    }

    private record Frame(BufferedImage image, int left, int top, double scale) {

        int pixelX(int x) {
            return (int) Math.floor((left + x + 0.5) * scale);
        }

        int pixelY(int y) {
            return (int) Math.floor((top + y + 0.5) * scale);
        }

        boolean visible(int x, int y) {
            return pixelX(x) >= 0 && pixelX(x) < image.getWidth() && pixelY(y) >= 0 && pixelY(y) < image.getHeight();
        }

        int pixel(int x, int y) {
            return image.getRGB(pixelX(x), pixelY(y));
        }
    }
}
