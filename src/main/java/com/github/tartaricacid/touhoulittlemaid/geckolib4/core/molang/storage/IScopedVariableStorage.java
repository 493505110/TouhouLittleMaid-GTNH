package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.storage;

public interface IScopedVariableStorage {
    Object getScoped(int name);

    void setScoped(int name, Object value);
}
