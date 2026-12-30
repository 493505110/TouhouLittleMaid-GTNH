// MIT. Exercise production parsing, native entity state and the bundled sleeping-eye expression.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import com.github.tartaricacid.touhoulittlemaid.client.event.MaidAreaRenderEvent;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumMendingCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.value.IValue;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExpressionEvaluator;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.binding.ValueConversions;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_molang_common_query_smoke",
    name = "Maid MoLang common-query smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidMolangCommonQuerySmoke {

    private final Map<String, IValue> expressions = new LinkedHashMap<>();
    private int ticks;
    private int clientChecks;
    private int serverChecks;
    private boolean done;
    private volatile boolean serverReady;
    private volatile boolean serverDone;
    private volatile Throwable serverFailure;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (!this.serverReady || this.serverDone || event.phase != TickEvent.Phase.END) return;
        try {
            verifyEntity(
                new EntityMaid(
                    MinecraftServer.getServer()
                        .worldServerForDimension(0)),
                false);
        } catch (Throwable failure) {
            this.serverFailure = failure;
        } finally {
            this.serverDone = true;
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            this.ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "MolangCommonQuery-" + System.currentTimeMillis(),
                "MoLang common queries",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks >= 12000) throw new AssertionError("native bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            this.serverReady = true;
            if (!this.serverDone) return;
            if (this.serverFailure != null) throw new AssertionError("server query checks", this.serverFailure);
            verifyEntity(new EntityMaid(mc.theWorld), true);
            verifyPlayer(mc.thePlayer);
            verifyWorld(mc);
            verifyOverlay(mc);
            verifyDefaults();
            System.out.println(
                "MAID_MOLANG_COMMON_QUERY_PASS serverChecks=" + this.serverChecks
                    + " clientChecks="
                    + this.clientChecks
                    + " expressions="
                    + this.expressions.size()
                    + " parser=production contexts=maid/player/cow compound=true sleepEyes=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_MOLANG_COMMON_QUERY_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verifyEntity(EntityMaid maid, boolean client) throws Exception {
        maid.setAir(143);
        maid.hurtTime = 7;
        maid.setArrowCountInEntity(3);
        maid.onGround = true;
        maid.setSneaking(true);
        maid.getEntityAttribute(SharedMonsterAttributes.movementSpeed)
            .setBaseValue(0.43);
        maid.getEntityAttribute(SharedMonsterAttributes.knockbackResistance)
            .setBaseValue(0.25);
        number(maid, "ysm.air_supply", 143, client);
        number(maid, "ysm.hurt_time", 7, client);
        number(maid, "ysm.arrow_count", 3, client);
        number(maid, "ysm.is_sneak", 1, client);
        number(maid, "ysm.movement_speed", 0.43, client);
        number(maid, "ysm.knockback_resistance", 0.25, client);
        number(
            maid,
            "ysm.attack_damage",
            maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
                .getAttributeValue(),
            client);
        number(maid, "100 + ysm.air_supply + 2 * ysm.hurt_time + 3 * ysm.arrow_count", 266, client);
        number(maid, "query.equipment_count", 0, client);
        number(maid, "query.max_durability('mainhand')", 0, client);
        number(maid, "query.remaining_durability('offhand')", 0, client);
        number(maid, "ysm.equipped_enchantment_level('head', 'protection')", 0, client);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.iron_helmet, 0));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.diamond_sword, 0));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.bow, 0));
        number(maid, "query.equipment_count", 0, client);
        number(maid, "ysm.has_helmet", 0, client);
        number(maid, "ysm.has_mainhand", 0, client);
        number(maid, "ysm.has_offhand", 0, client);
        number(maid, "query.max_durability('mainhand')", 0, client);
        number(maid, "query.remaining_durability('offhand')", 0, client);

        ItemStack sword = new ItemStack(Items.diamond_sword);
        sword.setItemDamage(47);
        sword.addEnchantment(Enchantment.sharpness, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        ItemStack bow = new ItemStack(Items.bow);
        bow.setItemDamage(15);
        bow.addEnchantment(Enchantment.power, 2);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, bow);
        ItemStack helmet = new ItemStack(Items.iron_helmet);
        helmet.addEnchantment(Enchantment.protection, 2);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, helmet);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.FEET, new ItemStack(Items.iron_boots));
        number(maid, "query.equipment_count", 2, client);
        number(maid, "ysm.has_mainhand", 1, client);
        number(maid, "ysm.has_offhand", 1, client);
        number(maid, "ysm.armor_value", maid.getTotalArmorValue(), client);
        number(maid, "query.max_durability('mainhand')", sword.getMaxDamage(), client);
        number(maid, "query.remaining_durability('mainhand')", sword.getMaxDamage() - 47, client);
        number(maid, "q.remaining_durability('offhand')", bow.getMaxDamage() - 15, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'minecraft:sharpness')", 3, client);
        number(maid, "ysm.equipped_enchantment_level('offhand', 'power')", 2, client);
        number(maid, "ysm.equipped_enchantment_level('head', 'protection')", 2, client);
        number(maid, "ysm.equipped_enchantment_level('head', 'unknown:effect')", 0, client);
        number(maid, "query.max_durability('bad_slot')", 0, client);
        require(
            evaluate(maid, "ysm.equipped_enchantment_level('bad_slot', 'protection')", 0) == null,
            client,
            "invalid enchantment slot retains null");
        ItemStack gohei = new ItemStack(Items.stick);
        gohei.addEnchantment(ModEnchantments.SPEEDY, 2);
        gohei.addEnchantment(ModEnchantments.MULTISHOT, 1);
        gohei.addEnchantment(ModEnchantments.QUICK_CHARGE, 3);
        Enchantment mending = EtFuturumMendingCompat.getMendingEnchantment();
        if (mending != null) gohei.addEnchantment(mending, 1);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, gohei);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'touhou_little_maid:speedy')", 2, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'minecraft:multishot')", 1, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'touhou_little_maid:multishot')", 1, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'minecraft:quick_charge')", 3, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'touhou_little_maid:quick_charge')", 3, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'multishot')", 1, client);
        number(maid, "ysm.equipped_enchantment_level('mainhand', 'quick_charge')", 3, client);
        number(
            maid,
            "100 + ysm.equipped_enchantment_level('mainhand', 'minecraft:multishot')"
                + " + ysm.equipped_enchantment_level('mainhand', 'minecraft:quick_charge')",
            104,
            client);
        number(
            maid,
            "ysm.equipped_enchantment_level('mainhand', 'minecraft:mending')",
            mending == null ? 0 : 1,
            client);
        number(
            maid,
            "100 + ysm.equipped_enchantment_level('mainhand', 'minecraft:mending')",
            mending == null ? 100 : 101,
            client);
        System.out.println(
            "MAID_MOLANG_MENDING_BRANCH client=" + client
                + " available="
                + (mending != null)
                + " etfuturumLoaded="
                + Loader.isModLoaded("etfuturum"));

        number(maid, "ysm.effect_level('minecraft:speed')", 0, client);
        maid.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 200, 2));
        number(maid, "ysm.effect_level('minecraft:speed')", 3, client);
        number(maid, "ysm.effect_level('speed')", 3, client);
        number(maid, "ysm.effect_level('unknown:effect')", 0, client);
        require(evaluate(maid, "ysm.effect_level('INVALID ID')", 0) == null, client, "invalid effect ID retains null");
        require(
            evaluate(maid, "ysm.equipped_enchantment_level('offhand', 'INVALID ID')", 0) == null,
            client,
            "invalid enchantment ID retains null");
        require(evaluate(maid, "ysm.effect_level('')", 0) == null, client, "empty effect ID retains null");
        require(
            evaluate(maid, "ysm.equipped_enchantment_level('offhand', '')", 0) == null,
            client,
            "empty enchantment ID retains null");
        number(
            maid,
            "100 + ysm.effect_level('INVALID ID') + ysm.equipped_enchantment_level('offhand', '')",
            100,
            client);
        number(
            maid,
            "100 + ysm.effect_level('unknown:effect') + ysm.equipped_enchantment_level('offhand', 'unknown:enchantment')",
            100,
            client);
        number(
            maid,
            "100 + query.equipment_count + ysm.effect_level('speed') + ysm.equipped_enchantment_level('offhand', 'power')",
            107,
            client);
        maid.removePotionEffect(Potion.moveSpeed.id);
        number(maid, "ysm.effect_level('minecraft:speed')", 0, client);

        number(maid, "query.is_playing_dead", 0, client);
        maid.setHealth(0);
        number(maid, "query.is_playing_dead", 1, client);
        maid.setHealth(maid.getMaxHealth());
        number(maid, "query.is_playing_dead", 0, client);
        maid.isDead = true;
        number(maid, "query.is_playing_dead", 0, client);
        maid.isDead = false;
        number(maid, "ysm.is_passenger", 0, client);
        EntitySit seat = new EntitySit(maid.worldObj);
        seat.setJoyType(EntitySit.MAID_BED);
        maid.mountEntity(seat);
        number(maid, "ysm.is_passenger", 1, client);
        number(maid, "ysm.is_sleep", 1, client);
        for (int tick : new int[] { 0, 30, 85, 87, 90 }) {
            number(maid, "ysm.is_close_eyes", 1, client, tick);
            number(maid, "ysm.is_close_eyes ? 0 : 1", 0, client, tick);
        }
        number(maid, "query.is_jumping", 0, client);
        maid.mountEntity(null);
        number(maid, "ysm.is_passenger", 0, client);
        number(maid, "ysm.is_sleep", 0, client);
        long phase = Math.abs(
            maid.getUniqueID()
                .getLeastSignificantBits())
            % 10;
        number(maid, "ysm.is_close_eyes", 0, client, 0);
        number(maid, "ysm.is_close_eyes", 1, client, 86 - phase);
        number(maid, "ysm.is_close_eyes", 0, client, 90 - phase);
        number(
            maid,
            "100 + ysm.is_sleep + query.equipment_count + ysm.armor_value",
            102 + maid.getTotalArmorValue(),
            client);

        EntityCow cow = new EntityCow(maid.worldObj);
        number(cow, "query.equipment_count", 0, client);
        number(cow, "ysm.effect_level('speed')", 0, client);
        number(cow, "ysm.is_sleep", 0, client);
        number(cow, "query.max_durability('head')", 0, client);
        // The same already-parsed expression must switch back to the maid rather than retaining cow state.
        number(maid, "query.equipment_count", 2, client);
    }

    private void verifyPlayer(EntityPlayer player) throws Exception {
        ItemStack previous = player.inventory.armorInventory[3];
        player.inventory.armorInventory[3] = new ItemStack(Items.diamond_helmet);
        number(player, "query.max_durability('head')", player.inventory.armorInventory[3].getMaxDamage(), true);
        number(player, "ysm.has_helmet", 1, true);
        require(
            player.sleepInBedAt(
                MathHelper.floor_double(player.posX),
                MathHelper.floor_double(player.posY),
                MathHelper.floor_double(player.posZ)) == EntityPlayer.EnumStatus.OK,
            true,
            "native player enters sleep");
        number(player, "ysm.is_sleep", 1, true);
        number(player, "ysm.is_close_eyes", 1, true, 0);
        number(player, "ysm.is_close_eyes ? 0 : 1", 0, true, 0);
        player.wakeUpPlayer(true, false, false);
        number(player, "ysm.is_sleep", 0, true);
        number(player, "ysm.is_close_eyes", 0, true, 0);
        player.inventory.armorInventory[3] = previous;
    }

    private void verifyOverlay(Minecraft mc) {
        var inventory = mc.thePlayer.inventory;
        int main = inventory.currentItem;
        int off = BackhandCompat.isLoaded() ? BackhandCompat.getOffhandSlot(mc.thePlayer) : -1;
        require(!Boolean.getBoolean("tlm.overlay.requireOffhand") || off >= 0, true, "requested Backhand slot");
        ItemStack previous = inventory.getStackInSlot(main);
        ItemStack secondary = off < 0 ? null : inventory.getStackInSlot(off);
        int dimension = mc.theWorld.provider.dimensionId;
        int query = GL15.glGenQueries();
        try {
            if (off >= 0) inventory.setInventorySlotContents(off, null);
            var compass = new ItemStack(ModItems.KAPPA_COMPASS);
            inventory.setInventorySlotContents(main, compass);
            ItemKappaCompass.addDimension(dimension, compass);
            int x = 0;
            for (String key : List.of(ItemKappaCompass.WORK, ItemKappaCompass.IDLE, ItemKappaCompass.REST)) {
                ItemKappaCompass.addPoint(key, ++x, 70, 0, compass);
            }
            int count = primitives(mc, query);
            require(count >= 48, true, "three rings");
            ItemKappaCompass.addDimension(dimension + 1, compass);
            require(primitives(mc, query) == 0, true, "other dimension");
            inventory.setInventorySlotContents(main, null);
            if (off >= 0) {
                ItemKappaCompass.addDimension(dimension, compass);
                inventory.setInventorySlotContents(off, compass);
                require(primitives(mc, query) == count, true, "offhand rings");
                ItemKappaCompass.addDimension(dimension + 1, compass);
                require(primitives(mc, query) == 0, true, "offhand other dimension");
                compass.setTagCompound(null);
                require(primitives(mc, query) == 0, true, "offhand cleared points");
                inventory.setInventorySlotContents(off, null);
                require(primitives(mc, query) == 0, true, "empty hands");
            }
            var io = new ItemStack(ModItems.WIRELESS_IO);
            inventory.setInventorySlotContents(main, io);
            ItemWirelessIO.setBindingPos(io, 1, 70, 0);
            io.getTagCompound()
                .setInteger("BindingDimension", dimension);
            require(primitives(mc, query) > 0, true, "binding outline");
            io.getTagCompound()
                .setInteger("BindingDimension", dimension + 1);
            require(primitives(mc, query) == 0, true, "hidden binding");
            io.setTagCompound(null);
            require(primitives(mc, query) == 0, true, "cleared binding");
            System.out.println("MAID_OVERLAY_PASS primitives=" + count + " offhand=" + (off >= 0));
        } finally {
            inventory.setInventorySlotContents(main, previous);
            if (off >= 0) inventory.setInventorySlotContents(off, secondary);
            GL15.glDeleteQueries(query);
        }
    }

    private int primitives(Minecraft mc, int query) {
        GL15.glBeginQuery(GL30.GL_PRIMITIVES_GENERATED, query);
        try {
            new MaidAreaRenderEvent().render(new RenderWorldLastEvent(mc.renderGlobal, 0));
        } finally {
            GL15.glEndQuery(GL30.GL_PRIMITIVES_GENERATED);
        }
        return GL15.glGetQueryObjecti(query, GL15.GL_QUERY_RESULT);
    }

    private void verifyWorld(Minecraft mc) throws Exception {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        World world = mc.theWorld;
        // The isolated client may not have received these two test chunks from the integrated server yet.
        mc.theWorld.doPreChunk(-2, -2, true);
        mc.theWorld.doPreChunk(1, 1, true);
        require(
            world.getChunkProvider()
                .chunkExists(-2, -2),
            true,
            "negative-coordinate fixture chunk loaded");
        require(
            world.getChunkProvider()
                .chunkExists(1, 1),
            true,
            "positive-coordinate fixture chunk loaded");
        Field fps = ReflectionHelper.findField(Minecraft.class, "debugFPS", "field_71470_ab");
        int nativeFps = fps.getInt(null);
        number(maid, "ysm.fps", nativeFps, true);
        number(maid, "100 + ysm.fps", 100 + nativeFps, true);
        try {
            fps.setInt(null, 73);
            number(maid, "ysm.fps", 73, true);
            number(maid, "100 + ysm.fps", 173, true);
        } finally {
            fps.setInt(null, nativeFps);
        }
        long originalTime = world.getWorldTime();
        float rain = world.getRainStrength(1);
        float thunder = world.getWeightedThunderStrength(1);
        world.setRainStrength(0);
        world.setThunderStrength(0);
        number(maid, "ysm.weather", 0, true);
        world.setRainStrength(1);
        number(maid, "ysm.weather", 1, true);
        world.setThunderStrength(1);
        number(maid, "ysm.weather", 2, true);
        number(maid, "100 + ysm.weather + query.actor_count", 102 + world.loadedEntityList.size(), true);
        world.setRainStrength(rain);
        world.setThunderStrength(thunder);
        world.setWorldTime(0);
        number(maid, "query.time_of_day", 0.25, true);
        world.setWorldTime(6000L);
        number(maid, "q.time_of_day", 0.5, true);
        world.setWorldTime(18000L);
        number(maid, "query.time_of_day", 0, true);
        world.setWorldTime(24000L * 3);
        number(maid, "query.moon_phase", world.getMoonPhase(), true);
        world.setWorldTime(24000L * 6);
        number(maid, "query.moon_phase", world.getMoonPhase(), true);
        world.setWorldTime(originalTime);

        maid.setPosition(-20.5, 20, -20.5);
        require(world.setBlock(-21, 20, -21, Blocks.log), true, "tag query uses floored position");
        number(maid, "query.relative_block_has_any_tag(0,0,0,'unknown','logWood')", 1, true);
        number(maid, "q.relative_block_has_all_tags(0,0,0,'unknown','logWood')", 0, true);
        number(maid, "q.relative_block_has_any_tag(9,0,0,'logWood')", 0, true);
        number(maid, "query.biome_has_any_tag('unknown')", 0, true);
        number(maid, "query.biome_has_all_tags('unknown')", 0, true);
        ItemStack saved = maid.getHeldItem();
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Blocks.log));
        number(maid, "query.equipped_item_all_tags('mainhand','minecraft:logs','logWood')", 1, true);
        number(maid, "query.equipped_item_any_tag('mainhand','unknown','logWood')", 1, true);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, saved);
        require(world.setBlock(-20, 20, -20, Blocks.stone), true, "place relative block stone");
        string(maid, "ysm.relative_block_name(0, 0, 0)", "minecraft:stone");
        require(world.setBlock(-20, 20, -20, Blocks.dirt), true, "replace relative block with dirt");
        string(maid, "ysm.relative_block_name(0, 0, 0)", "minecraft:dirt");
        number(maid, "ysm.relative_block_name(9, 0, 0)", 0, true);
        string(
            maid,
            "ysm.mod_version('touhou_little_maid')",
            Loader.instance()
                .getIndexedModList()
                .get("touhou_little_maid")
                .getVersion());
        require(
            evaluate(maid, "ysm.mod_version('missing_query_smoke_mod')", 0) == null,
            true,
            "unknown mod version retains null");
        string(maid, "ysm.dimension_name", "minecraft:overworld");
        maid.dimension = -1;
        string(maid, "ysm.dimension_name", "minecraft:overworld");
        maid.dimension = 29;
        string(maid, "ysm.dimension_name", "minecraft:overworld");
        maid.dimension = 0;
        for (int[] pair : new int[][] { { 0, 3 }, { 90, 4 }, { 180, 2 }, { 270, 5 } }) {
            maid.rotationYaw = pair[0];
            number(maid, "query.cardinal_facing_2d", pair[1], true);
        }
        maid.prevRotationPitch = 10;
        maid.rotationPitch = 30;
        maid.prevRotationYaw = 20;
        maid.rotationYaw = 60;
        number(maid, "query.eye_target_x_rotation", 20, true);
        number(maid, "query.eye_target_y_rotation", 40, true);
        EntityLivingBase view = mc.renderViewEntity;
        float ox = ActiveRenderInfo.objectX, oy = ActiveRenderInfo.objectY, oz = ActiveRenderInfo.objectZ;
        try {
            for (float offset : new float[] { 0, -4, 2.5F }) {
                ActiveRenderInfo.objectX = offset;
                ActiveRenderInfo.objectY = -offset / 2;
                ActiveRenderInfo.objectZ = offset / 4;
                double x = (view.lastTickPosX + view.posX) / 2 + offset;
                double y = (view.lastTickPosY + view.posY) / 2 - offset / 2;
                double z = (view.lastTickPosZ + view.posZ) / 2 + offset / 4;
                number(maid, "query.distance_from_camera", maid.getDistance(x, y, z), true);
            }
        } finally {
            ActiveRenderInfo.objectX = ox;
            ActiveRenderInfo.objectY = oy;
            ActiveRenderInfo.objectZ = oz;
        }
        number(maid, "query.is_first_person", mc.gameSettings.thirdPersonView == 0 ? 1 : 0, true);
        number(maid, "query.is_spectator", 0, true);
        number(
            maid,
            "100 + query.is_spectator + ysm.has_left_shoulder_parrot + ysm.has_right_shoulder_parrot",
            100,
            true);
        number(maid, "ysm.on_ladder", 0, true);
        maid.setPosition(20.5, 20, 20.5);
        for (int[] support : new int[][] { { 20, 21 }, { 20, 19 }, { 21, 20 }, { 19, 20 } }) {
            require(world.setBlock(support[0], 20, support[1], Blocks.stone, 0, 2), true, "place ladder support");
        }
        require(world.setBlock(20, 20, 20, Blocks.ladder, 2, 2), true, "place ladder");
        require(maid.isOnLadder(), true, "native ladder hook sees placed ladder");
        number(maid, "ysm.on_ladder", 1, true);
        for (int[] pair : new int[][] { { 2, 2 }, { 3, 0 }, { 4, 1 }, { 5, 3 } }) {
            world.setBlockMetadataWithNotify(20, 20, 20, pair[0], 2);
            require(
                world.getBlock(20, 20, 20) == Blocks.ladder && world.getBlockMetadata(20, 20, 20) == pair[0],
                true,
                "native ladder fixture retains facing " + pair[0]);
            number(maid, "ysm.ladder_facing", pair[1], true);
        }
        world.setBlockToAir(20, 20, 20);
        number(maid, "ysm.on_ladder", 0, true);
        number(maid, "ysm.ladder_facing", 0, true);
        number(maid, "ysm.eye_in_water", 0, true);
        require(world.setBlock(20, 21, 20, Blocks.water), true, "place eye-level water");
        number(maid, "ysm.eye_in_water", 1, true);
        world.setBlockToAir(20, 21, 20);
        number(maid, "ysm.eye_in_water", 0, true);
        maid.setPosition(20.5, 40, 20.5);
        number(maid, "ysm.is_open_air", 1, true);
        require(world.setBlock(20, 45, 20, Blocks.stone), true, "place sky obstruction");
        number(maid, "ysm.is_open_air", 0, true);
        world.setBlockToAir(20, 45, 20);
    }

    private void verifyDefaults() throws Exception {
        AnimationContext<Object> empty = new AnimationContext<>(null, null, null, null) {

            @Override
            public net.minecraft.client.multiplayer.WorldClient level() {
                return null;
            }
        };
        var evaluator = ExpressionEvaluator.evaluator(empty);
        String expression = "100 + ysm.weather + query.actor_count + query.moon_phase + ysm.is_sleep"
            + " + query.equipment_count + ysm.is_close_eyes + query.is_playing_dead"
            + " + ysm.effect_level('speed') + query.max_durability('head')";
        var parser = GeckoLibCache.getInstance().parser;
        parser.parseExpressionUnsafe(expression);
        double actual = ValueConversions.asDouble(
            parser.parseExpression(expression)
                .evalUnsafe(evaluator));
        require(actual == 100, true, "empty context retains composite constant actual=" + actual);
        require(
            "".equals(
                parser.parseExpressionUnsafe("ysm.dimension_name")
                    .evalUnsafe(evaluator)),
            true,
            "no client world yields empty dimension name");
    }

    private Object evaluate(EntityLivingBase entity, String expression, double tick) throws Exception {
        IValue parsed = this.expressions.get(expression);
        if (parsed == null) {
            // Check the strict parser and the actual model-loading fallback parser.
            GeckoLibCache.getInstance().parser.parseExpressionUnsafe(expression);
            parsed = GeckoLibCache.getInstance().parser.parseExpression(expression);
            this.expressions.put(expression, parsed);
        }
        AnimationEvent<?> event = new AnimationEvent<>(null, 0, 0, 0.5F, false, List.of());
        event.animationTick = tick;
        AnimationContext<EntityLivingBase> context = new AnimationContext<>(entity, null, event, new EntityModelData());
        return parsed.evalUnsafe(ExpressionEvaluator.evaluator(context));
    }

    private void number(EntityLivingBase entity, String expression, double expected, boolean client) throws Exception {
        number(entity, expression, expected, client, 0);
    }

    private void number(EntityLivingBase entity, String expression, double expected, boolean client, double tick)
        throws Exception {
        double actual = ValueConversions.asDouble(evaluate(entity, expression, tick));
        double tolerance = Math.max(1.0E-6, 4 * Math.ulp((float) expected));
        require(
            Math.abs(actual - expected) <= tolerance,
            client,
            expression + " actual=" + actual + " expected=" + expected);
    }

    private void string(EntityLivingBase entity, String expression, String expected) throws Exception {
        Object actual = evaluate(entity, expression, 0);
        require(expected.equals(actual), true, expression + " actual=" + actual + " expected=" + expected);
    }

    private void require(boolean condition, boolean client, String detail) {
        if (!condition) throw new AssertionError(detail);
        if (client) this.clientChecks++;
        else this.serverChecks++;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            mc.shutdown();
        }
    }
}
