package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

/** MIT. Real non-Fake EntityPlayerMP#interactWith, actual production bus, inventory and completion. */
public final class DedicatedPotionContainerChecks implements AutoCloseable {

    private static final int X = 896, Y = 80, Z = 896;
    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private final List<Context> contexts = new ArrayList<>();
    private WorldServer world;
    private boolean started, registered, closed, cancelDrops;
    private int cases, checks, interactions, destroyEvents, dropAttempts;

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("Potion container suite runs once");
        this.started = true;
        this.world = world;
        check(
            "all".equals(mode) || "container-merge".equals(mode) || "native-destroy".equals(mode),
            "known potion container mode");
        prepareFloor();
        MinecraftForge.EVENT_BUS.register(this);
        this.registered = true;
        if (!"all".equals(mode)) {
            basic(false, 1, false, "container-merge".equals(mode) ? "merge" : "empty", mode);
        } else {
            for (boolean milk : new boolean[] { false, true }) {
                for (int count : new int[] { 1, 3 }) for (boolean creative : new boolean[] { false, true }) {
                    for (String layout : new String[] { "merge", "empty", "full" })
                        basic(milk, count, creative, layout, mode);
                }
                extension(milk, "swap");
                extension(milk, "exhaust-swap");
                extension(milk, "restore");
                extension(milk, "exception");
                extension(milk, "nested");
                canceledDrop(milk);
            }
            rejected("not-sneaking");
            rejected("splash");
            rejected("stranger");
        }
        System.out.println(
            "MAID_POTION_CONTAINER_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " nativeInteractions="
                + this.interactions
                + " destroyEvents="
                + this.destroyEvents
                + " manualWorldUpdates=0 nativePlayerCompletion=true nestedScopes=true schedulerDriven=false actualSocket=false");
    }

    private void basic(boolean milk, int count, boolean creative, String layout, String mode) {
        Context c = setup(milk, count, creative, layout);
        String label = name(milk) + "-" + count + "-" + (creative ? "creative" : "survival") + "-" + layout;
        try {
            interact(c);
            if ("container-merge".equals(mode)) {
                check(
                    c.player.inventory.mainInventory[0].stackSize == 11,
                    "AUD127 returned container merges existing inventory before selecting an empty slot");
            }
            if ("native-destroy".equals(mode)) {
                check(
                    c.destroys == 1 && c.destroyAfterBus && c.originalPayload && !c.returnedAtDestroy,
                    "AUD127 exhausted potion source completes destruction in the native successful entity branch");
            }
            check(
                c.callbacks == 1 && c.cancelled && c.eventOriginal && c.destroyAtBus == 0,
                label + ": cancelled LOWEST event precedes native destruction and retains event source");
            check(
                c.sourceAtBus == (creative ? count : count - 1),
                label + ": actual listener consumes original source once");
            int destroyed = !creative && count == 1 ? 1 : 0;
            check(c.destroys == destroyed, label + ": exact native depletion event count");
            if (destroyed == 1) {
                check(
                    c.originalPayload && c.destroyAfterBus && !c.returnedAtDestroy,
                    label + ": native target original zero payload is after bus and before return");
                check(
                    c.player.inventory.mainInventory[5] != c.source,
                    label + ": exhausted reference no longer occupies slot");
            } else {
                check(
                    c.player.inventory.mainInventory[5] == c.source
                        && c.source.stackSize == (creative ? count : count - 1),
                    label + ": native creative restoration and stacked remainder retain the original reference");
            }
            int expectedContainers = creative ? ("merge".equals(layout) ? 10 : 0)
                : "full".equals(layout) && count > 1 ? 0 : "merge".equals(layout) ? 11 : 1;
            check(
                containers(c) == expectedContainers,
                label + ": container inventory count matches merge/empty/full routing");
            if (!creative) {
                if ("merge".equals(layout))
                    check(c.player.inventory.mainInventory[0].stackSize == 11, label + ": existing slot wins");
                else if ("empty".equals(layout))
                    check(isContainer(c.player.inventory.mainInventory[0], c), label + ": first empty slot wins");
                else if (count == 1) check(
                    isContainer(c.player.inventory.mainInventory[5], c),
                    label + ": exhausted source is a usable empty slot");
            }
            check(
                c.player.drops == (!creative && count > 1 && "full".equals(layout) ? 1 : 0),
                label + ": only actual overflow drops");
            effects(c, label);
            check(
                c.source.getTagCompound()
                    .getString("potion_container_payload")
                    .equals("same-reference"),
                label + ": source NBT survives");
            passed(label);
        } finally {
            cleanupCase();
        }
    }

    private void extension(boolean milk, String action) {
        Context c = setup(milk, "exhaust-swap".equals(action) ? 3 : 1, false, "merge");
        c.action = action;
        String label = name(milk) + "-" + action;
        try {
            if ("exception".equals(action)) {
                boolean thrown = false;
                try {
                    interact(c);
                } catch (RuntimeException exception) {
                    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                        if ("AUD127 late listener sentinel".equals(cause.getMessage())) thrown = true;
                    }
                }
                check(
                    thrown && c.destroys == 0 && !c.returned,
                    label + ": listener exception exits before native completion");
                c.action = "none";
                c.source = source(milk, 1);
                c.player.inventory.mainInventory[5] = c.source;
                c.callbacks = 0;
                interact(c);
                check(
                    c.destroys == 1 && c.originalPayload && containers(c) == 12,
                    label + ": following real interaction has no abandoned scope or duplicate completion");
            } else {
                interact(c);
                if ("swap".equals(action) || "exhaust-swap".equals(action)) {
                    check(
                        c.destroys == 1 && c.originalPayload
                            && c.destroyAfterBus
                            && !c.returnedAtDestroy
                            && c.player.getHeldItem() == c.replacement
                            && c.source.stackSize == 0
                            && c.player.inventory.mainInventory[5] == null,
                        label
                            + ": exhausted original completes after a listener switches hand without destroying its replacement");
                } else if ("restore".equals(action)) {
                    check(
                        c.destroys == 0 && c.player.getHeldItem() == c.source && c.source.stackSize == 1,
                        label + ": LOWEST restores original count before native comparison");
                } else {
                    check(
                        c.child != null && c.child.destroys == 1
                            && c.child.originalPayload
                            && c.destroys == 1
                            && c.originalPayload
                            && c.player.inventory.mainInventory[5] == null
                            && c.player.inventory.mainInventory[6] == null
                            && containers(c) == 12,
                        label + ": nested same-player native interactions complete their separate original sources");
                }
            }
            effects(c, label);
            passed(label);
        } finally {
            cleanupCase();
        }
    }

    private void canceledDrop(boolean milk) {
        Context c = setup(milk, 3, false, "full");
        this.cancelDrops = true;
        int attempts = this.dropAttempts;
        try {
            interact(c);
            check(
                c.source.stackSize == 2 && c.destroys == 0
                    && containers(c) == 0
                    && c.player.drops == 1
                    && this.dropAttempts == attempts + 1,
                "cancelled overflow keeps upstream one-attempt/no-retry behavior");
            effects(c, "cancelled-drop");
            passed(name(milk) + "-drop-cancelled");
        } finally {
            cleanupCase();
        }
    }

    private void rejected(String control) {
        Context c = setup(false, 1, false, "merge");
        if ("not-sneaking".equals(control)) c.player.setSneaking(false);
        if ("splash".equals(control)) c.source.setItemDamage(16384);
        if ("stranger".equals(control)) c.maid.setMaidOwner(player("PotionOther"));
        try {
            interact(c);
            check(
                c.source.stackSize == 1 && c.player.getHeldItem() == c.source && c.destroys == 0 && containers(c) == 10,
                control + ": decline preserves native source and inventory");
            check(
                c.maid.isPotionActive(Potion.moveSlowdown) && !c.maid.isPotionActive(Potion.waterBreathing),
                control + ": decline does not apply NBT potion effects");
            passed(control + "-control");
        } finally {
            cleanupCase();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onInteract(InteractMaidEvent event) {
        Context c = null;
        for (Context candidate : this.contexts)
            if (candidate.maid == event.getMaid() && candidate.player == event.getPlayer()) c = candidate;
        if (c == null) return;
        ++c.callbacks;
        c.cancelled = event.isCanceled();
        c.eventOriginal = event.getStack() == c.source;
        c.sourceAtBus = c.source.stackSize;
        c.destroyAtBus = c.destroys;
        if ("swap".equals(c.action) || "exhaust-swap".equals(c.action)) {
            if ("exhaust-swap".equals(c.action)) c.source.stackSize = 0;
            c.replacement = new ItemStack(Items.stick);
            c.player.inventory.mainInventory[7] = c.replacement;
            c.player.inventory.currentItem = 7;
        } else if ("restore".equals(c.action)) {
            event.getStack().stackSize = 1;
        } else if ("exception".equals(c.action)) {
            throw new IllegalStateException("AUD127 late listener sentinel");
        } else if ("nested".equals(c.action)) {
            Context child = new Context();
            child.player = c.player;
            child.milk = c.milk;
            child.source = source(c.milk, 1);
            child.maid = maid(c.player);
            c.child = child;
            this.contexts.add(child);
            c.player.inventory.mainInventory[6] = child.source;
            c.player.inventory.currentItem = 6;
            try {
                interact(child);
            } finally {
                c.player.inventory.currentItem = 5;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDestroy(PlayerDestroyItemEvent event) {
        for (Context c : this.contexts) {
            if (event.entityPlayer != c.player || event.original != c.source) continue;
            ++c.destroys;
            ++this.destroyEvents;
            c.originalPayload = event.original == c.source && event.original.stackSize == 0;
            c.destroyAfterBus = c.callbacks == 1;
            c.returnedAtDestroy = c.returned;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onJoin(EntityJoinWorldEvent event) {
        if (event.world != this.world || !(event.entity instanceof EntityItem item) || this.contexts.isEmpty()) return;
        if (item.getEntityItem()
            .getItem() == Items.bucket
            || item.getEntityItem()
                .getItem() == Items.glass_bottle) {
            if (this.cancelDrops) {
                ++this.dropAttempts;
                event.setCanceled(true);
            } else this.fixtures.add(item);
        }
    }

    private void interact(Context c) {
        ++this.interactions;
        c.player.interactWith(c.maid);
        c.returned = true;
    }

    private Context setup(boolean milk, int count, boolean creative, String layout) {
        Context c = new Context();
        c.milk = milk;
        c.player = player("PotionNative");
        c.player.setSneaking(true);
        c.player.capabilities.isCreativeMode = creative;
        for (int i = 0; i < c.player.inventory.mainInventory.length; i++)
            c.player.inventory.mainInventory[i] = new ItemStack(Items.stick, 64);
        if ("merge".equals(layout))
            c.player.inventory.mainInventory[0] = new ItemStack(milk ? Items.bucket : Items.glass_bottle, 10);
        if ("empty".equals(layout)) c.player.inventory.mainInventory[0] = null;
        c.source = source(milk, count);
        c.player.inventory.currentItem = 5;
        c.player.inventory.mainInventory[5] = c.source;
        c.maid = maid(c.player);
        this.contexts.add(c);
        return c;
    }

    private EntityMaid maid(TrackingPlayer player) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(X + 0.5D, Y, Z + 0.5D);
        maid.setNoAi(true);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        maid.setMaidOwner(player);
        maid.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 600, 0));
        PotionEffect incurable = new PotionEffect(Potion.fireResistance.id, 600, 0);
        incurable.setCurativeItems(new ArrayList<ItemStack>());
        maid.addPotionEffect(incurable);
        check(this.world.spawnEntityInWorld(maid), "real maid joins WorldServer");
        this.fixtures.add(maid);
        check(maid.getOwner() == player, "native owner lookup resolves real player");
        return maid;
    }

    private static ItemStack source(boolean milk, int count) {
        ItemStack stack = new ItemStack(milk ? Items.milk_bucket : Items.potionitem, count);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("potion_container_payload", "same-reference");
        NBTTagList effects = new NBTTagList();
        effects.appendTag(
            new PotionEffect(Potion.waterBreathing.id, 600, 1).writeCustomPotionEffectToNBT(new NBTTagCompound()));
        tag.setTag("CustomPotionEffects", effects);
        stack.setTagCompound(tag);
        return stack;
    }

    private void effects(Context c, String label) {
        check(c.maid.isPotionActive(Potion.fireResistance), label + ": custom noncurable effect stays");
        check(
            c.milk ? !c.maid.isPotionActive(Potion.moveSlowdown) && !c.maid.isPotionActive(Potion.waterBreathing)
                : c.maid.isPotionActive(Potion.moveSlowdown) && c.maid.isPotionActive(Potion.waterBreathing),
            label + ": milk cure and NBT drinking potion behavior are retained");
    }

    private static boolean isContainer(ItemStack stack, Context c) {
        return stack != null && stack.getItem() == (c.milk ? Items.bucket : Items.glass_bottle);
    }

    private static int containers(Context c) {
        int result = 0;
        for (ItemStack stack : c.player.inventory.mainInventory) if (isContainer(stack, c)) result += stack.stackSize;
        return result;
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
        check(this.world.spawnEntityInWorld(result), "actual non-Fake player joins WorldServer");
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

    private static String name(boolean milk) {
        return milk ? "milk" : "potion";
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_POTION_CONTAINER_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void cleanupCase() {
        this.cancelDrops = false;
        this.contexts.clear();
        for (Entity fixture : this.fixtures) this.world.removePlayerEntityDangerously(fixture);
        this.fixtures.clear();
        for (EmbeddedChannel channel : this.channels) {
            channel.finish();
            Object packet;
            while ((packet = channel.readOutbound()) != null) ReferenceCountUtil.release(packet);
            while ((packet = channel.readInbound()) != null) ReferenceCountUtil.release(packet);
        }
        this.channels.clear();
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (this.registered) MinecraftForge.EVENT_BUS.unregister(this);
        cleanupCase();
    }

    private static final class Context {

        private TrackingPlayer player;
        private EntityMaid maid;
        private ItemStack source, replacement;
        private Context child;
        private String action = "none";
        private boolean milk, cancelled, eventOriginal, returned, originalPayload, destroyAfterBus, returnedAtDestroy;
        private int callbacks, sourceAtBus, destroyAtBus, destroys;
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int drops;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int id, World world, int x, int y, int z) {}

        @Override
        public EntityItem dropPlayerItemWithRandomChoice(ItemStack stack, boolean random) {
            ++this.drops;
            return super.dropPlayerItemWithRandomChoice(stack, random);
        }
    }
}
