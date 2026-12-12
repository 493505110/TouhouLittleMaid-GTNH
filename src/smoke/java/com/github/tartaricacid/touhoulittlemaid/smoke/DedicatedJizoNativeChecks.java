package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real player interaction and production Jizo listener; snapshots at the cancelled event bus boundary. */
public final class DedicatedJizoNativeChecks implements AutoCloseable {

    private static final int X = 864;
    private static final int Y = 80;
    private static final int Z = 864;
    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private WorldServer world;
    private TrackingPlayer player;
    private EntityMaid observed;
    private ItemStack source;
    private boolean rescue;
    private boolean observing;
    private boolean started;
    private boolean closed;
    private boolean registered;
    private int cases;
    private int checks;
    private int nativeInteractions;
    private int observedBusCallbacks;
    private int observedCancelledCallbacks;
    private int nativeDestroyEvents;
    private int busCalls;
    private boolean busCancelled;
    private boolean busOriginalHeld;
    private boolean busOriginalEvent;
    private int busSourceCount;
    private int destroysAtBus;
    private int destroys;
    private boolean destroyedOriginal;
    private boolean destroyAfterBus;
    private boolean destroyAfterNativeReturn;
    private boolean nativeReturned;
    private boolean destroySawEmptyHand;

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("Jizo native checks run only once");
        this.started = true;
        this.world = world;
        check("all".equals(mode) || "depletion-negative".equals(mode), "known Jizo native mode");
        prepareFloor();
        MinecraftForge.EVENT_BUS.register(this);
        this.registered = true;
        success("survival-depleted", 1, false, false);
        if ("all".equals(mode)) {
            success("survival-rescued", 1, false, true);
            success("survival-stacked", 3, false, false);
            success("creative-single", 1, true, false);
            protectedMaid();
            stranger();
        }
        System.out.println(
            "MAID_JIZO_NATIVE_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " nativeInteractions="
                + this.nativeInteractions
                + " busCallbacks="
                + this.observedBusCallbacks
                + " cancelledBusCallbacks="
                + this.observedCancelledCallbacks
                + " destroyEvents="
                + this.nativeDestroyEvents
                + " manualWorldUpdates=0 nativePlayerCompletion=true cancelledLowestSnapshots=true schedulerDriven=false actualSocket=false");
    }

    private void success(String name, int count, boolean creative, boolean restore) {
        setup(count, creative, true);
        this.rescue = restore;
        try {
            interact();
            check(
                this.busCalls == 1 && this.busCancelled
                    && this.busOriginalEvent
                    && this.busOriginalHeld
                    && this.busSourceCount == count - 1
                    && this.destroysAtBus == 0,
                "survival-depleted".equals(name)
                    ? "AUD126 Jizo depletion remains in the native interaction completion phase"
                    : name + ": cancelled LOWEST callback sees original remainder before native destruction");
            check(this.observed.isMaidInvulnerable(), name + ": production listener grants protection");
            check(this.player.guiOpens == 0, name + ": successful production listener cancels maid GUI");
            int expectedDestroy = !creative && count == 1 && !restore ? 1 : 0;
            check(
                this.destroys == expectedDestroy,
                name + ": native completion destroys exactly the exhausted survival stack");
            if (expectedDestroy == 1) {
                check(
                    this.destroyedOriginal && this.destroyAfterBus
                        && !this.destroyAfterNativeReturn
                        && this.destroySawEmptyHand,
                    name + ": target native destroy payload and event phase are preserved");
                check(
                    this.player.getHeldItem() == null && this.source.stackSize == 0,
                    name + ": native completion leaves exhausted survival hand empty");
            } else {
                int expectedCount = creative ? count : restore ? 1 : count - 1;
                check(
                    this.player.getHeldItem() == this.source && this.source.stackSize == expectedCount,
                    name + ": native completion preserves same reference with correct remainder");
            }
            check(
                this.source.getTagCompound()
                    .getString("jizo_native_payload")
                    .equals("same-reference"),
                name + ": source NBT survives real interaction");
            passed(name);
        } finally {
            cleanupCase();
        }
    }

    private void protectedMaid() {
        setup(1, false, true);
        this.observed.setMaidInvulnerable(true);
        try {
            interact();
            check(
                this.busCalls == 1 && !this.busCancelled
                    && this.busOriginalHeld
                    && this.busOriginalEvent
                    && this.busSourceCount == 1
                    && this.destroysAtBus == 0,
                "protected maid declines Jizo without consuming in the actual event");
            check(
                this.player.getHeldItem() == this.source && this.source.stackSize == 1 && this.destroys == 0,
                "protected maid preserves original held Jizo");
            check(
                this.observed.isMaidInvulnerable() && this.player.guiOpens == 1,
                "protected maid keeps protection and ordinary owner GUI fallback");
            passed("protected-control");
        } finally {
            cleanupCase();
        }
    }

    private void stranger() {
        setup(1, false, false);
        try {
            interact();
            check(this.busCalls == 0 && this.destroys == 0, "non-owner does not enter the owner Jizo event route");
            check(
                !this.observed.isMaidInvulnerable() && this.player.guiOpens == 0,
                "non-owner neither protects nor opens the maid GUI");
            check(
                this.player.getHeldItem() == this.source && this.source.stackSize == 1,
                "non-owner preserves original held Jizo");
            passed("stranger-control");
        } finally {
            cleanupCase();
        }
    }

    private void interact() {
        ++this.nativeInteractions;
        this.player.interactWith(this.observed);
        this.nativeReturned = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onInteract(InteractMaidEvent event) {
        if (!this.observing || event.getMaid() != this.observed || event.getPlayer() != this.player) return;
        ++this.busCalls;
        ++this.observedBusCallbacks;
        this.busCancelled = event.isCanceled();
        if (this.busCancelled) ++this.observedCancelledCallbacks;
        this.busOriginalHeld = this.player.getHeldItem() == this.source;
        this.busOriginalEvent = event.getStack() == this.source;
        this.busSourceCount = event.getStack().stackSize;
        this.destroysAtBus = this.destroys;
        if (this.rescue) event.getStack().stackSize = 1;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDestroy(PlayerDestroyItemEvent event) {
        if (!this.observing || event.entityPlayer != this.player) return;
        ++this.destroys;
        ++this.nativeDestroyEvents;
        this.destroyedOriginal = event.original == this.source && event.original.stackSize == 0;
        this.destroyAfterBus = this.busCalls == 1;
        this.destroyAfterNativeReturn = this.nativeReturned;
        this.destroySawEmptyHand = this.player.getHeldItem() == null;
    }

    private void setup(int count, boolean creative, boolean owner) {
        this.player = player("JizoNative");
        TrackingPlayer actualOwner = owner ? this.player : player("JizoOther");
        this.player.capabilities.isCreativeMode = creative;
        this.player.inventory.currentItem = 0;
        this.source = new ItemStack(ModItems.SUBSTITUTE_JIZO, count);
        this.source.setTagCompound(new NBTTagCompound());
        this.source.getTagCompound()
            .setString("jizo_native_payload", "same-reference");
        this.player.inventory.setInventorySlotContents(0, this.source);
        this.observed = new EntityMaid(this.world);
        this.observed.setPosition(X + 0.5D, Y, Z + 0.5D);
        this.observed.setNoAi(true);
        this.observed.setSitting(true);
        this.observed.setPickupEnabled(false);
        this.observed.setMaidOwner(actualOwner);
        check(this.world.spawnEntityInWorld(this.observed), "actual maid joins native WorldServer");
        this.fixtures.add(this.observed);
        check(this.observed.getOwner() == actualOwner, "real owner resolves from native world registry");
        check(!this.observed.isMaidInvulnerable(), "new maid starts without Jizo protection");
        this.busCalls = 0;
        this.busCancelled = false;
        this.busOriginalHeld = false;
        this.busOriginalEvent = false;
        this.busSourceCount = -1;
        this.destroysAtBus = -1;
        this.destroys = 0;
        this.destroyedOriginal = false;
        this.destroyAfterBus = false;
        this.destroyAfterNativeReturn = false;
        this.nativeReturned = false;
        this.destroySawEmptyHand = false;
        this.rescue = false;
        this.observing = true;
    }

    private TrackingPlayer player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer result = new TrackingPlayer(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(this.world));
        result.setPosition(X + 1.5D, Y, Z + 0.5D);
        NetworkManager network = new NetworkManager(false);
        result.playerNetServerHandler = new NetHandlerPlayServer(server, network, result) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.channels.add(new EmbeddedChannel(network));
        check(this.world.spawnEntityInWorld(result), "actual non-Fake player enters native WorldServer");
        this.fixtures.add(result);
        return result;
    }

    private void prepareFloor() {
        for (int x = X - 2; x <= X + 3; x++) for (int z = Z - 2; z <= Z + 3; z++) {
            this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
            this.world.setBlock(x, Y - 1, z, Blocks.stone, 0, 3);
            for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
        }
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_JIZO_NATIVE_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void cleanupCase() {
        this.observing = false;
        for (Entity fixture : this.fixtures) this.world.removePlayerEntityDangerously(fixture);
        this.fixtures.clear();
        for (EmbeddedChannel channel : this.channels) channel.finish();
        this.channels.clear();
        this.player = null;
        this.observed = null;
        this.source = null;
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (this.registered) MinecraftForge.EVENT_BUS.unregister(this);
        cleanupCase();
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int id, World world, int x, int y, int z) {
            ++this.guiOpens;
        }
    }
}
