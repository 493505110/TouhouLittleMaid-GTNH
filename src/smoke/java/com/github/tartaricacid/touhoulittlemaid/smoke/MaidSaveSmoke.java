package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** MIT. Real Anvil saves survive two independent server processes, including legacy data. */
@Mod(
    modid = "tlm_save_smoke",
    name = "Maid save migration smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSaveSmoke {

    private static final UUID OWNER = UUID.fromString("12345678-1234-5678-1234-123456789abc");
    private WorldServer world;
    private ForgeChunkManager.Ticket ticket;
    private int tick;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(LegacyMaid.class, "legacy_save_fixture", 0, this, 64, 1, false);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket old : tickets) ForgeChunkManager.releaseTicket(old);
            });
    }

    private EntityMaid create(String name, int x) {
        EntityMaid maid = name.equals("save-legacy") ? new LegacyMaid(world) : new EntityMaid(world);
        maid.setPosition(x + 0.5, 80, 32.5);
        maid.setTamed(true);
        maid.func_152115_b(OWNER.toString());
        maid.setCustomNameTag(name);
        maid.setSitting(true);
        maid.setSchedule(MaidSchedule.NIGHT);
        maid.setSkinId("touhou_little_maid:hakurei_reimu");
        maid.setSoundPackId("minecraft");
        maid.setSchedulePoint("work", 32, 80, 32);
        maid.setFavorability(100);
        maid.setExperience(1234);
        maid.setPickupEnabled(false);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        ItemStack offhand = new ItemStack(Items.stick, 7);
        offhand.setStackDisplayName("saved-offhand");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, offhand);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.iron_helmet));
        maid.getMaidInventory()
            .setInventorySlotContents(6, new ItemStack(Items.diamond, 3));
        require(maid.setTask(TaskAttack.ID), "saved task");
        return maid;
    }

    private void write() throws Exception {
        require(!Files.exists(Paths.get("save-ids.txt")), "use a fresh directory for write phase");
        List<String> ids = new ArrayList<>();
        EntityMaid current = create("save-current", 32);
        require(world.spawnEntityInWorld(current), "spawn current");
        ids.add(
            current.getUniqueID()
                .toString());
        EntityMaid legacy = create("save-legacy", 35);
        NBTTagCompound legacyDisk = new NBTTagCompound();
        legacy.writeToNBT(legacyDisk);
        require(
            !legacyDisk.hasKey("MaidInventory") && legacyDisk.getTagList("Equipment", 10)
                .tagCount() == 5,
            "fixture writes legacy equipment directly to disk");
        require(world.spawnEntityInWorld(legacy), "spawn legacy migrated maid");
        ids.add(
            legacy.getUniqueID()
                .toString());
        Files.write(Paths.get("save-ids.txt"), ids, StandardCharsets.UTF_8);
        System.out.println("MAID_SAVE_WRITE_PREPARED ids=" + ids);
    }

    private void read() throws Exception {
        List<String> ids = Files.readAllLines(Paths.get("save-ids.txt"), StandardCharsets.UTF_8);
        require(ids.size() == 2, "two saved UUIDs");
        for (int index = 0; index < ids.size(); index++) {
            EntityMaid maid = null;
            int matches = 0;
            for (Object object : world.loadedEntityList) {
                Entity entity = (Entity) object;
                if (entity.getUniqueID()
                    .toString()
                    .equals(ids.get(index))) {
                    require(entity instanceof EntityMaid, "saved entity type");
                    maid = (EntityMaid) entity;
                    matches++;
                }
            }
            require(matches == 1, "exactly one saved maid, matches=" + matches + " id=" + ids.get(index));
            require(
                maid.isTamed() && OWNER.toString()
                    .equals(maid.func_152113_b()),
                "offline owner preserved");
            require(maid.getClass() == EntityMaid.class, "disk reload uses production entity class");
            require(maid.isSitting(), "sitting preserved");
            require(maid.getExperience() == 1234 && maid.getFavorability() == 100, "experience and favorability");
            require(
                maid.getSkinId()
                    .equals("touhou_little_maid:hakurei_reimu"),
                "skin preserved");
            require(
                maid.getSoundPackId()
                    .equals("minecraft"),
                "sound ID preserved");
            require(Math.abs(maid.posX - (index == 0 ? 32.5 : 35.5)) < 0.01, "position preserved");
            require(maid.ticksExisted > 0 && maid.isEntityAlive(), "restored entity actually ticks");
            require(
                maid.getHeldItem()
                    .getItem() == Items.iron_sword,
                "mainhand migrated");
            require(
                maid.getEquipmentInSlot(4)
                    .getItem() == Items.iron_helmet,
                "head migrated");
            require(
                Math.abs(
                    maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                        .getAttributeValue() - 9)
                    < 0.001,
                "favorability level 1 base 3 plus iron sword 6 after restart actual="
                    + maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                        .getAttributeValue());
            if (index == 0) {
                require(
                    maid.getTaskId()
                        .equals(TaskAttack.ID),
                    "current task");
                require(maid.getSchedule() == MaidSchedule.NIGHT, "current schedule");
                ItemStack offhand = maid.getItemInHand(MaidInventory.OFF_HAND);
                require(
                    offhand.stackSize == 7 && offhand.getDisplayName()
                        .equals("saved-offhand"),
                    "offhand NBT");
                require(
                    maid.getMaidInventory()
                        .getStackInSlot(6).stackSize == 3,
                    "storage items");
            } else {
                require(
                    maid.getTaskId()
                        .equals(TaskIdle.ID),
                    "legacy fallback persists");
                require(maid.getSchedule() == MaidSchedule.DAY, "invalid legacy schedule falls back to day");
            }
            NBTTagCompound canonical = new NBTTagCompound();
            maid.writeToNBT(canonical);
            require(!canonical.hasKey("Equipment"), "legacy Equipment not duplicated on next save");
            require(
                canonical.getTagList("MaidInventory", 10)
                    .tagCount() == (index == 0 ? 4 : 2),
                "inventory count");
            System.out.println("MAID_SAVE_RELOAD_PASS " + maid.getCustomNameTag() + " UUID=" + maid.getUniqueID());
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            ++tick;
            if (tick == 20) {
                world = MinecraftServer.getServer()
                    .worldServerForDimension(0);
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                require(ticket != null, "chunk ticket");
                for (int x = 1; x <= 3; x++) {
                    for (int z = 1; z <= 3; z++) {
                        ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
                        world.theChunkProviderServer.loadChunk(x, z);
                    }
                }
                if ("write".equals(System.getProperty("tlm.save.phase"))) {
                    for (int x = 16; x <= 48; x++) {
                        for (int z = 16; z <= 48; z++) world.setBlock(x, 79, z, Blocks.stone);
                    }
                    write();
                }
            }
            if (tick == 80) {
                String phase = System.getProperty("tlm.save.phase");
                if ("read".equals(phase)) read();
                else require("write".equals(phase), "explicit write/read phase");
                world.saveAllChunks(true, null);
                Files.write(Paths.get("result-" + phase + ".txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                System.out.println("MAID_SAVE_COMPLETE_PASS phase=" + phase);
                stop();
            }
        } catch (Throwable failure) {
            System.out.println("MAID_SAVE_FAIL tick=" + tick);
            failure.printStackTrace();
            stop();
        }
    }

    private void stop() {
        done = true;
        if (ticket != null) ForgeChunkManager.releaseTicket(ticket);
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    /** Write legacy fields directly into Anvil; the next process loads the real production entity. */
    public static final class LegacyMaid extends EntityMaid {

        public LegacyMaid(World world) {
            super(world);
        }

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {
            super.writeEntityToNBT(tag);
            tag.setString("id", EntityList.getEntityString(new EntityMaid(worldObj)));
            tag.removeTag("MaidInventory");
            NBTTagList equipment = new NBTTagList();
            ItemStack[] old = { new ItemStack(Items.iron_sword), null, null, null, new ItemStack(Items.iron_helmet) };
            for (ItemStack stack : old) {
                NBTTagCompound item = new NBTTagCompound();
                if (stack != null) stack.writeToNBT(item);
                equipment.appendTag(item);
            }
            tag.setTag("Equipment", equipment);
            tag.setString("MaidTask", "touhou_little_maid:crossbow_attack");
            tag.setString("MaidScheduleMode", "obsolete_schedule");
            tag.removeTag("MaidFavorabilityAttributes");
        }
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
