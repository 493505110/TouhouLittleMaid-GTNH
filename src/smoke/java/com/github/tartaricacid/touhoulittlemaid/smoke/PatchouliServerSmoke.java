// MIT. Dedicated-server acceptance of common Patchouli API and packet contracts.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.OpenPatchouliBookMessage;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

@Mod(
    modid = "tlm_patchouli_server_smoke",
    name = "Embedded Patchouli server acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class PatchouliServerSmoke {

    private static final ResourceLocation BOOK = new ResourceLocation("server_smoke", "manual");
    private int ticks;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 20) return;
        try {
            require(
                MinecraftServer.getServer()
                    .isDedicatedServer(),
                "real dedicated server reached its tick loop");
            require(
                FMLCommonHandler.instance()
                    .getEffectiveSide()
                    .isServer(),
                "server effective side");
            require(TouhouLittleMaid.PROXY.getClass() == CommonProxy.class, "dedicated server uses common proxy");
            require(
                MinecraftServer.getServer()
                    .worldServerForDimension(0) != null,
                "native overworld initialized");
            verifyCommonAPI();
            verifyPackets();
            System.out.println("PATCHOULI_SERVER_SMOKE_PASS checks=" + checks + " side=SERVER connection=none");
            finish(true);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("PATCHOULI_SERVER_SMOKE_FAIL " + failure);
            finish(false);
        }
    }

    private void verifyCommonAPI() throws Exception {
        require(PatchouliAPI.get() != null && !PatchouliAPI.isStub(), "real common API initializes");
        Set<String> methods = new HashSet<>();
        // Resolving method descriptors would fail here if client-only signature types survived side stripping.
        Arrays.stream(PatchouliAPI.class.getDeclaredMethods())
            .forEach(method -> methods.add(method.getName()));
        for (String clientMethod : Set.of(
            "registerCommand",
            "registerFunction",
            "registerMultiblock",
            "getMultiblock",
            "registerPage",
            "registerComponent",
            "registerTemplateAsBuiltin",
            "getOpenBookGui")) {
            require(!methods.contains(clientMethod), "client method stripped: " + clientMethod);
        }
        PatchouliAPI.registerBook(BOOK);
        require(
            PatchouliAPI.getBookIds()
                .contains(BOOK),
            "common book registration");
        PatchouliAPI.setConfigFlag(" SERVER_SMOKE:ENABLED ", true);
        require(PatchouliAPI.getConfigFlag("server_smoke:enabled"), "config flag normalized");
        require(PatchouliAPI.getConfigFlag("mod:touhou_little_maid"), "native mod-presence flag");
        require(PatchouliAPI.getConfigFlag("!mod:server_smoke_missing_mod"), "negated missing mod flag");
        require(PatchouliAPI.getConfigFlag("&server_smoke:enabled,!server_smoke:missing"), "AND config flags");
        require(PatchouliAPI.getConfigFlag("|server_smoke:missing,server_smoke:enabled"), "OR config flags");
        PatchouliAPI.setConfigFlag("server_smoke:enabled", false);
        require(!PatchouliAPI.getConfigFlag("server_smoke:enabled"), "config flag update");
        ResourceLocation condition = new ResourceLocation("server_smoke", "condition");
        PatchouliAPI.registerUnlockCondition(condition, player -> true);
        require(PatchouliAPI.hasUnlockCondition(condition.toString()), "common unlock predicate registration");
        require(
            !PatchouliAPI.testUnlockCondition(condition.toString(), null),
            "unlock predicate rejects absent player");
        ItemStack original = PatchouliAPI.getBookStack(BOOK);
        Set<String> itemMethods = new HashSet<>();
        Arrays.stream(
            ModItems.MEMORIZABLE_GENSOKYO.getClass()
                .getDeclaredMethods())
            .forEach(method -> itemMethods.add(method.getName()));
        require(
            !itemMethods.contains("getItemStackDisplayName") && !itemMethods.contains("addInformation"),
            "client book name and tooltip methods stripped on dedicated server");
        require(original.getDisplayName() != null, "server book item name uses safe vanilla fallback");
        require(original.getItem() == ModItems.MEMORIZABLE_GENSOKYO, "registered guide item used");
        require(
            PatchouliAPI.getBookId(original)
                .equals(BOOK),
            "common book stack ID");
        NBTTagCompound saved = new NBTTagCompound();
        original.writeToNBT(saved);
        ItemStack restored = ItemStack.loadItemStackFromNBT(saved);
        require(
            restored != null && PatchouliAPI.getBookId(restored)
                .equals(BOOK),
            "native ItemStack NBT write/read keeps custom book");
        ItemStack legacy = new ItemStack(ModItems.MEMORIZABLE_GENSOKYO);
        NBTTagCompound data = new NBTTagCompound();
        data.setString("patchouli:book", BOOK.toString());
        legacy.setTagCompound(data);
        require(
            PatchouliAPI.getBookId(legacy)
                .equals(BOOK),
            "legacy namespaced book tag");
        ResourceLocation entry = new ResourceLocation("server_smoke", "recipes/iron");
        PatchouliAPI.registerRecipeMapping(BOOK, new ItemStack(Items.iron_ingot), entry, 4);
        PatchouliAPI.RecipeMapping mapping = PatchouliAPI.getRecipeMapping(BOOK, new ItemStack(Items.iron_ingot));
        require(
            mapping != null && mapping.entry()
                .equals(entry) && mapping.page() == 4,
            "common recipe mapping");
        PatchouliAPI.registerRecipeMapping(BOOK, new ItemStack(Items.dye, 1, OreDictionary.WILDCARD_VALUE), entry, 2);
        require(
            PatchouliAPI.getRecipeMapping(BOOK, new ItemStack(Items.dye, 1, 14))
                .page() == 2,
            "wildcard metadata recipe mapping");
        require(
            PatchouliAPI.getRecipeMapping(BOOK, new ItemStack(Items.apple)) == null,
            "unmapped item remains unmapped");
        // These are the API's local-open overloads. The real common proxy safely ignores them.
        // No fake player, connection, sendTo interception, or packet-handler context is installed.
        PatchouliAPI.openBookGUI(BOOK);
        PatchouliAPI.openBookEntry(BOOK, entry, 4);
        require(
            TouhouLittleMaid.PROXY.getClass() == CommonProxy.class,
            "local-open overloads remain safe on dedicated server");
    }

    private void verifyPackets() {
        roundTrip(new OpenPatchouliBookMessage(BOOK, null, 0), null, 0);
        roundTrip(new OpenPatchouliBookMessage(BOOK, "", 0), "", 0);
        roundTrip(
            new OpenPatchouliBookMessage(BOOK, "server_smoke:recipes/iron#result", 8),
            "server_smoke:recipes/iron#result",
            8);
        roundTrip(new OpenPatchouliBookMessage(BOOK, "recipes/iron", -1), "recipes/iron", 0);
        roundTrip(new OpenPatchouliBookMessage(BOOK, "recipes/iron", 1_000_000), "recipes/iron", 1_000_000);
        require(rejected(() -> new OpenPatchouliBookMessage(BOOK, "not an entry", 0)), "invalid entry rejected");
        require(
            rejected(() -> new OpenPatchouliBookMessage(BOOK, "recipes/iron", 1_000_001)),
            "oversized page rejected");
        ByteBuf invalidPage = Unpooled.buffer();
        try {
            ByteBufUtils.writeUTF8String(invalidPage, BOOK.toString());
            invalidPage.writeBoolean(false);
            invalidPage.writeInt(-1);
            require(
                rejected(() -> new OpenPatchouliBookMessage().fromBytes(invalidPage)),
                "negative wire page rejected");
        } finally {
            invalidPage.release();
        }
        ByteBuf invalidLength = Unpooled.buffer();
        try {
            ByteBufUtils.writeVarInt(invalidLength, 513, 2);
            require(
                rejected(() -> new OpenPatchouliBookMessage().fromBytes(invalidLength)),
                "oversized wire string rejected");
        } finally {
            invalidLength.release();
        }
        ByteBuf invalidBook = Unpooled.buffer();
        try {
            ByteBufUtils.writeUTF8String(invalidBook, "UPPER:book");
            invalidBook.writeBoolean(false);
            invalidBook.writeInt(0);
            require(
                rejected(() -> new OpenPatchouliBookMessage().fromBytes(invalidBook)),
                "invalid wire book ID rejected");
        } finally {
            invalidBook.release();
        }
        require(new OpenPatchouliBookMessage.Handler() != null, "packet handler class initializes on server");
    }

    private void roundTrip(OpenPatchouliBookMessage message, String expectedEntry, int expectedPage) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            message.toBytes(buffer);
            OpenPatchouliBookMessage decoded = new OpenPatchouliBookMessage();
            decoded.fromBytes(buffer);
            require(decoded.book.equals(BOOK), "wire book ID round trip");
            require(java.util.Objects.equals(decoded.entry, expectedEntry), "wire nullable entry round trip");
            require(
                decoded.page == expectedPage && buffer.readableBytes() == 0,
                "wire page round trip consumes complete frame");
        } finally {
            buffer.release();
        }
    }

    private static boolean rejected(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return true;
        }
        return false;
    }

    private void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }

    private void finish(boolean pass) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), (pass ? "PASS\n" : "FAIL\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write Patchouli server acceptance result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
