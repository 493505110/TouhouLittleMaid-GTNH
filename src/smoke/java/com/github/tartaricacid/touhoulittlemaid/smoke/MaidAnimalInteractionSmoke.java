package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native player interaction regression for non-breeding maids and owner-only leashing. */
@Mod(
    modid = "tlm_maid_animal_interaction_smoke",
    name = "Maid animal interaction regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidAnimalInteractionSmoke {

    private int ticks;
    private int checks;
    private int cases;
    private boolean done;
    private WorldServer world;
    private TrackingPlayer owner;
    private TrackingPlayer stranger;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.theChunkProviderServer.loadChunk(2, 2);
            for (int x = 32; x < 40; x++) for (int z = 32; z < 40; z++) {
                this.world.setBlock(x, 79, z, Blocks.stone);
            }
            this.owner = player("AnimalOwner");
            this.stranger = player("AnimalStranger");
            for (boolean creative : new boolean[] { false, true }) {
                for (int relation = 0; relation < 3; relation++) {
                    wheat(relation, creative);
                    leash(relation, creative);
                }
                tame(creative);
                nativeAnimalControl(creative);
            }
            legacyUnleash();
            breedingContract();
            check(this.cases == 18, "all interaction scenarios completed");
            System.out.println(
                "MAID_ANIMAL_INTERACTION_PASS checks=" + this.checks
                    + " cases="
                    + this.cases
                    + " nativePlayerEntry=true wheat=wild/stranger/owner creative=true leash=owner-only/unleash legacyUnleash=true taming=true nativeCowControl=true child=null guiRouting=captured");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ANIMAL_INTERACTION_FAIL " + failure);
            complete("FAIL");
        }
    }

    // relation: 0 = wild, 1 = another player's maid, 2 = the interacting player's maid.
    private void wheat(int relation, boolean creative) {
        ++this.cases;
        EntityMaid maid = maid(relation != 0);
        TrackingPlayer actor = relation == 2 ? this.owner : this.stranger;
        ItemStack wheat = hold(actor, Items.wheat, creative);
        int previousGuiOpens = actor.guiOpens;
        boolean handled = actor.interactWith(maid);
        check(handled == (relation == 2), "only owner wheat interaction is handled through the maid GUI");
        check(actor.getHeldItem() == wheat && wheat.stackSize == 3, "wheat remains in the real player's inventory");
        check(!maid.isInLove(), "wheat cannot put any maid into love mode");
        check(maid.getGrowingAge() == 0, "wheat does not alter the maid's age");
        check(maid.isTamed() == (relation != 0), "wheat cannot tame a wild maid or change tame state");
        check(
            relation == 0 || this.owner.getUniqueID()
                .toString()
                .equals(maid.func_152113_b()),
            "non-owner wheat cannot change ownership");
        check(actor.guiOpens == previousGuiOpens + (relation == 2 ? 1 : 0), "owner GUI routing remains intact");
        maid.setDead();
    }

    private void leash(int relation, boolean creative) {
        ++this.cases;
        EntityMaid maid = maid(relation != 0);
        TrackingPlayer actor = relation == 2 ? this.owner : this.stranger;
        ItemStack lead = hold(actor, Items.lead, creative);
        int previousGuiOpens = actor.guiOpens;
        boolean expected = relation == 2;
        check(actor.interactWith(maid) == expected, "only the owner can attach a lead through native interactFirst");
        check(maid.getLeashed() == expected, "wild and other-owner maids refuse attachment");
        check(maid.getLeashedToEntity() == (expected ? actor : null), "leash holder is the actual interacting owner");
        check(
            actor.getHeldItem() == lead && lead.stackSize == (expected && !creative ? 2 : 3),
            "native lead consumption and creative stack restoration remain intact");
        check(actor.guiOpens == previousGuiOpens, "leash handling never opens a maid GUI");
        if (expected) {
            check(!maid.allowLeashing(), "already leashed maids retain the native attachment guard");
            ItemStack otherLead = hold(this.stranger, Items.lead, creative);
            check(!this.stranger.interactWith(maid), "a stranger cannot replace the existing holder");
            check(
                otherLead.stackSize == 3 && maid.getLeashedToEntity() == actor,
                "failed replacement preserves lead and holder");
            this.stranger.inventory.setInventorySlotContents(0, null);
            check(!this.stranger.interactWith(maid), "a stranger cannot detach the owner's lead");
            check(maid.getLeashedToEntity() == actor, "failed detachment preserves the holder");
            int dropped = leadDrops();
            actor.inventory.setInventorySlotContents(0, null);
            check(actor.interactWith(maid), "the current owner can detach through the native first interaction layer");
            check(!maid.getLeashed() && maid.getLeashedToEntity() == null, "native detachment clears leash state");
            check(
                leadDrops() == dropped + (creative ? 0 : 1),
                "survival detachment returns one lead; creative returns none");
            check(maid.allowLeashing(), "an owned maid can be leashed again after detachment");
        }
        maid.setDead();
    }

    private void tame(boolean creative) {
        ++this.cases;
        EntityMaid maid = maid(false);
        ItemStack cake = hold(this.stranger, Items.cake, creative);
        check(this.stranger.interactWith(maid), "cake taming still reaches the maid's normal interaction");
        check(maid.isTamed() && maid.isOwnedBy(this.stranger), "taming assigns the interacting player");
        check(cake.stackSize == (creative ? 3 : 2), "taming retains native creative and survival item counts");
        check(!maid.isInLove(), "taming is independent of animal breeding");
        maid.setDead();
    }

    private void nativeAnimalControl(boolean creative) {
        ++this.cases;
        EntityCow cow = new EntityCow(this.world);
        cow.setPosition(36.5D, 80.0D, 36.5D);
        cow.setGrowingAge(0);
        check(this.world.spawnEntityInWorld(cow), "spawn a real cow as the native animal interaction control");
        ItemStack wheat = hold(this.stranger, Items.wheat, creative);
        check(this.stranger.interactWith(cow), "the fixture does not suppress normal animal wheat interactions");
        check(cow.isInLove(), "native cow still enters love mode");
        check(wheat.stackSize == (creative ? 3 : 2), "native cow retains normal wheat costs");
        cow.setDead();
    }

    private void legacyUnleash() {
        ++this.cases;
        EntityMaid maid = maid(false);
        // Simulate an already attached wild maid from before the ownership restriction.
        // This checks the native removal branch; it is not a cross-process NBT reload test.
        maid.setLeashedToEntity(this.stranger, true);
        this.stranger.capabilities.isCreativeMode = false;
        this.stranger.inventory.setInventorySlotContents(0, null);
        int dropped = leadDrops();
        check(!maid.allowLeashing(), "an existing wild leash does not permit another attachment");
        check(this.stranger.interactWith(maid), "the old current holder can still remove a wild maid's existing lead");
        check(!maid.getLeashed() && maid.getLeashedToEntity() == null, "legacy wild leash is cleared");
        check(leadDrops() == dropped + 1, "legacy survival detachment returns its lead");
        ItemStack lead = hold(this.stranger, Items.lead, false);
        check(!this.stranger.interactWith(maid), "the wild maid cannot be leashed again");
        check(lead.stackSize == 3 && !maid.getLeashed(), "refused reattachment consumes nothing");
        maid.setDead();
    }

    private void breedingContract() {
        ++this.cases;
        EntityMaid maid = maid(false);
        check(!maid.isBreedingItem(new ItemStack(Items.wheat)), "maid food predicate refuses native wheat");
        check(!maid.isBreedingItem(null), "maid food predicate safely refuses an empty stack");
        check(maid.createChild(maid) == null, "upstream non-breeding offspring contract returns null");
        maid.setDead();
    }

    private EntityMaid maid(boolean owned) {
        EntityMaid maid = new EntityMaid(this.world);
        maid.setPosition(36.5D, 80.0D, 36.5D);
        maid.setGrowingAge(0);
        if (owned) maid.setMaidOwner(this.owner);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        check(this.world.spawnEntityInWorld(maid), "spawn a native maid for the interaction");
        return maid;
    }

    private static ItemStack hold(TrackingPlayer player, net.minecraft.item.Item item, boolean creative) {
        player.capabilities.isCreativeMode = creative;
        player.setSneaking(false);
        ItemStack stack = new ItemStack(item, 3);
        player.inventory.setInventorySlotContents(0, stack);
        return stack;
    }

    private int leadDrops() {
        int result = 0;
        for (Object object : this.world.loadedEntityList) {
            if (object instanceof EntityItem) {
                EntityItem drop = (EntityItem) object;
                if (!drop.isDead && drop.getEntityItem()
                    .getItem() == Items.lead) result += drop.getEntityItem().stackSize;
            }
        }
        return result;
    }

    private TrackingPlayer player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer player = new TrackingPlayer(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(this.world));
        player.setPosition(35.5D, 80.0D, 35.5D);
        player.inventory.currentItem = 0;
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(
            this.world.spawnEntityInWorld(player),
            "register the real player in the world for native owner resolution");
        return player;
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write animal interaction result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int guiId, World world, int x, int y, int z) {
            ++this.guiOpens;
        }
    }
}
