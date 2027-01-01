package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFoxScroll;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollMessage;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** MIT. Real world index, native message codecs and server authority for the UI-08 dimension protocol. */
public final class FoxScrollServerSmoke {

    static final UUID STRANGER = new UUID(70, 99);
    private static int checks;
    private int ticks;
    private boolean done;

    public static void install() {
        FMLCommonHandler.instance()
            .bus()
            .register(new FoxScrollServerSmoke());
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 20) return;
        done = true;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            FakePlayer player = new FakePlayer(world, new GameProfile(new UUID(70, 1), "FoxScrollOwner"));
            verify(world, player);
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.out.println("MAID_UI_FOX_SERVER_FAIL");
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    static void verify(WorldServer world, EntityPlayerMP owner) throws Exception {
        MaidWorldData index = MaidWorldData.get(world);
        NBTTagCompound original = new NBTTagCompound();
        index.writeToNBT(original);
        int originalSlot = owner.inventory.currentItem;
        ItemStack originalHeld = owner.inventory.getStackInSlot(0);
        try {
            populate(world, owner);
            owner.inventory.currentItem = 0;
            ItemStack red = new ItemStack(ModItems.RED_FOX_SCROLL);
            owner.inventory.setInventorySlotContents(0, red);
            FoxScrollListMessage first = roundTrip(new FoxScrollListMessage(owner, false, 0));
            require(first.data.getInteger("Dimension") == 0, "initial list prefers current dimension");
            require(first.data.getInteger("Pages") == 2 && first.data.getInteger("Count") == 7, "per-dimension count");
            require(
                first.data.getTagList("Dimensions", 10)
                    .tagCount() == 12,
                "all owned dimensions summarized");
            checkPage(first, 0, 5);
            checkPage(new FoxScrollListMessage(owner, false, 1, 0), 0, 2);
            require(
                new FoxScrollListMessage(owner, false, Integer.MAX_VALUE, 0).data.getInteger("Page") == 1,
                "large page clamps before multiplication");
            require(
                new FoxScrollListMessage(owner, false, Integer.MIN_VALUE, 0).data.getInteger("Page") == 0,
                "negative page clamps");
            checkPage(new FoxScrollListMessage(owner, false, 0, -1), -1, 2);
            require(
                new FoxScrollListMessage(owner, false, 0, 99999).data.getInteger("Dimension") == 0,
                "unknown dimension falls back without loading a world");
            FoxScrollListMessage reply = (FoxScrollListMessage) handle(
                roundTrip(new FoxScrollMessage(1, "", 0, 73)),
                owner);
            checkPage(reply, 0, 2);
            require(reply.data.getInteger("RequestId") == 73, "page reply echoes the client request");
            require(!new FoxScrollListMessage(owner, false, 0).data.hasKey("RequestId"), "initial open has no request");
            require(reply.data.getInteger("Page") == 1, "request codec preserves dimension and page");
            checkPage((FoxScrollListMessage) handle(roundTrip(new FoxScrollMessage(0, "")), owner), 0, 5);
            require(
                handle(roundTrip(new FoxScrollMessage(0, "bad-uuid", 0)), owner) == null,
                "malformed UUID rejected");
            require(ItemFoxScroll.getTrackInfo(red) == null, "malformed target cannot write tracking NBT");
            handle(roundTrip(new FoxScrollMessage(0, id(90).toString(), 0)), owner);
            require(ItemFoxScroll.getTrackInfo(red) == null, "foreign-owner UUID rejected");
            handle(roundTrip(new FoxScrollMessage(0, id(1).toString(), -1)), owner);
            require(ItemFoxScroll.getTrackInfo(red) == null, "stale dimension rejected");
            handle(roundTrip(new FoxScrollMessage(0, id(1).toString(), 0)), owner);
            require(
                new ItemFoxScroll.TrackInfo(0, 12, 64, -9).equals(ItemFoxScroll.getTrackInfo(red)),
                "tracking uses server index and floor coordinates");
            NBTTagCompound before = (NBTTagCompound) red.getTagCompound()
                .copy();
            handle(roundTrip(new FoxScrollMessage(0, id(80).toString(), 0)), owner);
            require(before.equals(red.getTagCompound()), "red scroll cannot track a tombstone");
            owner.inventory.setInventorySlotContents(0, new ItemStack(Items.stick));
            require(handle(new FoxScrollMessage(0, "", 0), owner) == null, "request requires held scroll");
            handle(new FoxScrollMessage(0, id(1).toString(), 0), owner);
            require(
                !owner.getHeldItem()
                    .hasTagCompound(),
                "non-scroll target cannot receive tracking NBT");
            ItemStack white = new ItemStack(ModItems.WHITE_FOX_SCROLL);
            owner.inventory.setInventorySlotContents(0, white);
            FoxScrollListMessage tombstones = (FoxScrollListMessage) handle(new FoxScrollMessage(0, "", 0), owner);
            checkPage(tombstones, 0, 1);
            require(tombstones.data.getBoolean("Tombstones"), "white scroll uses tombstone index");
            handle(new FoxScrollMessage(0, id(1).toString(), 0), owner);
            require(ItemFoxScroll.getTrackInfo(white) == null, "white scroll cannot track a live maid");
            handle(new FoxScrollMessage(0, id(80).toString(), 0), owner);
            require(ItemFoxScroll.getTrackInfo(white) != null, "white scroll can track own tombstone");
            FakePlayer noEntries = new FakePlayer(world, new GameProfile(new UUID(70, 123), "FoxScrollEmpty"));
            FoxScrollListMessage empty = roundTrip(new FoxScrollListMessage(noEntries, false, Integer.MAX_VALUE));
            require(!empty.data.getBoolean("HasDimension"), "empty index has no selected dimension");
            require(
                empty.data.getInteger("Pages") == 1 && empty.data.getInteger("Page") == 0,
                "empty index retains valid page bounds");
            require(
                empty.data.getTagList("Entries", 10)
                    .tagCount() == 0
                    && empty.data.getTagList("Dimensions", 10)
                        .tagCount() == 0,
                "empty owner sees no other records");
            if (owner instanceof FakePlayer) verifyMovedTarget(world, owner, index);
            System.out.println("MAID_UI_FOX_SERVER_PASS checks=" + checks + " dimensions=12 maxCards=5 codecs=2");
        } finally {
            index.readFromNBT(original);
            owner.inventory.setInventorySlotContents(0, originalHeld);
            owner.inventory.currentItem = originalSlot;
        }
    }

    private static void verifyMovedTarget(WorldServer world, EntityPlayerMP owner, MaidWorldData index)
        throws Exception {
        world.theChunkProviderServer.loadChunk(2, 2);
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(35.5, 84, 35.5);
        maid.setMaidOwner(owner);
        index.track(maid);
        ItemStack scroll = new ItemStack(ModItems.RED_FOX_SCROLL);
        owner.inventory.setInventorySlotContents(0, scroll);
        FoxScrollMessage pending = roundTrip(
            new FoxScrollMessage(
                0,
                maid.getUniqueID()
                    .toString(),
                0));
        maid.setPosition(38.75, 82, 36.25);
        index.track(maid);
        handle(pending, owner);
        require(
            new ItemFoxScroll.TrackInfo(0, 38, 82, 36).equals(ItemFoxScroll.getTrackInfo(scroll)),
            "latest position");
        ItemStack slab = new ItemStack(ModItems.SMART_SLAB_HAS_MAID);
        AbstractStoreMaidItem.storeMaidData(slab, maid);
        NBTTagList entries = new NBTTagList();
        entries.appendTag(
            new MaidWorldData.Entry(
                maid.getUniqueID(),
                owner.getUniqueID()
                    .toString(),
                "missing",
                false,
                1234567,
                7,
                80,
                9).write());
        NBTTagCompound data = new NBTTagCompound();
        data.setTag("Entries", entries);
        index.readFromNBT(data);
        scroll.setTagCompound(null);
        handle(pending, owner);
        require(ItemFoxScroll.getTrackInfo(scroll) == null, "reject dimension changed during selection");
        owner.inventory.setInventorySlotContents(0, slab);
        ItemStack original = slab.copy();
        require(
            !slab.getItem()
                .onItemUse(slab, owner, world, 36, 80, 36, 1, 0, 0, 0),
            "unknown dimension blocks release");
        require(owner.getHeldItem() == slab && ItemStack.areItemStacksEqual(original, slab), "keep stored data");
        index.remove(maid.getUniqueID());
        require(
            slab.getItem()
                .onItemUse(slab, owner, world, 36, 80, 36, 1, 0, 0, 0),
            "release after stale entry removed");
        require(
            owner.getHeldItem()
                .getItem() == ModItems.SMART_SLAB_EMPTY && index.hasLiveMaid(maid.getUniqueID()),
            "successful release preserves identity and returns empty slab");
    }

    static void populate(WorldServer world, EntityPlayerMP owner) {
        NBTTagList entries = new NBTTagList();
        for (int i = 0; i < 7; i++) append(entries, owner.getUniqueID(), i + 1, false, 0, "Overworld maid " + (i + 1));
        for (int i = 0; i < 2; i++) append(entries, owner.getUniqueID(), i + 20, false, -1, "Nether maid " + (i + 1));
        for (int i = 1; i <= 10; i++) append(entries, owner.getUniqueID(), i + 30, false, i, "Other maid " + i);
        append(entries, owner.getUniqueID(), 80, true, 0, "Owner tombstone");
        append(entries, STRANGER, 90, false, 0, "Foreign maid must stay private");
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Entries", entries);
        MaidWorldData.get(world)
            .readFromNBT(tag);
    }

    static UUID id(int value) {
        return new UUID(71, value);
    }

    private static void append(NBTTagList list, UUID owner, int id, boolean tombstone, int dimension, String name) {
        list.appendTag(
            new MaidWorldData.Entry(id(id), owner.toString(), name, tombstone, dimension, 12.75 + id - 1, 64.25, -8.25)
                .write());
    }

    private static void checkPage(FoxScrollListMessage message, int dimension, int count) {
        NBTTagList entries = message.data.getTagList("Entries", 10);
        require(entries.tagCount() == count, "page card count " + count);
        for (int i = 0; i < entries.tagCount(); i++) {
            NBTTagCompound entry = entries.getCompoundTagAt(i);
            require(entry.getInteger("Dimension") == dimension, "page never mixes dimensions");
            require(!entry.hasKey("Owner"), "owner UUID stripped from response");
            require(
                !entry.getString("Name")
                    .startsWith("Foreign"),
                "foreign entry omitted");
        }
    }

    private static IMessage handle(FoxScrollMessage request, EntityPlayerMP owner) throws Exception {
        Method method = FoxScrollMessage.Handler.class
            .getDeclaredMethod("handle", FoxScrollMessage.class, EntityPlayerMP.class);
        method.setAccessible(true);
        return (IMessage) method.invoke(new FoxScrollMessage.Handler(), request, owner);
    }

    private static FoxScrollMessage roundTrip(FoxScrollMessage original) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            original.toBytes(buffer);
            FoxScrollMessage copy = new FoxScrollMessage();
            copy.fromBytes(buffer);
            require(!buffer.isReadable(), "request codec consumes all bytes");
            return copy;
        } finally {
            buffer.release();
        }
    }

    private static FoxScrollListMessage roundTrip(FoxScrollListMessage original) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            original.toBytes(buffer);
            FoxScrollListMessage copy = new FoxScrollListMessage();
            copy.fromBytes(buffer);
            require(original.data.equals(copy.data), "response codec keeps bounded page and summaries");
            return copy;
        } finally {
            buffer.release();
        }
    }

    private static void require(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
}
