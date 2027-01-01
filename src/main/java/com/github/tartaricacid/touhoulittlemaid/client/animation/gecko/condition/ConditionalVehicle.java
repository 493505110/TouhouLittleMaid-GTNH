package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

public class ConditionalVehicle extends ConditionalEntity {

    public ConditionalVehicle() {
        super("vehicle");
    }

    public String doTest(EntityMaid maid) {
        return test(maid.ridingEntity);
    }
}
