package com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.components;

public interface IComponentBase {

    public default int getSortingIndex() {
        return 0;
    }
}
