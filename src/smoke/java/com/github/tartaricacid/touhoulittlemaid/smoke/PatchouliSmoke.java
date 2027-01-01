// MIT. Native client acceptance for the embedded Patchouli book system.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.Language;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Entry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookData;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookProgress;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPageRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookRecipeRegistry;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_patchouli_smoke",
    name = "Embedded Patchouli acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class PatchouliSmoke {

    private static final ResourceLocation BOOK = new ResourceLocation("demo", "manual");
    private static final ResourceLocation ZIP_BOOK = new ResourceLocation("zipdemo", "manual");
    private static Achievement achievement;
    private int ticks;
    private int frames;
    private int checks;
    private boolean done;
    private BufferedImage lastScreenshot;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        achievement = new Achievement("achievement.tlm_patchouli_smoke", "tlm_patchouli_smoke", 0, 0, Items.book, null)
            .registerStat();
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
                    "Patchouli-" + System.currentTimeMillis(),
                    "Patchouli acceptance",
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
        if (mc.thePlayer == null || mc.theWorld == null || ++frames < 30 || mc.thePlayer.ticksExisted < 20) return;
        try {
            verifyBooks(mc);
            verifyProgress(mc);
            verifyRecipeMappings();
            verifyData(mc);
            verifyGui(mc);
            verifyLayout(mc);
            checks += PatchouliLookupChecks.run(mc);
            checks += PatchouliItemChecks.run(mc);
            checks += PatchouliToastChecks.run(mc, BOOK, achievement);
            checks += PatchouliTextChecks.run(mc);
            checks += PatchouliProjectionChecks.run(mc);
            GuiBook.open(BookRegistry.DEFAULT_BOOK, "overview/multiblocks_altar", 0);
            screenshot(mc, mc.currentScreen, "altar-preview");
            mc.displayGuiScreen(null);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "no OpenGL error after book and projection rendering");
            System.out.println("PATCHOULI_SMOKE_PASS checks=" + checks);
            finish(mc, true);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("PATCHOULI_SMOKE_FAIL " + failure);
            finish(mc, false);
        }
    }

    private static void fixtures(Minecraft mc) throws Exception {
        Path root = mc.mcDataDir.toPath()
            .resolve("patchouli_books/demo/manual");
        write(
            root,
            "book.json",
            "{\"name\":\"Smoke manual\",\"landing_text\":\"Native 1.7.10 guide acceptance\",\"version\":1}");
        write(
            root,
            "en_us/categories/main.json",
            "{\"name\":\"Main category\",\"description\":\"Main description\",\"icon\":\"minecraft:book\",\"sortnum\":1}");
        write(
            root,
            "en_us/categories/child.json",
            "{\"name\":\"Child category\",\"description\":\"Nested\",\"parent\":\"demo:main\",\"icon\":\"minecraft:paper\"}");
        write(root, "en_us/categories/hidden.json", "{\"name\":\"Hidden category\",\"flag\":\"demo:hidden\"}");
        write(
            root,
            "en_us/entries/basics.json",
            """
                {"name":"English basics","category":"demo:main","icon":"minecraft:book","sortnum":0,"extra_recipe_mappings":{"minecraft:gold_ingot":2},"pages":[
                  {"type":"patchouli:text","text":"$(l)Native book system$()$(br2)Reader, recipes and extensions."},
                  {"type":"patchouli:spotlight","item":"minecraft:planks:2","text":"Metadata item preview"},
                  {"type":"patchouli:crafting","recipe":"minecraft:crafting_table","text":"A native crafting recipe"},
                  {"type":"patchouli:smelting","recipe":"minecraft:iron_ingot","text":"A native furnace recipe"},
                  {"type":"patchouli:empty","anchor":"tail"},
                  {"type":"demo:extension","text":"An extension page"},
                  {"type":"patchouli:entity","entity":"minecraft:pig","text":"Generic pig preview"},
                  {"type":"demo:custom","text":"Template preview","item":"minecraft:apple"},
                  {"type":"patchouli:blasting","recipe":"demo:adapter","text":"Registered machine recipe"}]}
                """);
        write(
            root,
            "zh_cn/entries/basics.json",
            "{\"name\":\"中文基础\",\"category\":\"demo:main\",\"icon\":\"minecraft:book\",\"pages\":[{\"type\":\"text\",\"text\":\"本地化页面\"}]}");
        write(
            root,
            "en_us/entries/guarded.json",
            "{\"name\":\"Locked entry\",\"category\":\"demo:main\",\"advancement\":\"achievement.tlm_patchouli_smoke\",\"pages\":[{\"type\":\"text\",\"text\":\"Unlocked\"}]}");
        write(
            root,
            "en_us/entries/secret.json",
            "{\"name\":\"Secret entry\",\"category\":\"demo:child\",\"secret\":true,\"advancement\":\"achievement.tlm_patchouli_smoke\",\"pages\":[{\"type\":\"text\",\"text\":\"Found\"}]}");
        write(
            root,
            "en_us/entries/flagged.json",
            "{\"name\":\"Flag entry\",\"category\":\"demo:main\",\"flag\":\"demo:enabled\",\"pages\":[{\"type\":\"text\",\"text\":\"Enabled\"}]}");
        write(
            root,
            "en_us/entries/pages.json",
            "{\"name\":\"Conditional pages\",\"category\":\"demo:main\",\"pages\":[{\"type\":\"text\",\"text\":\"Always\"},{\"type\":\"text\",\"flag\":\"demo:enabled\",\"text\":\"Flagged\"},{\"type\":\"text\",\"advancement\":\"achievement.tlm_patchouli_smoke\",\"anchor\":\"reward\",\"text\":\"Achievement\"}]}");
        write(root.resolveSibling("other"), "book.json", "{\"name\":\"Other book\",\"landing_text\":\"Second book\"}");
        write(
            root,
            "templates/custom.json",
            """
                {"components":[{"type":"patchouli:header","text":"Template header","x":58},{"type":"patchouli:item","item":"#item","x":49,"y":20},{"type":"demo:component","x":0,"y":45,"text":"#text"}]}
                """);
        write(
            mc.mcDataDir.toPath()
                .resolve("patchouli_books/standard"),
            "book.json",
            "{\"name\":\"Standard external book\",\"landing_text\":\"Upstream folder convention\"}");
        Path zipPath = mc.mcDataDir.toPath()
            .resolve("resourcepacks/patchouli-smoke.zip");
        Files.createDirectories(zipPath.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zip(
                zip,
                "assets/demo/patchouli_books/manual/en_us/entries/pack_extra.json",
                "{\"name\":\"Added by resource pack\",\"category\":\"demo:main\",\"pages\":[{\"type\":\"text\",\"text\":\"Resource-pack extension\"}]}");
            zip(zip, "pack.mcmeta", "{\"pack\":{\"pack_format\":1,\"description\":\"Patchouli smoke\"}}");
            zip(
                zip,
                "assets/zipdemo/patchouli_books/manual/book.json",
                "{\"name\":\"ZIP manual\",\"landing_text\":\"Enabled resource pack\"}");
            zip(zip, "assets/zipdemo/patchouli_books/manual/en_us/categories/one.json", "{\"name\":\"ZIP category\"}");
            zip(
                zip,
                "assets/zipdemo/patchouli_books/manual/en_us/entries/one.json",
                "{\"name\":\"ZIP entry\",\"category\":\"zipdemo:one\",\"pages\":[{\"type\":\"text\",\"text\":\"ZIP content\"}]}");
        }
    }

    private void verifyBooks(Minecraft mc) throws Exception {
        BookRegistry.reload();
        require(
            BookRegistry.bookIds(mc.getResourceManager())
                .contains(BOOK),
            "external books auto-discovered without registration");
        require(
            BookRegistry.bookIds(mc.getResourceManager())
                .contains(new ResourceLocation("patchouli", "standard")),
            "standard upstream external folder discovered");
        require(
            BookRegistry.bookIds(mc.getResourceManager())
                .contains(new ResourceLocation("demo", "other")),
            "second external book discovered");
        require(
            !BookRegistry.bookIds(mc.getResourceManager())
                .contains(ZIP_BOOK),
            "inactive resource pack is not indexed");
        BookContents book = BookRegistry.load(mc.getResourceManager(), BOOK);
        require(
            book.categories()
                .size() == 3
                && book.entries()
                    .size() == 5,
            "manifest-free category and nested entry scan");
        require(
            book.categories()
                .stream()
                .anyMatch(
                    c -> c.id()
                        .equals("child")
                        && c.parent()
                            .equals("main")),
            "category parent names normalized");
        Language previous = mc.getLanguageManager()
            .getCurrentLanguage();
        Language chinese = mc.getLanguageManager()
            .getLanguages()
            .stream()
            .filter(
                l -> l.getLanguageCode()
                    .equalsIgnoreCase("zh_CN"))
            .findFirst()
            .orElseThrow();
        mc.getLanguageManager()
            .setCurrentLanguage(chinese);
        BookContents localized = BookRegistry.load(mc.getResourceManager(), BOOK);
        require(
            entry(localized, "basics").name()
                .equals("中文基础"),
            "localized JSON selected");
        require(
            entry(localized, "guarded").name()
                .equals("Locked entry"),
            "missing localized entry falls back to English");
        mc.getLanguageManager()
            .setCurrentLanguage(previous);
        ResourcePackRepository repository = mc.getResourcePackRepository();
        repository.updateRepositoryEntriesAll();
        var selected = new ArrayList<>(repository.getRepositoryEntries());
        var pack = repository.getRepositoryEntriesAll()
            .stream()
            .filter(
                e -> e.getResourcePackName()
                    .equals("patchouli-smoke.zip"))
            .findFirst()
            .orElseThrow();
        var enabled = new ArrayList<>(selected);
        enabled.add(pack);
        repository.func_148527_a(enabled);
        mc.refreshResources();
        BookRegistry.reload();
        require(
            BookRegistry.bookIds(mc.getResourceManager())
                .contains(ZIP_BOOK),
            "enabled ZIP book discovered");
        require(
            BookRegistry.load(mc.getResourceManager(), ZIP_BOOK)
                .entries()
                .size() == 1,
            "ZIP entry loaded through resource manager");
        require(
            entry(BookRegistry.load(mc.getResourceManager(), BOOK), "pack_extra").name()
                .equals("Added by resource pack"),
            "resource pack extends existing external book");
        repository.func_148527_a(selected);
        mc.refreshResources();
        BookRegistry.reload();
        require(
            !BookRegistry.bookIds(mc.getResourceManager())
                .contains(ZIP_BOOK),
            "disabled ZIP book removed after reload");
        require(
            BookRegistry.load(mc.getResourceManager(), BOOK)
                .entries()
                .size() == 5,
            "resource-pack extension removed when disabled");
        PatchouliAPI.registerBook(BOOK);
        require(
            PatchouliAPI.getBookIds()
                .contains(BOOK),
            "common book registry API");
        require(
            PatchouliAPI.getBookId(PatchouliAPI.getBookStack(BOOK))
                .equals(BOOK),
            "book item NBT round trip");
        PatchouliAPI
            .registerRecipeMapping(BOOK, new ItemStack(Items.iron_ingot), new ResourceLocation("demo", "basics"), 2);
        require(
            PatchouliAPI.getRecipeMapping(BOOK, new ItemStack(Items.iron_ingot))
                .page() == 2,
            "recipe mapping API preserves page");
        require(
            book.recipeMapping(new ItemStack(Items.gold_ingot))
                .page() == 2,
            "JSON extra_recipe_mappings resolves target page");
        boolean unsafe = false;
        try {
            BookRegistry.read(mc.getResourceManager(), BOOK, "../outside.json");
        } catch (IllegalArgumentException expected) {
            unsafe = true;
        }
        require(unsafe, "book-relative resource reads reject directory traversal");
    }

    private void verifyRecipeMappings() {
        ResourceLocation id = new ResourceLocation("demo", "automatic_mappings");
        JsonObject data = new JsonParser().parse("""
            {"pages":[
              {"type":"crafting","recipe":"minecraft:diamond_block","flag":"demo:missing"},
              {"type":"text","text":"Mapping introduction"},
              {"type":"patchouli:crafting","recipe":"minecraft:crafting_table","recipe2":"minecraft:chest"},
              {"type":"spotlight","item":{"item":"minecraft:planks","data":2},"link_recipe":true},
              {"type":"spotlight","item":"minecraft:planks:3"},
              {"type":"smelting","recipe":"minecraft:iron_ingot"},
              {"type":"blasting","recipe":"demo:automatic_adapter"},
              {"type":"spotlight","item":["minecraft:apple","minecraft:bread"],"link_recipe":true},
              {"type":"spotlight","item":"minecraft:wool:*","link_recipe":true}
            ]}
            """)
            .getAsJsonObject();
        List<JsonObject> pages = new ArrayList<>();
        for (var page : data.getAsJsonArray("pages")) pages.add(page.getAsJsonObject());
        Entry entry = new Entry("recipes", "main", "Recipes", "minecraft:book", 0, pages, data);
        BookContents book = new BookContents(
            "Automatic mappings",
            "",
            List.of(new BookContents.Category("main", "Main", "", "minecraft:book", 0)),
            List.of(entry),
            id,
            new JsonObject());
        BookRecipeRegistry.register(
            new ResourceLocation("demo", "automatic_adapter"),
            new BookRecipeRegistry.Recipe(
                List.of(List.of(new ItemStack(Items.book))),
                1,
                new ItemStack(Items.emerald)));
        require(
            book.recipeMapping(new ItemStack(Blocks.crafting_table))
                .page() == 1,
            "native recipe output maps filtered page");
        require(
            book.recipeMapping(new ItemStack(Blocks.chest))
                .page() == 1,
            "second native recipe output maps page");
        require(
            book.recipeMapping(new ItemStack(Blocks.planks, 1, 2))
                .page() == 2,
            "linked spotlight object maps metadata");
        require(
            book.recipeMapping(new ItemStack(Blocks.planks, 1, 3)) == null,
            "spotlight requires link_recipe opt in");
        require(
            book.recipeMapping(new ItemStack(Items.iron_ingot))
                .page() == 4,
            "native smelting output maps page");
        require(
            book.recipeMapping(new ItemStack(Items.emerald))
                .page() == 5,
            "registered machine output maps page");
        require(
            book.recipeMapping(new ItemStack(Items.bread))
                .page() == 6,
            "spotlight candidate array maps page");
        require(
            book.recipeMapping(new ItemStack(Blocks.wool, 1, 14))
                .page() == 7,
            "spotlight wildcard metadata maps page");
        require(
            book.recipeMapping(new ItemStack(Blocks.diamond_block)) == null,
            "flag-hidden recipe output has no mapping");
        data.addProperty("advancement", "demo:missing");
        require(book.recipeMapping(new ItemStack(Blocks.crafting_table)) == null, "locked recipe entry has no mapping");
        data.remove("advancement");
        JsonObject overrides = new JsonObject();
        overrides.addProperty("minecraft:crafting_table", 5);
        data.add("extra_recipe_mappings", overrides);
        require(
            book.recipeMapping(new ItemStack(Blocks.crafting_table))
                .page() == 5,
            "JSON mapping overrides automatic output");
        PatchouliAPI.registerRecipeMapping(
            id,
            new ItemStack(Blocks.crafting_table),
            new ResourceLocation("demo", "recipes"),
            3);
        require(
            book.recipeMapping(new ItemStack(Blocks.crafting_table))
                .page() == 3,
            "API mapping overrides JSON and automatic output");
    }

    private void verifyProgress(Minecraft mc) throws Exception {
        BookContents book = BookRegistry.load(mc.getResourceManager(), BOOK);
        mc.thePlayer.getStatFileWriter()
            .func_150873_a(mc.thePlayer, achievement, 0);
        PatchouliAPI.setConfigFlag("demo:enabled", false);
        require(!BookProgress.unlocked(entry(book, "guarded")), "achievement initially locks entry");
        require(BookProgress.visible(entry(book, "guarded")), "ordinary locked entry remains visible");
        require(!BookProgress.visible(entry(book, "secret")), "locked secret entry hidden");
        require(!BookProgress.visible(entry(book, "flagged")), "disabled flag removes entry");
        require(
            BookProgress.visiblePages(entry(book, "pages"))
                .size() == 1,
            "page flags and achievements both enforced");
        require(PatchouliAPI.getConfigFlag("mod:touhou_little_maid"), "loaded-mod flag");
        require(PatchouliAPI.getConfigFlag("!mod:tlm_nonexistent_smoke"), "negated missing mod flag");
        PatchouliAPI.setConfigFlag("demo:enabled", true);
        require(PatchouliAPI.getConfigFlag("&demo:enabled,!demo:missing"), "AND flag expression");
        require(PatchouliAPI.getConfigFlag("|demo:missing,demo:enabled"), "OR flag expression");
        require(
            BookProgress.visiblePages(entry(book, "pages"))
                .size() == 2,
            "flag update immediately changes pages");
        mc.thePlayer.getStatFileWriter()
            .func_150873_a(mc.thePlayer, achievement, 1);
        require(BookProgress.unlocked(entry(book, "guarded")), "native synchronized statistics unlock entry");
        require(BookProgress.visible(entry(book, "secret")), "unlocked secret entry appears");
        require(
            BookProgress.visiblePages(entry(book, "pages"))
                .size() == 3,
            "achievement page appears");
        require(entry(book, "pages").pageForAnchor("reward") == 2, "anchor calculated from visible page list");
        PatchouliAPI.registerUnlockCondition(new ResourceLocation("demo", "custom"), player -> player == mc.thePlayer);
        require(BookProgress.hasAchievement("demo:custom"), "custom unlock predicate sees actual player");
        var main = book.categories()
            .stream()
            .filter(
                c -> c.id()
                    .equals("main"))
            .findFirst()
            .orElseThrow();
        main.data()
            .addProperty("flag", "demo:hidden");
        require(!BookProgress.visible(book, entry(book, "basics")), "category flag also hides full-index entries");
        require(
            !BookProgress.unlocked(book, entry(book, "secret")),
            "parent category flag inherited through child category");
        main.data()
            .remove("flag");
        mc.thePlayer.getStatFileWriter()
            .func_150873_a(mc.thePlayer, achievement, 0);
        PatchouliAPI.setConfigFlag("advancements_disabled", true);
        require(BookProgress.unlocked(book, entry(book, "guarded")), "advancement disabling unlocks ordinary entries");
        require(
            !BookProgress.unlocked(book, entry(book, "secret")),
            "secret entry retains lock when ordinary locks disabled");
        require(
            BookProgress.visiblePages(book, entry(book, "pages"))
                .size() == 3,
            "advancement disabling includes conditional pages");
        PatchouliAPI.setConfigFlag("advancements_disabled", false);
        main.data()
            .addProperty("advancement", "achievement.tlm_patchouli_smoke");
        require(
            !BookProgress.unlocked(book, entry(book, "basics")),
            "explicit parent category requirement blocks child entry");
        main.data()
            .remove("advancement");
        mc.thePlayer.getStatFileWriter()
            .func_150873_a(mc.thePlayer, achievement, 1);
    }

    private void verifyData(Minecraft mc) throws Exception {
        BookData.remember(BOOK, "basics", 2);
        BookData.set(BOOK, "bookmarks", "basics", true);
        BookData.set(BOOK, "read", "basics", true);
        Field cache = BookData.class.getDeclaredField("loadedPath");
        cache.setAccessible(true);
        Path path = (Path) cache.get(null);
        require(Files.isRegularFile(path), "reading data written to native client instance");
        cache.set(null, null);
        require(
            BookData.lastEntry(BOOK)
                .equals("basics") && BookData.lastPage(BOOK) == 2,
            "last page survives cache eviction and disk read");
        require(
            BookData.contains(BOOK, "bookmarks", "basics") && BookData.contains(BOOK, "read", "basics"),
            "bookmark and read state survive disk read");
        require(
            !BookData.contains(new ResourceLocation("demo", "other"), "bookmarks", "basics"),
            "state isolated by book ID");
        BookData.set(BOOK, "bookmarks", "basics", false);
        require(!BookData.contains(BOOK, "bookmarks", "basics"), "bookmark removal persisted");
        ResourceLocation historyBook = new ResourceLocation("demo", "history_data");
        for (int i = 0; i < 15; i++) BookData.visit(historyBook, "chapter" + i);
        List<String> history = new ArrayList<>(BookData.values(historyBook, "history"));
        require(
            history.size() == 13 && history.get(0)
                .equals("chapter14")
                && history.get(12)
                    .equals("chapter2"),
            "reading history keeps the thirteen most recent visits in order");
        BookData.set(historyBook, "read", "never_visited", true);
        require(
            !BookData.contains(historyBook, "history", "never_visited"),
            "mark-read does not pollute reading history");
        BookData.visit(historyBook, "chapter8");
        require(
            new ArrayList<>(BookData.values(historyBook, "history")).get(0)
                .equals("chapter8"),
            "revisiting a chapter moves it to the front of history");
        BookData.addBookmark(historyBook, "chapter8", 1);
        BookData.addBookmark(historyBook, "chapter8", 2);
        require(
            BookData.bookmarks(historyBook)
                .size() == 2,
            "one chapter can have bookmarks on distinct spreads");
        BookData.removeBookmark(historyBook, "chapter8", 1);
        require(
            BookData.bookmarks(historyBook)
                .equals(List.of(new BookData.Bookmark("chapter8", 2))),
            "removing one spread bookmark preserves the other spread");
    }

    private void verifyGui(Minecraft mc) throws Exception {
        AtomicInteger extensionDraws = new AtomicInteger();
        AtomicInteger componentDraws = new AtomicInteger();
        BookRecipeRegistry.register(
            new ResourceLocation("demo", "adapter"),
            new BookRecipeRegistry.Recipe(
                List.of(List.of(new ItemStack(Items.iron_ingot))),
                1,
                new ItemStack(Items.gold_ingot)));
        BookPageRegistry.registerComponent(new ResourceLocation("demo", "component"), (gui, data, x, y) -> {
            componentDraws.incrementAndGet();
            gui.body(BookContents.text(data, "text"), x, y);
        });
        BookPageRegistry.registerPage(new ResourceLocation("demo", "extension"), (gui, data, x, y) -> {
            extensionDraws.incrementAndGet();
            gui.body("Extension renderer invoked", x, y);
        });
        GuiBook.open(BOOK, "basics", 0);
        require(
            mc.currentScreen instanceof GuiBook && GuiBook.getOpenBook()
                .equals(BOOK),
            "public GUI opens requested book");
        GuiBook gui = (GuiBook) mc.currentScreen;
        screenshot(mc, gui, "reader");
        click(gui, 278, 22);
        require(BookData.contains(BOOK, "bookmarks", "basics"), "real external tab click adds bookmark");
        key(gui, '\0', org.lwjgl.input.Keyboard.KEY_B);
        screenshot(mc, gui, "bookshelf");
        require(
            field(gui, "view").toString()
                .contains("@books"),
            "bookshelf shortcut navigates to multi-book shelf");
        key(gui, '\0', org.lwjgl.input.Keyboard.KEY_HOME);
        int editorX = 20 + ((Integer) field(gui, "maxScale") > 2 ? 2 : 1) * 15;
        click(gui, editorX + 5, 123);
        require((Boolean) field(gui, "editing"), "creative landing icon activates live editor");
        GuiTextField editor = (GuiTextField) field(gui, "editor");
        editor.setText("$(l)Live editor$()$(br2)$(l:basics)Linked text$(/l)");
        screenshot(mc, gui, "editor");
        key(gui, '\0', org.lwjgl.input.Keyboard.KEY_BACK);
        require(
            !(Boolean) field(gui, "editing") && mc.currentScreen == gui,
            "Backspace leaves unfocused editor through reader history");
        gui.openLink("basics#tail");
        screenshot(mc, gui, "extension");
        require(extensionDraws.get() > 0, "registered extension renderer executes in real page draw");
        gui.openLink("basics");
        screenshot(mc, gui, "recipes-before");
        key(gui, '\0', org.lwjgl.input.Keyboard.KEY_NEXT);
        screenshot(mc, gui, "recipes");
        verifyNativeCraftingInputs(mc, gui);
        require(((Integer) method(field(gui, "view"), "page")) == 1, "keyboard next-page navigation");
        key(gui, '\0', org.lwjgl.input.Keyboard.KEY_PRIOR);
        require(((Integer) method(field(gui, "view"), "page")) == 0, "keyboard previous-page navigation");
        GuiBook.open(BOOK, "basics", 6);
        gui = (GuiBook) mc.currentScreen;
        screenshot(mc, gui, "entity-template");
        Object pageRenderer = field(gui, "pages");
        require(
            ((java.util.Map<?, ?>) field(pageRenderer, "entities")).values()
                .stream()
                .anyMatch(net.minecraft.entity.passive.EntityPig.class::isInstance),
            "generic entity page creates actual pig");
        require(componentDraws.get() > 0, "template resolves variables and dispatches registered component");
        GuiBook.open(BOOK, "basics", 8);
        gui = (GuiBook) mc.currentScreen;
        screenshot(mc, gui, "machine-recipe");
        Method find = BookRecipeRegistry.class.getDeclaredMethod("find", String.class, String.class);
        find.setAccessible(true);
        BookRecipeRegistry.Recipe adapted = (BookRecipeRegistry.Recipe) find.invoke(null, "demo:adapter", "blasting");
        require(
            adapted.output()
                .getItem() == Items.gold_ingot
                && adapted.inputs()
                    .size() == 1,
            "machine page uses registered adapter input and output");
        mc.displayGuiScreen(null);
        GuiBook.open(BOOK, null, 0);
        require(
            BookData.lastEntry(BOOK)
                .equals("basics"),
            "close and reopen retains entry");
        mc.displayGuiScreen(null);
    }

    private void verifyLayout(Minecraft mc) throws Exception {
        com.google.gson.JsonObject metadata = new com.google.gson.JsonObject();
        metadata.addProperty("i18n", false);
        metadata.addProperty("pamphlet", true);
        metadata.addProperty("version", "0");
        metadata.addProperty("subtitle", "Layout options");
        com.google.gson.JsonObject page = new com.google.gson.JsonObject();
        page.addProperty("type", "text");
        page.addProperty("text", "$(l:chapter)Clickable chapter text$(/l) ".repeat(60));
        Entry chapter = new Entry("chapter", "main", "Pamphlet chapter", "minecraft:book", 0, List.of(page));
        BookContents contents = new BookContents(
            "Layout manual",
            "Pamphlet landing",
            List.of(new BookContents.Category("main", "Main", "Layout tests", "minecraft:book", 0)),
            List.of(chapter),
            new ResourceLocation("demo", "layout"),
            metadata);
        var constructor = GuiBook.class.getDeclaredConstructor(BookContents.class, boolean.class);
        constructor.setAccessible(true);
        GuiBook gui = constructor.newInstance(contents, false);
        mc.displayGuiScreen(gui);
        screenshot(mc, gui, "pamphlet");
        click(gui, 151, 22);
        require(
            gui.entryId()
                .equals("chapter"),
            "pamphlet landing directly opens its chapter");
        screenshot(mc, gui, "overflow-default-resize");
        require(((int[]) field(gui, "scrollLimit"))[0] == 0, "default long text follows upstream RESIZE");
        metadata.addProperty("text_overflow_mode", "SCROLL");
        screenshot(mc, gui, "overflow-scroll");
        require(((int[]) field(gui, "scrollLimit"))[0] > 0, "explicit SCROLL keeps long text scrollable");
        for (String mode : List.of("TRUNCATE", "RESIZE", "OVERFLOW")) {
            metadata.addProperty("text_overflow_mode", mode);
            screenshot(mc, gui, "overflow-" + mode.toLowerCase(java.util.Locale.ROOT));
            require(((int[]) field(gui, "scrollLimit"))[0] == 0, mode + " does not retain scroll offset");
            require(GL11.glGetError() == GL11.GL_NO_ERROR, mode + " text leaves valid GL state");
            if (mode.equals("RESIZE")) {
                boolean smallLink = false;
                for (Object hit : (List<?>) field(gui, "hits")) {
                    int height = (Integer) method(hit, "height");
                    int hitX = (Integer) method(hit, "x");
                    int hitY = (Integer) method(hit, "y");
                    int left = (Integer) field(gui, "left"), top = (Integer) field(gui, "top");
                    if (height < 9 && height > 0
                        && hitX >= left + 15
                        && hitX < left + 131
                        && hitY >= top + 40
                        && hitY < top + 174) smallLink = true;
                }
                require(smallLink, "resized text also scales its clickable link rectangles");
            }
        }
        mc.displayGuiScreen(null);
    }

    private void verifyNativeCraftingInputs(Minecraft mc, GuiBook gui) throws Exception {
        for (Object value : net.minecraft.item.crafting.CraftingManager.getInstance()
            .getRecipeList()) {
            if (value instanceof net.minecraft.item.crafting.IRecipe nativeRecipe
                && nativeRecipe.getRecipeOutput() != null
                && nativeRecipe.getRecipeOutput()
                    .getItem() == Item.getItemFromBlock(Blocks.crafting_table)) {
                Object[] raw = value instanceof net.minecraftforge.oredict.ShapedOreRecipe ore ? ore.getInput()
                    : value instanceof net.minecraft.item.crafting.ShapedRecipes shaped ? shaped.recipeItems
                        : new Object[0];
                System.out.println(
                    "PATCHOULI_NATIVE_RECIPE class=" + value.getClass()
                        .getName()
                        + " raw="
                        + java.util.Arrays.deepToString(raw)
                        + " types="
                        + java.util.Arrays.stream(raw)
                            .map(
                                input -> input == null ? "null"
                                    : input.getClass()
                                        .getName())
                            .toList());
                break;
            }
        }
        BookRecipeRegistry.Recipe recipe = BookRecipeRegistry.find("minecraft:crafting_table", "crafting");
        require(
            recipe != null && recipe.width() == 2
                && recipe.inputs()
                    .size() == 4,
            "native crafting table resolves its 2x2 shaped recipe");
        List<ItemStack> oreCandidates = net.minecraftforge.oredict.OreDictionary.getOres("plankWood");
        BookRecipeRegistry.Recipe oreAdapter = new BookRecipeRegistry.Recipe(
            List.of(oreCandidates),
            1,
            new ItemStack(Blocks.crafting_table));
        List<ItemStack> copiedCandidates = oreAdapter.inputs()
            .get(0);
        require(
            !oreCandidates.isEmpty() && copiedCandidates.size() == oreCandidates.size()
                && copiedCandidates.get(0) != oreCandidates.get(0)
                && copiedCandidates.get(0)
                    .isItemEqual(oreCandidates.get(0)),
            "public recipe adapter preserves and detaches native ore dictionary candidate lists");
        double scaleX = (double) mc.displayWidth / gui.width;
        double scaleY = (double) mc.displayHeight / gui.height;
        // PageCrafting: page origin (15,18), recipe offset (9,4), first ingredient offset (3,3).
        int x = (Integer) field(gui, "left") + 27;
        int y = (Integer) field(gui, "top") + 25;
        for (int index = 0; index < recipe.inputs()
            .size(); index++) {
            List<ItemStack> alternatives = recipe.inputs()
                .get(index);
            System.out.println("PATCHOULI_CRAFTING_INPUT slot=" + index + " alternatives=" + alternatives);
            require(
                !alternatives.isEmpty() && alternatives.stream()
                    .allMatch(
                        stack -> stack != null && stack.getItem() == Item.getItemFromBlock(Blocks.planks)
                            && stack.stackSize > 0),
                "native crafting table input " + index + " contains actual planks");
            java.util.Set<Integer> colors = new java.util.HashSet<>();
            int left = (int) Math.round((x + index % 2 * 19 + 1) * scaleX);
            int top = (int) Math.round((y + index / 2 * 19 + 1) * scaleY);
            int width = (int) Math.round(14 * scaleX);
            int height = (int) Math.round(14 * scaleY);
            for (int py = top; py < top + height; py++) {
                for (int px = left; px < left + width; px++) colors.add(lastScreenshot.getRGB(px, py));
            }
            System.out.println("PATCHOULI_CRAFTING_GPU slot=" + index + " colors=" + colors.size());
            require(colors.size() > 8, "native crafting table input " + index + " has visible GPU item texture");
        }
    }

    private void click(GuiBook gui, int relativeX, int relativeY) throws Exception {
        gui.drawScreen(-1, -1, 0);
        Method click = GuiBook.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
        click.setAccessible(true);
        float scale = ((Number) field(gui, "scaleFactor")).floatValue();
        click.invoke(
            gui,
            Math.round(((Integer) field(gui, "left") + relativeX) * scale),
            Math.round(((Integer) field(gui, "top") + relativeY) * scale),
            0);
    }

    private static void key(GuiBook gui, char character, int code) throws Exception {
        Method method = GuiBook.class.getDeclaredMethod("keyTyped", char.class, int.class);
        method.setAccessible(true);
        method.invoke(gui, character, code);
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

    private void screenshot(Minecraft mc, GuiScreen gui, String filename) throws Exception {
        mc.entityRenderer.setupOverlayRendering();
        gui.drawScreen(-1, -1, 0);
        int width = mc.displayWidth;
        int height = mc.displayHeight;
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = (y * width + x) * 4;
            image.setRGB(
                x,
                height - 1 - y,
                0xFF000000 | (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | pixels.get(i + 2) & 255);
        }
        lastScreenshot = image;
        Path path = mc.mcDataDir.toPath()
            .resolve("patchouli-screenshots/" + filename + ".png");
        Files.createDirectories(path.getParent());
        ImageIO.write(image, "png", path.toFile());
        require(Files.size(path) > 1000, "nonempty screenshot " + filename);
        System.out.println("PATCHOULI_SCREENSHOT " + path.toAbsolutePath());
    }

    private static Entry entry(BookContents book, String id) {
        return book.entries()
            .stream()
            .filter(
                e -> e.id()
                    .equals(id))
            .findFirst()
            .orElseThrow();
    }

    private static void write(Path root, String name, String content) throws Exception {
        Path path = root.resolve(name);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }

    private static void zip(ZipOutputStream zip, String path, String contents) throws Exception {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(contents.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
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
            // Let this render callback return before Minecraft unloads the integrated world.
            mc.shutdown();
        }
    }
}
