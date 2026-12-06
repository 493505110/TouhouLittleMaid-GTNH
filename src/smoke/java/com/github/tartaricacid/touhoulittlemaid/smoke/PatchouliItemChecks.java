// MIT. Native book-item metadata, cache and language-reload acceptance.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.Language;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;
import com.google.gson.JsonObject;

public final class PatchouliItemChecks {

    private static final net.minecraft.util.ResourceLocation BOOK = new net.minecraft.util.ResourceLocation(
        "item_smoke",
        "manual");
    private static final String NAME_KEY = "patchouli.touhou_little_maid.book.name";
    private int checks;

    private PatchouliItemChecks() {}

    public static int run(Minecraft minecraft) throws Exception {
        PatchouliItemChecks checks = new PatchouliItemChecks();
        checks.verify(minecraft);
        System.out.println("PATCHOULI_ITEM_PASS checks=" + checks.checks);
        return checks.checks;
    }

    private void verify(Minecraft mc) throws Exception {
        Path file = mc.mcDataDir.toPath()
            .resolve("patchouli_books/item_smoke/manual/book.json");
        Files.createDirectories(file.getParent());
        write(file, NAME_KEY, "Literal subtitle", "0", false);
        BookRegistry.reload();
        ItemStack stack = PatchouliAPI.getBookStack(BOOK);
        require(
            stack.getDisplayName()
                .equals(NAME_KEY),
            "literal book name honors i18n false");
        List<String> tooltip = tooltip(mc, stack, true);
        require(
            tooltip.stream()
                .anyMatch(line -> line.contains("Literal subtitle")),
            "version zero shows custom subtitle");
        require(
            tooltip.stream()
                .anyMatch(line -> line.contains(BOOK.toString())),
            "advanced tooltip shows book ID");
        require(tooltip(mc, stack, false).size() == 1, "book ID is advanced tooltip information");
        BookRegistry.BookInfo cached = BookRegistry.bookInfo(BOOK);
        write(file, "Reloaded manual", "Unused subtitle", "12", false);
        require(
            stack.getDisplayName()
                .equals(NAME_KEY),
            "item metadata is cached between resource reloads");
        require(BookRegistry.bookInfo(BOOK) == cached, "repeated item lookups reuse cached root metadata");
        mc.refreshResources();
        require(
            stack.getDisplayName()
                .equals("Reloaded manual"),
            "native resource reload invalidates item metadata");
        require(
            tooltip(mc, stack, false).get(0)
                .contains("12"),
            "integer version displays edition information");

        write(file, NAME_KEY, NAME_KEY, "0", true);
        BookRegistry.reload();
        require(
            stack.getDisplayName()
                .equals(StatCollector.translateToLocal(NAME_KEY)),
            "i18n book name uses active language");
        require(
            tooltip(mc, stack, false).get(0)
                .contains(StatCollector.translateToLocal(NAME_KEY)),
            "i18n custom subtitle uses active language");
        cached = BookRegistry.bookInfo(BOOK);
        String before = stack.getDisplayName();
        Language previous = mc.getLanguageManager()
            .getCurrentLanguage();
        Language other = mc.getLanguageManager()
            .getLanguages()
            .stream()
            .filter(
                language -> language.getLanguageCode()
                    .equalsIgnoreCase(
                        previous.getLanguageCode()
                            .equalsIgnoreCase("zh_CN") ? "en_US" : "zh_CN"))
            .findFirst()
            .orElseThrow();
        try {
            mc.getLanguageManager()
                .setCurrentLanguage(other);
            mc.getLanguageManager()
                .onResourceManagerReload(mc.getResourceManager());
            require(
                stack.getDisplayName()
                    .equals(StatCollector.translateToLocal(NAME_KEY)),
                "language reload refreshes translated book name");
            require(
                !stack.getDisplayName()
                    .equals(before),
                "English and Chinese item names differ after language reload");
            require(
                BookRegistry.bookInfo(BOOK) == cached,
                "language changes translate raw metadata without disk reload");
        } finally {
            mc.getLanguageManager()
                .setCurrentLanguage(previous);
            mc.getLanguageManager()
                .onResourceManagerReload(mc.getResourceManager());
        }
        ItemStack legacy = new ItemStack(ModItems.MEMORIZABLE_GENSOKYO);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("patchouli:book", BOOK.toString());
        legacy.setTagCompound(tag);
        require(
            legacy.getDisplayName()
                .equals(stack.getDisplayName()),
            "legacy book tag resolves the same dynamic title");
        JsonObject development = new JsonObject();
        development.addProperty("version", "SNAPSHOT");
        require(
            BookRegistry.subtitle(development)
                .equals(StatCollector.translateToLocal("gui.touhou_little_maid.guide.dev_edition")),
            "development version uses shared subtitle rule");
    }

    private static List<String> tooltip(Minecraft mc, ItemStack stack, boolean advanced) {
        List<String> lines = new ArrayList<>();
        stack.getItem()
            .addInformation(stack, mc.thePlayer, lines, advanced);
        return lines;
    }

    private static void write(Path file, String name, String subtitle, String version, boolean i18n) throws Exception {
        JsonObject metadata = new JsonObject();
        metadata.addProperty("name", name);
        metadata.addProperty("subtitle", subtitle);
        metadata.addProperty("version", version);
        metadata.addProperty("i18n", i18n);
        // The absent entry proves that names do not attempt to load the whole book.
        com.google.gson.JsonArray entries = new com.google.gson.JsonArray();
        entries.add(new com.google.gson.JsonPrimitive("missing"));
        metadata.add("entries", entries);
        Files.writeString(file, metadata.toString(), StandardCharsets.UTF_8);
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
