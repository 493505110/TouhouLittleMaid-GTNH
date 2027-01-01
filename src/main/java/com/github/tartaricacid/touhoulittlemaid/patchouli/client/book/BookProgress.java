package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;

import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Category;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents.Entry;
import com.google.gson.JsonObject;

// PORT: Patchouli client/base/ClientAdvancements.java and BookEntry/BookCategory lock evaluation.
// 1.7.10 has achievements, not advancements. Read the native synchronized StatFileWriter, never
// award achievements for opening a page or infer server progress from client book read-state.
public final class BookProgress {

    private BookProgress() {}

    public static void setFlag(String flag, boolean value) {
        PatchouliAPI.setConfigFlag(flag, value);
    }

    public static boolean getFlag(String flag) {
        return PatchouliAPI.getConfigFlag(flag);
    }

    public static boolean allowed(JsonObject data) {
        return PatchouliAPI.getConfigFlag(BookContents.text(data, "flag"));
    }

    public static boolean allowed(Category category) {
        return allowed(category.data());
    }

    public static boolean unlocked(Entry entry) {
        return allowed(entry.data()) && unlocked(entry.data());
    }

    public static boolean visible(Entry entry) {
        return allowed(entry.data()) && (!BookContents.bool(entry.data(), "secret") || unlocked(entry));
    }

    public static boolean unlocked(BookContents book, Entry entry) {
        return allowed(entry.data()) && categoryChain(book, entry.category(), true)
            && ((!advancementsEnabled(book) && !BookContents.bool(entry.data(), "secret")) || unlocked(entry.data()));
    }

    public static boolean visible(BookContents book, Entry entry) {
        return allowed(entry.data()) && categoryChain(book, entry.category(), false)
            && (!BookContents.bool(entry.data(), "secret") || unlocked(book, entry));
    }

    private static boolean categoryChain(BookContents book, String id, boolean requireUnlocked) {
        java.util.Set<String> visited = new java.util.HashSet<>();
        while (!id.isEmpty()) {
            if (!visited.add(id)) return false;
            String current = id;
            Category category = book.categories()
                .stream()
                .filter(
                    c -> c.id()
                        .equals(current))
                .findFirst()
                .orElse(null);
            if (category == null || !allowed(category)) return false;
            if ((requireUnlocked || BookContents.bool(category.data(), "secret")) && advancementsEnabled(book)
                && !unlocked(category.data())) return false;
            id = category.parent();
        }
        return true;
    }

    public static boolean advancementsEnabled(BookContents book) {
        return !getFlag("advancements_disabled") && !getFlag("advancements_disabled_" + book.id());
    }

    public static boolean unlocked(JsonObject data) {
        String requirement = BookContents.text(data, "advancement");
        if (requirement.isEmpty()) requirement = BookContents.text(data, "achievement");
        return requirement.isEmpty() || hasAchievement(requirement);
    }

    public static List<JsonObject> visiblePages(Entry entry) {
        return entry.pages()
            .stream()
            .filter(BookProgress::allowed)
            .filter(BookProgress::unlocked)
            .toList();
    }

    public static List<JsonObject> visiblePages(BookContents book, Entry entry) {
        return entry.pages()
            .stream()
            .filter(BookProgress::allowed)
            .filter(page -> !advancementsEnabled(book) || unlocked(page))
            .toList();
    }

    public static boolean unlocked(BookContents book, Category category) {
        if (!allowed(category)) return false;
        if (!categoryChain(book, category.id(), true)) return false;
        List<Entry> entries = book.entries()
            .stream()
            .filter(
                e -> e.category()
                    .equals(category.id()))
            .filter(e -> allowed(e.data()))
            .toList();
        List<Category> children = book.categories()
            .stream()
            .filter(
                c -> c.parent()
                    .equals(category.id()))
            .filter(BookProgress::allowed)
            .toList();
        if (entries.isEmpty() && children.isEmpty()) return true;
        return entries.stream()
            .anyMatch(entry -> unlocked(book, entry))
            || children.stream()
                .anyMatch(child -> unlocked(book, child));
    }

    public static boolean visible(BookContents book, Category category) {
        return categoryChain(book, category.id(), false)
            && (!BookContents.bool(category.data(), "secret") || unlocked(book, category));
    }

    public static boolean hasAchievement(String id) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (PatchouliAPI.hasUnlockCondition(id)) return PatchouliAPI.testUnlockCondition(id, minecraft.thePlayer);
        if (minecraft.thePlayer == null) return false;
        StatBase stat = StatList.func_151177_a(id);
        if (stat == null && id.contains(":")) {
            String[] parts = id.split(":", 2);
            stat = StatList.func_151177_a("achievement." + parts[0] + "." + parts[1].replace('/', '.'));
            // Maid's 1.20 folders are organizational; the port's registered IDs use the final path segment.
            if (stat == null && parts[0].equals("touhou_little_maid")) {
                stat = StatList
                    .func_151177_a("achievement." + parts[0] + "." + parts[1].substring(parts[1].lastIndexOf('/') + 1));
            }
            if (stat == null && parts[0].equals("minecraft")) stat = StatList.func_151177_a("achievement." + parts[1]);
        }
        return stat instanceof Achievement achievement && minecraft.thePlayer.getStatFileWriter()
            .hasAchievementUnlocked(achievement);
    }
}
