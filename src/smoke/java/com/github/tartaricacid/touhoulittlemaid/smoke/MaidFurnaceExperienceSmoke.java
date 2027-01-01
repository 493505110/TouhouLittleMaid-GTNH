package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Actual maid furnace ticks, native recipes, output slots, and NBT in an isolated WorldServer. */
@Mod(
    modid = "tlm_furnace_experience_smoke",
    name = "Maid furnace experience smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFurnaceExperienceSmoke {

    private final Item input = new Item().setHasSubtypes(true);
    private final ResultItem result = new ResultItem();
    private int ticks;
    private int assertions;
    private int smeltEvents;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(this.input, "furnace_probe_input");
        GameRegistry.registerItem(this.result, "furnace_probe_result");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        for (int type = 0; type < 4; type++) {
            FurnaceRecipes.smelting()
                .func_151394_a(new ItemStack(this.input, 1, type), output(type), ResultItem.experience(type));
        }
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void smelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.smelting.getItem() == this.result) ++this.smeltEvents;
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            EntityPlayerMP owner = player(world);
            EntityMaid maid = maid(world, owner);
            checkRecipeRewards(maid);
            checkBlocked(maid);
            checkOutput(world, owner, maid);
            checkReload(world, owner, maid);
            System.out.println(
                "MAID_FURNACE_EXPERIENCE_PASS assertions=" + this.assertions
                    + " nativeRecipes=true maidTick=true nativeContainer=true nbt=true fractionalSamples=256");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_FURNACE_EXPERIENCE_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void checkRecipeRewards(EntityMaid maid) {
        maid.setExperience(10);
        prepare(maid, 0);
        maid.onLivingUpdate();
        check(
            maid.getBackpackFurnace()
                .getStackInSlot(0) == null,
            "maid living tick consumes the input");
        check(maid.getExperience() == 10, "zero XP recipe pays no experience");
        prepare(maid, 1);
        maid.onLivingUpdate();
        check(maid.getExperience() == 12, "integer XP pays directly to the maid before output extraction");
        check(
            maid.getBackpackFurnace()
                .getStackInSlot(2).stackSize == 3,
            "multiple recipe results are preserved");
        check(maid.getExperience() == 12, "upstream pays once per recipe, without multiplying by result count");
        for (int type = 2; type < 4; type++) {
            int roundUp = 0;
            int floor = type == 2 ? 0 : 2;
            for (int sample = 0; sample < 128; sample++) {
                int before = maid.getExperience();
                prepare(maid, type);
                maid.getBackpackFurnace()
                    .updateEntity();
                int delta = maid.getExperience() - before;
                check(delta == floor || delta == floor + 1, "fractional recipe rounds to floor or ceiling");
                roundUp += delta - floor;
            }
            check(roundUp > 0 && roundUp < 128, "fractional recipe exercises both stochastic results type=" + type);
            System.out.println("MAID_FURNACE_FRACTION type=" + type + " floor=" + floor + " roundsUp=" + roundUp);
        }
    }

    private void checkBlocked(EntityMaid maid) {
        BackpackFurnace furnace = maid.getBackpackFurnace();
        int before = maid.getExperience();
        prepare(maid, 1);
        furnace.setInventorySlotContents(2, new ItemStack(this.result, 64, 1));
        furnace.updateEntity();
        check(
            furnace.getStackInSlot(0).stackSize == 1 && furnace.getStackInSlot(2).stackSize == 64,
            "full output prevents smelting");
        check(maid.getExperience() == before, "full output pays no experience");
        prepare(maid, 1);
        furnace.setInventorySlotContents(2, new ItemStack(Items.stick));
        furnace.updateEntity();
        check(furnace.getStackInSlot(0).stackSize == 1, "incompatible output prevents smelting");
        check(maid.getExperience() == before, "blocked output pays no experience");
        prepare(maid, 1);
        furnace.furnaceBurnTime = 0;
        furnace.updateEntity();
        check(
            furnace.getStackInSlot(0).stackSize == 1 && furnace.getStackInSlot(2) == null,
            "no fuel and no remaining fire prevents smelting");
        check(maid.getExperience() == before, "unfueled furnace pays no experience");
        prepare(maid, 1);
        furnace.furnaceCookTime = 198;
        furnace.updateEntity();
        check(furnace.furnaceCookTime == 199 && maid.getExperience() == before, "unfinished cook pays no experience");
        furnace.setInventorySlotContents(0, new ItemStack(Items.stick));
        furnace.updateEntity();
        check(
            furnace.getStackInSlot(2) == null && maid.getExperience() == before,
            "input without a smelting recipe pays no experience");
    }

    private void checkOutput(WorldServer world, EntityPlayerMP owner, EntityMaid maid) {
        prepare(maid, 1);
        maid.getBackpackFurnace()
            .updateEntity();
        int before = maid.getExperience();
        int playerBefore = owner.experienceTotal;
        int orbsBefore = experience(world);
        MaidBackpackContainer menu = new MaidBackpackContainer(
            owner.inventory,
            maid,
            BackpackManager.find("furnace_backpack"));
        int outputSlot = findOutput(menu, maid.getBackpackFurnace());
        Slot slot = menu.getSlot(outputSlot);
        int callbacks = this.result.created;
        int events = this.smeltEvents;
        check(menu.canInteractWith(owner), "native maid container accepts the owner");
        check(!slot.isItemValid(new ItemStack(Items.stick)), "result slot remains output-only");
        menu.slotClick(outputSlot, 0, 0, owner);
        check(
            owner.inventory.getItemStack() != null && owner.inventory.getItemStack().stackSize == 3,
            "normal native click takes the complete result");
        check(
            maid.getBackpackFurnace()
                .getStackInSlot(2) == null,
            "normal click clears output");
        check(
            experience(world) == orbsBefore && owner.experienceTotal == playerBefore,
            "normal result extraction creates no player XP");
        check(maid.getExperience() == before, "normal extraction does not repay the maid");
        check(
            this.result.created > callbacks && this.smeltEvents > events,
            "normal extraction preserves item and Forge callbacks");
        owner.inventory.setItemStack(null);
        prepare(maid, 1);
        maid.getBackpackFurnace()
            .updateEntity();
        before = maid.getExperience();
        callbacks = this.result.created;
        events = this.smeltEvents;
        check(menu.transferStackInSlot(owner, outputSlot) != null, "native shift-click takes result");
        check(
            maid.getBackpackFurnace()
                .getStackInSlot(2) == null,
            "shift-click clears output");
        check(
            experience(world) == orbsBefore && owner.experienceTotal == playerBefore,
            "shift result extraction creates no player XP");
        check(maid.getExperience() == before, "shift extraction does not repay the maid");
        check(
            this.result.created > callbacks && this.smeltEvents > events,
            "shift extraction preserves item and Forge callbacks");
        menu.onContainerClosed(owner);
    }

    private void checkReload(WorldServer world, EntityPlayerMP owner, EntityMaid maid) {
        prepare(maid, 1);
        maid.getBackpackFurnace().furnaceCookTime = 199;
        NBTTagCompound saved = new NBTTagCompound();
        maid.writeToNBT(saved);
        EntityMaid restored = maid(world, owner);
        restored.readFromNBT(saved);
        int before = restored.getExperience();
        check(restored.getBackpackFurnace().furnaceCookTime == 199, "NBT preserves unfinished cook progress");
        restored.onLivingUpdate();
        check(restored.getExperience() == before + 2, "reloaded pending recipe pays exactly once");
        check(
            restored.getBackpackFurnace()
                .getStackInSlot(2).stackSize == 3,
            "reloaded pending recipe produces its output");
        saved = new NBTTagCompound();
        restored.writeToNBT(saved);
        EntityMaid finished = maid(world, owner);
        finished.readFromNBT(saved);
        finished.onLivingUpdate();
        check(finished.getExperience() == before + 2, "reloading finished output does not pay again");
        check(
            finished.getBackpackFurnace()
                .getStackInSlot(2).stackSize == 3,
            "finished output survives NBT");
    }

    private void prepare(EntityMaid maid, int type) {
        BackpackFurnace furnace = maid.getBackpackFurnace();
        furnace.setInventorySlotContents(0, new ItemStack(this.input, 1, type));
        furnace.setInventorySlotContents(1, null);
        furnace.setInventorySlotContents(2, null);
        furnace.furnaceBurnTime = 2;
        furnace.currentItemBurnTime = 1600;
        furnace.furnaceCookTime = 199;
    }

    private ItemStack output(int type) {
        return new ItemStack(this.result, type == 1 ? 3 : 1, type);
    }

    private int findOutput(MaidBackpackContainer menu, BackpackFurnace furnace) {
        for (int index = 0; index < menu.inventorySlots.size(); index++) {
            Slot slot = menu.inventorySlots.get(index);
            if (slot.inventory == furnace && slot.getSlotIndex() == 2) return index;
        }
        throw new AssertionError("native maid result slot not found");
    }

    private EntityMaid maid(WorldServer world, EntityPlayerMP owner) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(36.5D, 80.0D, 36.5D);
        maid.setMaidOwner(owner);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        maid.setMaidBackpackId("furnace_backpack");
        return maid;
    }

    private EntityPlayerMP player(WorldServer world) {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "FurnaceOwner"),
            new ItemInWorldManager(world));
        player.setPosition(36.5D, 80.0D, 36.5D);
        NetworkManager network = new NetworkManager(false);
        new EmbeddedChannel(network);
        player.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(server, network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(world.spawnEntityInWorld(player), "register owner in the native world");
        return player;
    }

    private static int experience(WorldServer world) {
        int total = 0;
        for (Object entry : world.loadedEntityList) {
            if (entry instanceof EntityXPOrb && !((EntityXPOrb) entry).isDead)
                total += ((EntityXPOrb) entry).getXpValue();
        }
        return total;
    }

    private void check(boolean condition, String message) {
        ++this.assertions;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException(failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class ResultItem extends Item {

        private int created;

        private ResultItem() {
            setHasSubtypes(true);
        }

        private static float experience(int type) {
            return new float[] { 0.0F, 2.0F, 0.5F, 2.5F }[type];
        }

        @Override
        public float getSmeltingExperience(ItemStack stack) {
            return experience(stack.getItemDamage());
        }

        @Override
        public void onCreated(ItemStack stack, World world, EntityPlayer player) {
            ++this.created;
        }
    }
}
