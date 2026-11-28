package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

public class ConditionalPassenger extends ConditionalEntity {

    public ConditionalPassenger() {
        super("passenger");
    }

    public String doTest(EntityMaid maid) {
        return test(maid.riddenByEntity);
    }
}
