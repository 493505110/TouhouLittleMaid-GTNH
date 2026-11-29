package com.github.tartaricacid.touhoulittlemaid.api.entity;

import net.minecraft.entity.Entity;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. A native multi-seat vehicle adapter. Implement on both physical sides. */
public interface IMaidVehicle {

    /** Resolve a vehicle or its passenger seat; return null for unsupported entities. */
    Entity getVehicle(Entity vehicleOrSeat);

    boolean canAddMaid(Entity vehicle);

    /** Board through the vehicle's native API, respecting refusal and preserving existing passengers. */
    boolean addMaid(Entity vehicle, EntityMaid maid);

    boolean hasPlayerPassenger(Entity vehicle);
}
