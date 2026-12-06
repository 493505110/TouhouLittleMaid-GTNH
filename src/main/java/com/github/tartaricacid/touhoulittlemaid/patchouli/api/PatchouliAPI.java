package com.github.tartaricacid.touhoulittlemaid.patchouli.api;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.OpenPatchouliBookMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.Loader;

// PORT: Patchouli api/PatchouliAPI.java — common-safe registry and Forge 1.7.10 book-stack contracts.
// This port intentionally lives in the maid namespace: it does not impersonate the modern Patchouli mod.
public final class PatchouliAPI {

    private static final PatchouliAPI INSTANCE = new PatchouliAPI();

    private static final Set<ResourceLocation> BOOKS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Boolean> FLAGS = new ConcurrentHashMap<>();
    private static final Map<String, Predicate<EntityPlayer>> UNLOCKS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Map<String, RecipeMapping>> RECIPE_MAPPINGS = new ConcurrentHashMap<>();

    private PatchouliAPI() {}

    public static PatchouliAPI get() {
        return INSTANCE;
    }

    public static boolean isStub() {
        return false;
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void registerCommand(String name,
        java.util.function.Function<com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.StyleStack, String> handler) {
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser
            .registerCommand(name, handler);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void registerFunction(String name,
        java.util.function.BiFunction<String, com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser.StyleStack, String> handler) {
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.text.BookTextParser
            .registerFunction(name, handler);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void registerMultiblock(ResourceLocation id,
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock multiblock) {
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection
            .register(id, multiblock);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.BookMultiblock getMultiblock(
        ResourceLocation id) {
        return com.github.tartaricacid.touhoulittlemaid.patchouli.client.multiblock.MultiblockProjection.get(id);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void registerPage(ResourceLocation id,
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPageRegistry.Renderer renderer) {
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPageRegistry.registerPage(id, renderer);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void registerComponent(ResourceLocation id,
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPageRegistry.Renderer renderer) {
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPageRegistry
            .registerComponent(id, renderer);
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void registerTemplateAsBuiltin(ResourceLocation id,
        java.util.function.Supplier<java.io.InputStream> source) {
        com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.template.TemplateEngine
            .registerBuiltin(id, source);
    }

    public static void registerBook(ResourceLocation id) {
        BOOKS.add(Objects.requireNonNull(id, "book"));
    }

    public static Set<ResourceLocation> getBookIds() {
        return Set.copyOf(BOOKS);
    }

    public static void setConfigFlag(String flag, boolean value) {
        FLAGS.put(
            flag.trim()
                .toLowerCase(Locale.ROOT),
            value);
    }

    public static boolean getConfigFlag(String flag) {
        String value = flag.trim()
            .toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return true;
        if (value.startsWith("&") || value.startsWith("|")) {
            boolean and = value.charAt(0) == '&';
            for (String token : value.substring(1)
                .split(",")) {
                boolean result = getConfigFlag(token);
                if (result != and) return !and;
            }
            return and;
        }
        if (value.startsWith("!")) return !getConfigFlag(value.substring(1));
        Boolean explicit = FLAGS.get(value);
        if (explicit != null) return explicit;
        if (value.startsWith("mod:")) return Loader.isModLoaded(value.substring(4));
        if (value.equals("debug")) return Boolean.TRUE
            .equals(net.minecraft.launchwrapper.Launch.blackboard.get("fml.deobfuscatedEnvironment"));
        return false;
    }

    /** A custom authoritative condition can inspect synchronized player data. It must not mutate the world. */
    public static void registerUnlockCondition(ResourceLocation id, Predicate<EntityPlayer> predicate) {
        UNLOCKS.put(id.toString(), Objects.requireNonNull(predicate, "predicate"));
    }

    public static boolean hasUnlockCondition(String id) {
        return UNLOCKS.containsKey(id);
    }

    public static boolean testUnlockCondition(String id, EntityPlayer player) {
        Predicate<EntityPlayer> condition = UNLOCKS.get(id);
        return condition != null && player != null && condition.test(player);
    }

    public static ItemStack getBookStack(ResourceLocation book) {
        ItemStack result = new ItemStack(ModItems.MEMORIZABLE_GENSOKYO);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("PatchouliBook", book.toString());
        result.setTagCompound(tag);
        return result;
    }

    public static ResourceLocation getBookId(ItemStack stack) {
        if (stack != null && stack.hasTagCompound()) {
            NBTTagCompound tag = stack.getTagCompound();
            String id = tag.getString("PatchouliBook");
            if (id.isEmpty()) id = tag.getString("patchouli:book");
            if (!id.isEmpty()) return new ResourceLocation(id);
        }
        return new ResourceLocation(TouhouLittleMaid.MOD_ID, "memorizable_gensokyo");
    }

    /** Client opens locally; the common proxy remains a no-op on a dedicated server. */
    public static void openBookGUI(ResourceLocation book) {
        TouhouLittleMaid.PROXY.openPatchouliBook(book, null, 0);
    }

    public static void openBookEntry(ResourceLocation book, ResourceLocation entry, int page) {
        TouhouLittleMaid.PROXY.openPatchouliBook(book, entry.toString(), Math.max(0, page));
    }

    /** Server-authoritative opening; the receiving client schedules the GUI on its own thread. */
    public static void openBookGUI(EntityPlayerMP player, ResourceLocation book) {
        CommonProxy.NETWORK
            .sendTo(new OpenPatchouliBookMessage(book, null, 0), Objects.requireNonNull(player, "player"));
    }

    public static void openBookEntry(EntityPlayerMP player, ResourceLocation book, ResourceLocation entry, int page) {
        CommonProxy.NETWORK.sendTo(
            new OpenPatchouliBookMessage(
                book,
                Objects.requireNonNull(entry, "entry")
                    .toString(),
                page),
            Objects.requireNonNull(player, "player"));
    }

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static ResourceLocation getOpenBookGui() {
        return com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.GuiBook.getOpenBook();
    }

    /** Item metadata -1 is a wildcard; exact mappings take precedence. Pages are zero based. */
    public static void registerRecipeMapping(ResourceLocation book, ItemStack stack, ResourceLocation entry, int page) {
        if (stack == null || stack.getItem() == null || page < 0)
            throw new IllegalArgumentException("Invalid recipe mapping");
        registerBook(book);
        RECIPE_MAPPINGS.computeIfAbsent(book, ignored -> new ConcurrentHashMap<>())
            .put(stackKey(stack), new RecipeMapping(entry, page));
    }

    public static RecipeMapping getRecipeMapping(ResourceLocation book, ItemStack stack) {
        Map<String, RecipeMapping> mappings = RECIPE_MAPPINGS.getOrDefault(book, Map.of());
        RecipeMapping exact = mappings.get(stackKey(stack));
        if (exact != null || stack == null) return exact;
        String name = Item.itemRegistry.getNameForObject(stack.getItem());
        RecipeMapping wildcard = mappings.get(name + ":-1");
        return wildcard != null ? wildcard : mappings.get(name + ":32767");
    }

    private static String stackKey(ItemStack stack) {
        return stack == null ? "" : Item.itemRegistry.getNameForObject(stack.getItem()) + ":" + stack.getItemDamage();
    }

    public record RecipeMapping(ResourceLocation entry, int page) {}
}
