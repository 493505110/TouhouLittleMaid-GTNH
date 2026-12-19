package com.github.tartaricacid.touhoulittlemaid.compat.etfuturum;

import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChairMount;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.Loader;

/** Optional adapter for Et Futurum's two-passenger boats. */
public final class EtFuturumBoatCompat {

    private static final String BOAT_CLASS = "ganymedes01.etfuturum.entities.EntityNewBoat";
    private static final String SEAT_CLASS = "ganymedes01.etfuturum.entities.EntityNewBoatSeat";

    private static boolean methodsResolved;
    private static Class<?> boatType;
    private static Class<?> seatType;
    private static Method getPassengers;
    private static Method hasSeat;
    private static Method addToBoat;
    private static Method getBoat;

    private EtFuturumBoatCompat() {}

    public static Entity getBoat(Entity vehicleOrSeat) {
        resolveMethods();
        if (vehicleOrSeat == null || boatType == null) {
            return null;
        }
        if (boatType.isInstance(vehicleOrSeat)) {
            return vehicleOrSeat;
        }
        if (!seatType.isInstance(vehicleOrSeat)) {
            return null;
        }
        Object boat = invoke(getBoat, vehicleOrSeat);
        return boatType.isInstance(boat) ? (Entity) boat : null;
    }

    public static boolean isEmptyBoat(Entity boat) {
        return boat != null && getBoat(boat) == boat
            && boat.riddenByEntity == null
            && invoke(getPassengers, boat) instanceof List<?>passengers
            && passengers.isEmpty();
    }

    public static boolean addChairMount(Entity boat, EntityChairMount mount) {
        if (!isEmptyBoat(boat)) {
            return false;
        }
        invoke(addToBoat, boat, mount);
        return mount.ridingEntity == boat && boat.riddenByEntity == mount;
    }

    public static boolean canAddMaid(Entity boat) {
        resolveMethods();
        if (boat == null || boatType == null
            || EntityChairMount.hasEmptyChair(boat)
            || !boatType.isInstance(boat)
            || !Boolean.TRUE.equals(invoke(hasSeat, boat))) {
            return false;
        }
        Object passengers = invoke(getPassengers, boat);
        return passengers instanceof List<?>list && list.size() < 2;
    }

    public static boolean hasPlayerPassenger(Entity vehicleOrSeat) {
        Entity boat = getBoat(vehicleOrSeat);
        if (boat == null) {
            return false;
        }
        Object passengers = invoke(getPassengers, boat);
        if (!(passengers instanceof List<?>passengerList)) {
            return false;
        }
        for (Object passenger : passengerList) {
            if (passenger instanceof EntityPlayer) {
                return true;
            }
        }
        return false;
    }

    public static boolean addMaid(Entity boat, EntityMaid maid) {
        if (maid.isBoardingOnCooldown() || !canAddMaid(boat)) {
            return false;
        }
        invoke(addToBoat, boat, maid);
        return getBoat(maid.ridingEntity) == boat;
    }

    private static void resolveMethods() {
        if (methodsResolved) {
            return;
        }
        methodsResolved = true;
        if (!Loader.isModLoaded("etfuturum")) {
            return;
        }
        try {
            ClassLoader loader = EtFuturumBoatCompat.class.getClassLoader();
            boatType = Class.forName(BOAT_CLASS, false, loader);
            seatType = Class.forName(SEAT_CLASS, false, loader);
            getPassengers = boatType.getMethod("getPassengers");
            hasSeat = boatType.getMethod("hasSeat");
            addToBoat = boatType.getMethod("addToBoat", Entity.class);
            getBoat = seatType.getMethod("getBoat");
        } catch (ReflectiveOperationException exception) {
            boatType = null;
            seatType = null;
            TouhouLittleMaid.LOGGER.debug("Et Futurum boat passenger integration is unavailable", exception);
        }
    }

    private static Object invoke(Method method, Object receiver, Object... arguments) {
        try {
            return method.invoke(receiver, arguments);
        } catch (ReflectiveOperationException exception) {
            TouhouLittleMaid.LOGGER.debug("Et Futurum boat passenger call failed", exception);
            return null;
        }
    }
}
