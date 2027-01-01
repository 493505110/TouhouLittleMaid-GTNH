package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaidVehicle;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumBoatCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. Shared vehicle identity for following, riding Brain activity and client interaction hints. */
public final class VehicleManager {

    public static final VehicleManager INSTANCE = new VehicleManager();
    private final List<IMaidVehicle> types = new ArrayList<>();
    private boolean frozen;

    private VehicleManager() {
        types.add(new IMaidVehicle() {

            @Override
            public Entity getVehicle(Entity entity) {
                return EtFuturumBoatCompat.getBoat(entity);
            }

            @Override
            public boolean canAddMaid(Entity vehicle) {
                return EtFuturumBoatCompat.canAddMaid(vehicle);
            }

            @Override
            public boolean addMaid(Entity vehicle, EntityMaid maid) {
                return EtFuturumBoatCompat.addMaid(vehicle, maid);
            }

            @Override
            public boolean hasPlayerPassenger(Entity vehicle) {
                return EtFuturumBoatCompat.hasPlayerPassenger(vehicle);
            }
        });
    }

    public void add(IMaidVehicle type) {
        if (frozen) throw new IllegalStateException("Vehicle registration is closed");
        if (type == null) throw new IllegalArgumentException("Vehicle adapter cannot be null");
        types.add(type);
    }

    public void finishRegistration() {
        frozen = true;
    }

    private IMaidVehicle find(Entity entity) {
        if (entity == null || entity.isDead) return null;
        for (int index = types.size() - 1; index >= 0; index--) {
            if (types.get(index)
                .getVehicle(entity) != null) return types.get(index);
        }
        return null;
    }

    public Entity getVehicle(Entity entity) {
        IMaidVehicle type = find(entity);
        Entity vehicle = type == null ? null : type.getVehicle(entity);
        return vehicle != null && !vehicle.isDead && vehicle.worldObj == entity.worldObj ? vehicle : null;
    }

    public boolean canAddMaid(Entity entity) {
        Entity vehicle = getVehicle(entity);
        return vehicle != null && find(vehicle).canAddMaid(vehicle);
    }

    public boolean addMaid(Entity entity, EntityMaid maid) {
        Entity vehicle = getVehicle(entity);
        if (vehicle == null || vehicle.worldObj.isRemote
            || maid.worldObj != vehicle.worldObj
            || maid.ridingEntity != null
            || !maid.isEntityAlive()
            || !maid.isRideable()
            || maid.isBoardingOnCooldown()
            || !canAddMaid(vehicle)) return false;
        return find(vehicle).addMaid(vehicle, maid) && getVehicle(maid.ridingEntity) == vehicle;
    }

    public boolean hasPlayerPassenger(Entity entity) {
        Entity vehicle = getVehicle(entity);
        return vehicle != null && find(vehicle).hasPlayerPassenger(vehicle);
    }
}
