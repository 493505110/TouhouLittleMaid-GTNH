package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.UUID;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.entity.ai.attributes.ServersideAttributeMap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Compare the production cooldown with native attribute arithmetic through a real extension item. */
@Mod(
    modid = "tlm_attack_speed_smoke",
    name = "Maid attack speed smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidAttackSpeedSmoke {

    private final SpeedProbeItem probe = new SpeedProbeItem();
    private int ticks;
    private int cases;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(this.probe, "speed_probe");
    }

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
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            EntityMaid maid = new EntityMaid(world);
            check(maid, "additive_only", new double[] { -2 }, new int[] { 0 });
            check(maid, "op1_after_negative_op0", new double[] { -2, 0.5 }, new int[] { 0, 1 });
            check(maid, "op1_after_positive_op0", new double[] { 2, 0.5 }, new int[] { 0, 1 });
            check(maid, "all_operations", new double[] { -2, 0.5, -0.5 }, new int[] { 0, 1, 2 });
            check(
                maid,
                "multiple_additive_and_base_multipliers",
                new double[] { -1, -1, 0.25, 0.25 },
                new int[] { 0, 0, 1, 1 });
            check(maid, "multiple_total_multipliers", new double[] { -2, 0.5, -0.5, 0.5 }, new int[] { 0, 1, 2, 2 });
            check(maid, "zero_speed_fallback", new double[] { -4, 0.5 }, new int[] { 0, 1 });
            check(maid, "negative_speed_fallback", new double[] { -5, 0.5 }, new int[] { 0, 1 });
            check(maid, "fast_speed_minimum_tick", new double[] { 40, 0.5 }, new int[] { 0, 1 });
            check(maid, "modifier_iteration_order", new double[] { -0.5, 0.5, -2 }, new int[] { 2, 1, 0 });
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
            require(maid.getMeleeAttackCooldownTicks() == 12, "ordinary iron sword retains 1.6 attack speed");
            ++this.cases;
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
            require(maid.getMeleeAttackCooldownTicks() == 5, "empty hand retains native base speed");
            ++this.cases;
            checkBuiltInWeapon(maid, "hakurei_gohei", new ItemStack(ModItems.HAKUREI_GOHEI), -2.0D, 4.0D, 10);
            checkBuiltInWeapon(maid, "sanae_gohei", new ItemStack(ModItems.SANAE_GOHEI), -2.0D, 4.0D, 10);
            checkBuiltInWeapon(maid, "maid_beacon", new ItemStack(ModBlocks.MAID_BEACON), -3.2F, 3.0D, 25);
            System.out.println(
                "MAID_ATTACK_SPEED_PASS cases=" + this.cases
                    + " nativeAttributeOracle=true registeredExtensionItem=true productionCooldown=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ATTACK_SPEED_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void checkBuiltInWeapon(EntityMaid maid, String label, ItemStack stack, double speedPenalty,
        double damageBonus, int cooldown) {
        Collection<AttributeModifier> speed = stack.getAttributeModifiers()
            .get("generic.attackSpeed");
        require(speed.size() == 1, label + " has exactly one default attack-speed modifier");
        AttributeModifier modifier = speed.iterator()
            .next();
        require(modifier.getOperation() == 0 && modifier.getAmount() == speedPenalty, label + " upstream penalty");
        require(
            modifier.getID()
                .equals(UUID.fromString("fa233e1c-4180-4865-b01b-bcce9785aca3")),
            label + " shares vanilla modern weapon speed UUID");
        Collection<AttributeModifier> damage = stack.getAttributeModifiers()
            .get(SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName());
        require(
            damage.size() == 1 && damage.iterator()
                .next()
                .getAmount() == damageBonus,
            label + " damage retained");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, stack);
        require(maid.getMeleeAttackCooldownTicks() == cooldown, label + " main-hand cooldown=" + cooldown);
        ++this.cases;
        NBTTagCompound tag = new NBTTagCompound();
        stack.writeToNBT(tag);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, ItemStack.loadItemStackFromNBT(tag));
        require(maid.getMeleeAttackCooldownTicks() == cooldown, label + " item NBT round trip");
        ++this.cases;
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, stack);
        require(maid.getMeleeAttackCooldownTicks() == 5, label + " offhand does not slow empty main hand");
        ++this.cases;
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        require(maid.getMeleeAttackCooldownTicks() == 12, label + " switching back to sword clears penalty");
        ++this.cases;
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, null);
        System.out.println("MAID_ATTACK_SPEED_BUILTIN_PASS item=" + label + " cooldown=" + cooldown);
    }

    private void check(EntityMaid maid, String label, double[] values, int[] operations) {
        this.probe.modifiers.clear();
        ServersideAttributeMap nativeMap = new ServersideAttributeMap();
        IAttributeInstance nativeSpeed = nativeMap
            .registerAttribute(new RangedAttribute("smoke.attackSpeed", 4.0D, -1024.0D, 1024.0D));
        for (int index = 0; index < values.length; index++) {
            AttributeModifier modifier = new AttributeModifier(
                new UUID(0L, index + 1L),
                "speed_" + index,
                values[index],
                operations[index]);
            this.probe.modifiers.put("generic.attackSpeed", modifier);
            nativeSpeed.applyModifier(modifier);
        }
        ItemStack stack = new ItemStack(this.probe);
        require(
            stack.getAttributeModifiers()
                .get("generic.attackSpeed")
                .size() == values.length,
            label + " traverses the actual ItemStack and extension-item callback");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, stack);
        double speed = nativeSpeed.getAttributeValue();
        int expected = speed > 0.0D ? Math.max(1, (int) (20.0D / speed)) : 20;
        int actual = maid.getMeleeAttackCooldownTicks();
        require(expected == actual, label + " speed=" + speed + " expected=" + expected + " actual=" + actual);
        ++this.cases;
        System.out.println("MAID_ATTACK_SPEED_CASE " + label + " nativeSpeed=" + speed + " cooldown=" + actual);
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

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class SpeedProbeItem extends Item {

        private final Multimap<String, AttributeModifier> modifiers = HashMultimap.create();

        @Override
        public Multimap<String, AttributeModifier> getAttributeModifiers(ItemStack stack) {
            return HashMultimap.create(this.modifiers);
        }
    }
}
