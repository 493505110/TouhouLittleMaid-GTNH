package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidPickupEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.PickType;
import com.github.tartaricacid.touhoulittlemaid.mixin.accessor.ArrowAccessor;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. AUD130: actual pickup is an operation; maid policy belongs to the automatic callers. */
public final class DedicatedPickupApiChecks implements AutoCloseable {

    private final List<Entity> fixtures = new ArrayList<>();
    private WorldServer world;
    private EntityMaid maid;
    private Entity target;
    private String callbackPolicy;
    private int actual;
    private int posted;
    private int checks;
    private int cases;
    private boolean started;
    private boolean closed;

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("pickup API checks run once");
        this.started = true;
        this.world = world;
        MinecraftForge.EVENT_BUS.register(this);
        check(
            mode.equals("all") || mode.equals("item-negative")
                || mode.equals("arrow-negative")
                || mode.equals("xp-negative")
                || mode.equals("power-negative"),
            "known pickup API mode");
        if (!mode.equals("all")) {
            Kind kind = Kind.valueOf(
                mode.substring(0, mode.indexOf('-'))
                    .toUpperCase());
            operation(kind, "disabled", false);
        } else {
            for (Kind kind : Kind.values()) {
                for (String policy : List.of("disabled", "type", "untamed", "dead")) {
                    operation(kind, policy, false);
                    operation(kind, policy, true);
                    automaticRefusal(kind, policy);
                }
                canceled(kind);
            }
        }
        check(this.cases == (mode.equals("all") ? 52 : 1), "exact pickup API case count");
        System.out.println(
            "MAID_PICKUP_API_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " actualEntry=true callbackPolicy="
                + mode.equals("all")
                + " nativeNearby="
                + mode.equals("all")
                + " schedulerDriven=false manualWorldUpdates=0 directGoalCalls=0");
    }

    private void operation(Kind kind, String policy, boolean callback) {
        prepare(kind);
        if (callback) {
            check(candidate(kind), "allowed outer query admits the operation before its actual callback");
            this.callbackPolicy = policy;
        } else {
            applyPolicy(kind, policy);
            check(!candidate(kind), "outer query retains the existing automatic policy refusal");
        }
        boolean result = collect(kind);
        check(
            result && this.target.isDead && this.actual == 1 && transferred(kind),
            "AUD130 " + kind.name()
                .toLowerCase()
                + " actual pickup does not repeat the caller's disabled policy gate: result="
                + result
                + " dead="
                + this.target.isDead
                + " actual="
                + this.actual
                + " posted="
                + this.posted
                + " transferred="
                + transferred(kind)
                + " maidAlive="
                + this.maid.isEntityAlive()
                + " type="
                + this.maid.getPickupType()
                + " enabled="
                + this.maid.isPickupEnabled()
                + " inventory="
                + inventory(kind));
        check(!candidate(kind), "post-operation automatic query remains blocked by the policy");
        check(this.posted == (kind == Kind.ITEM ? 1 : 0), "only successful item insertion publishes ItemResultPost");
        passed(
            kind.name()
                .toLowerCase() + "-"
                + (callback ? "callback" : "direct")
                + "-"
                + policy);
    }

    private void automaticRefusal(Kind kind, String policy) {
        prepare(kind);
        applyPolicy(kind, policy);
        check(!candidate(kind), "automatic query refuses the configured policy before actual events");
        try {
            Method nearby = EntityMaid.class.getDeclaredMethod("pickupNearbyItems");
            nearby.setAccessible(true);
            nearby.invoke(this.maid);
        } catch (InvocationTargetException failure) {
            throw new AssertionError("native nearby pickup call failed", failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("native nearby pickup entry exists", failure);
        }
        check(
            !this.target.isDead && this.actual == 0 && this.posted == 0 && !transferred(kind),
            "automatic nearby pickup retains disabled/type/untamed/dead refusal");
        passed(
            kind.name()
                .toLowerCase() + "-nearby-"
                + policy);
    }

    private void canceled(Kind kind) {
        prepare(kind);
        this.callbackPolicy = "cancel";
        boolean result = collect(kind);
        check(
            !result && !this.target.isDead && this.actual == 1 && this.posted == 0 && !transferred(kind),
            "actual event cancellation still prevents the default operation");
        passed(
            kind.name()
                .toLowerCase() + "-cancel");
    }

    private boolean collect(Kind kind) {
        return switch (kind) {
            case ITEM -> this.maid.pickupItem((EntityItem) this.target);
            case ARROW -> this.maid.pickupArrow((EntityArrow) this.target);
            case XP -> this.maid.pickupExperience((EntityXPOrb) this.target);
            case POWER -> {
                this.maid.pickupPowerPoint((EntityPowerPoint) this.target);
                yield this.target.isDead;
            }
        };
    }

    private boolean candidate(Kind kind) {
        return switch (kind) {
            case ITEM -> this.maid.canPickupItem((EntityItem) this.target);
            case ARROW -> this.maid.canPickupArrow((EntityArrow) this.target);
            case XP -> this.maid.canPickupExperience((EntityXPOrb) this.target);
            case POWER -> this.maid.canPickupPowerPoint((EntityPowerPoint) this.target);
        };
    }

    private boolean transferred(Kind kind) {
        if (kind == Kind.XP || kind == Kind.POWER) return this.maid.getExperience() == 5;
        Item expected = kind == Kind.ITEM ? Items.stick : Items.arrow;
        int count = 0;
        for (int slot = 0; slot < this.maid.getMaidInventory()
            .getSizeInventory(); ++slot) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == expected) count += stack.stackSize;
        }
        return count == (kind == Kind.ITEM ? 3 : 1);
    }

    private String inventory(Kind kind) {
        if (kind == Kind.XP || kind == Kind.POWER) return Integer.toString(this.maid.getExperience());
        StringBuilder result = new StringBuilder();
        for (int slot = 0; slot < this.maid.getMaidInventory()
            .getSizeInventory(); ++slot) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null) result.append(slot)
                .append(':')
                .append(stack)
                .append(';');
        }
        return result.toString();
    }

    private void applyPolicy(Kind kind, String policy) {
        switch (policy) {
            case "disabled" -> this.maid.setPickupEnabled(false);
            case "type" -> this.maid
                .setPickupType(kind == Kind.ITEM || kind == Kind.ARROW ? PickType.ONLY_XP : PickType.ONLY_ITEM);
            case "untamed" -> this.maid.setTamed(false);
            case "dead" -> this.maid.setHealth(0.0F);
            default -> throw new AssertionError("unknown maid policy");
        }
    }

    private void prepare(Kind kind) {
        cleanup();
        int x = 2048 + this.cases * 16;
        int z = 1536;
        for (int cx = (x >> 4) - 3; cx <= (x >> 4) + 3; ++cx) {
            for (int cz = (z >> 4) - 3; cz <= (z >> 4) + 3; ++cz) this.world.theChunkProviderServer.loadChunk(cx, cz);
        }
        this.maid = new EntityMaid(this.world);
        this.maid.setTamed(true);
        this.maid.setNoAi(true);
        this.maid.setPickupEnabled(true);
        this.maid.setPickupType(PickType.ALL);
        this.maid.setExperience(0);
        this.maid.setPosition(x + 0.5D, 120.0D, z + 0.5D);
        this.fixtures.add(this.maid);
        this.target = switch (kind) {
            case ITEM -> {
                EntityItem item = new EntityItem(this.world, x + 0.6D, 120.0D, z + 0.5D, new ItemStack(Items.stick, 3));
                item.delayBeforeCanPickup = 0;
                yield item;
            }
            case ARROW -> {
                EntityArrow arrow = new EntityArrow(this.world, x + 0.6D, 120.0D, z + 0.5D);
                NBTTagCompound data = new NBTTagCompound();
                arrow.writeEntityToNBT(data);
                data.setByte("inGround", (byte) 1);
                data.setByte("pickup", (byte) 1);
                data.setByte("shake", (byte) 0);
                arrow.readEntityFromNBT(data);
                check(((ArrowAccessor) arrow).tlmInGround(), "real arrow is embedded");
                yield arrow;
            }
            case XP -> {
                EntityXPOrb orb = new EntityXPOrb(this.world, x + 0.6D, 120.0D, z + 0.5D, 5);
                orb.ticksExisted = 3;
                yield orb;
            }
            case POWER -> new EntityPowerPoint(this.world, x + 0.6D, 120.0D, z + 0.5D, 20);
        };
        this.target.forceSpawn = true;
        check(this.world.spawnEntityInWorld(this.target), "target enters a loaded real server chunk");
        this.fixtures.add(this.target);
        this.callbackPolicy = null;
        this.actual = this.posted = 0;
    }

    @SubscribeEvent
    public void preItem(MaidPickupEvent.ItemResultPre event) {
        prePickup(event);
    }

    @SubscribeEvent
    public void preArrow(MaidPickupEvent.ArrowResult event) {
        prePickup(event);
    }

    @SubscribeEvent
    public void preExperience(MaidPickupEvent.ExperienceResult event) {
        prePickup(event);
    }

    @SubscribeEvent
    public void prePowerPoint(MaidPickupEvent.PowerPointResult event) {
        prePickup(event);
    }

    private void prePickup(MaidPickupEvent event) {
        if (event.getMaid() != this.maid || event.isSimulate() || event instanceof MaidPickupEvent.ItemResultPost)
            return;
        Entity source;
        Kind kind;
        if (event instanceof MaidPickupEvent.ItemResultPre item) {
            source = item.getEntityItem();
            kind = Kind.ITEM;
        } else if (event instanceof MaidPickupEvent.ArrowResult arrow) {
            source = arrow.getArrow();
            kind = Kind.ARROW;
        } else if (event instanceof MaidPickupEvent.ExperienceResult xp) {
            source = xp.getExperienceOrb();
            kind = Kind.XP;
        } else if (event instanceof MaidPickupEvent.PowerPointResult power) {
            source = power.getPowerPoint();
            kind = Kind.POWER;
        } else return;
        if (source != this.target) return;
        ++this.actual;
        if ("cancel".equals(this.callbackPolicy)) event.setCanceled(true);
        else if (this.callbackPolicy != null) applyPolicy(kind, this.callbackPolicy);
    }

    @SubscribeEvent
    public void post(MaidPickupEvent.ItemResultPost event) {
        if (event.getMaid() == this.maid) ++this.posted;
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_PICKUP_API_CASE_PASS case=" + name);
    }

    private void check(boolean value, String message) {
        ++this.checks;
        if (!value) throw new AssertionError(message);
    }

    private void cleanup() {
        this.maid = null;
        this.target = null;
        for (Entity fixture : this.fixtures) {
            fixture.setDead();
            if (fixture.addedToChunk) this.world.removeEntity(fixture);
        }
        this.fixtures.clear();
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        if (this.started) {
            MinecraftForge.EVENT_BUS.unregister(this);
            cleanup();
        }
    }

    private enum Kind {
        ITEM,
        ARROW,
        XP,
        POWER
    }
}
