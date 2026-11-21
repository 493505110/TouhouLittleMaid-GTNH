package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code ConditionalPassenger}. Entity tags are not implemented.
 */
public class ConditionalPassenger {

    private static final String EMPTY = "";
    private static final String ID_PRE = "passenger$";

    private final List<String> idTest = new ArrayList<>();

    public void addTest(String name) {
        if (!name.startsWith(ID_PRE)) {
            return;
        }
        String id = name.substring(ID_PRE.length());
        if (!id.isEmpty()) {
            this.idTest.add(id);
        }
    }

    public String doTest(EntityMaid maid) {
        Entity passenger = maid.riddenByEntity;
        if (passenger == null || !passenger.isEntityAlive()) {
            return EMPTY;
        }
        String id = ConditionalVehicle.entityId(passenger);
        if (id != null && this.idTest.contains(id)) {
            return ID_PRE + id;
        }
        return EMPTY;
    }
}
