package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.ArrayList;
import java.util.List;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;

/**
 * PORT: upstream {@code ConditionalChair}. 1.7.10 chairs store their model id
 * as a plain string instead of a {@code ResourceLocation}, so the comparison is
 * string based.
 */
public class ConditionalChair {

    private static final String EMPTY = "";
    private static final String ID_PRE = "chair$";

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

    public String doTest(EntityChair chair) {
        if (this.idTest.isEmpty()) {
            return EMPTY;
        }
        String modelId = chair.getModelId();
        if (modelId != null && this.idTest.contains(modelId)) {
            return ID_PRE + modelId;
        }
        return EMPTY;
    }
}
